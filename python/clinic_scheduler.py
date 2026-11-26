"""Процедурная реализация алгоритмов записи пациентов на приём
в частной стоматологической клинике.

Модуль содержит только функции и типовые структуры данных Python
(списки, словари, множества, очередь deque, куча heapq, бинарный поиск
bisect). Классы предметной области намеренно не используются: состояние
системы хранится в словаре ``clinic``, который передаётся в функции.

Обозначения в оценках сложности:
    n - число записей врача на дату;
    m - число интервалов рабочего графика врача на дату;
    d - число врачей нужной специальности;
    k - число услуг в визите;
    w - длина листа ожидания.
"""

from __future__ import annotations

import bisect
import heapq
from collections import deque
from datetime import date, time, timedelta

SLOT_STEP_MIN = 15  # шаг сетки расписания, минут

STATUS_SCHEDULED = "scheduled"
STATUS_CONFIRMED = "confirmed"
STATUS_COMPLETED = "completed"
STATUS_CANCELLED = "cancelled"
STATUS_NO_SHOW = "no_show"
ACTIVE_STATUSES = {STATUS_SCHEDULED, STATUS_CONFIRMED}

# Пороги накопительной скидки: (сумма ранее оплаченных услуг, процент)
LOYALTY_LEVELS = [(0, 0), (30_000, 3), (100_000, 5), (250_000, 7)]


class BookingError(Exception):
    """Ошибка бронирования (пересечение, выход за график и т. п.)."""


# ---------------------------------------------------------------------------
# Создание и наполнение хранилища
# ---------------------------------------------------------------------------

def create_clinic() -> dict:
    """Создаёт пустое хранилище данных клиники."""
    return {
        "patients": {},        # id -> {fio, phone, birth_date, paid_total}
        "doctors": {},         # id -> {fio, specialty}
        "services": {},        # code -> {name, duration, price, specialty}
        "schedule": {},        # (doctor_id, date) -> [(start, end, cabinet)]
        "appointments": {},    # id -> запись
        "by_doctor_day": {},   # (doctor_id, date) -> отсортированный [(start, end, id)]
        "waitlist": deque(),   # лист ожидания (FIFO)
        "next_id": 1,
    }


def add_patient(clinic, patient_id, fio, phone, birth_date=None, paid_total=0):
    """Регистрирует пациента в картотеке."""
    clinic["patients"][patient_id] = {
        "fio": fio, "phone": phone, "birth_date": birth_date,
        "paid_total": paid_total,
    }


def add_doctor(clinic, doctor_id, fio, specialty):
    """Добавляет врача с указанной специальностью."""
    clinic["doctors"][doctor_id] = {"fio": fio, "specialty": specialty}


def add_service(clinic, code, name, duration, price, specialty):
    """Добавляет услугу в прейскурант с проверкой длительности и цены."""
    if duration <= 0 or duration % SLOT_STEP_MIN != 0:
        raise ValueError("Длительность услуги должна быть кратна шагу сетки")
    if price < 0:
        raise ValueError("Цена не может быть отрицательной")
    clinic["services"][code] = {
        "name": name, "duration": duration, "price": price,
        "specialty": specialty,
    }


def add_work_interval(clinic, doctor_id, day, start, end, cabinet):
    """Добавляет интервал рабочего графика врача (смену) в кабинете."""
    if start >= end:
        raise ValueError("Начало смены должно быть раньше окончания")
    intervals = clinic["schedule"].setdefault((doctor_id, day), [])
    intervals.append((start, end, cabinet))
    intervals.sort()


# ---------------------------------------------------------------------------
# Вспомогательные функции работы со временем
# ---------------------------------------------------------------------------

def to_minutes(t: time) -> int:
    """Переводит время суток в минуты от полуночи."""
    return t.hour * 60 + t.minute


def from_minutes(m: int) -> time:
    """Переводит минуты от полуночи во время суток."""
    return time(m // 60, m % 60)


def overlaps(a_start, a_end, b_start, b_end) -> bool:
    """Полуинтервалы [a_start, a_end) и [b_start, b_end) пересекаются."""
    return a_start < b_end and b_start < a_end


def visit_duration(clinic, service_codes) -> int:
    """Суммарная длительность услуг визита, O(k)."""
    return sum(clinic["services"][c]["duration"] for c in service_codes)


# ---------------------------------------------------------------------------
# Алгоритм 1. Поиск свободных окон врача на дату
# ---------------------------------------------------------------------------

def find_free_slots(clinic, doctor_id, day, duration, step=SLOT_STEP_MIN):
    """Возвращает список времени начала (time), когда врач свободен
    в течение ``duration`` минут.

    Метод - слияние двух отсортированных последовательностей
    (интервалы графика и занятые интервалы), сложность O(m + n + s),
    где s - число возвращаемых слотов.
    """
    work = clinic["schedule"].get((doctor_id, day), [])
    busy = clinic["by_doctor_day"].get((doctor_id, day), [])
    result = []
    j = 0
    for w_start, w_end, _cab in work:
        cursor = to_minutes(w_start)
        w_end_m = to_minutes(w_end)
        # пропускаем занятые интервалы, закончившиеся до начала смены
        while j < len(busy) and to_minutes(busy[j][1]) <= cursor:
            j += 1
        k = j
        while cursor + duration <= w_end_m:
            if k < len(busy) and to_minutes(busy[k][0]) < cursor + duration:
                # слот пересекается с ближайшей записью -> прыжок за неё
                cursor = max(cursor, to_minutes(busy[k][1]))
                k += 1
                # выравнивание по сетке
                rem = cursor % step
                if rem:
                    cursor += step - rem
                continue
            result.append(from_minutes(cursor))
            cursor += step
    return result


# ---------------------------------------------------------------------------
# Алгоритм 2. Бронирование с проверкой конфликтов
# ---------------------------------------------------------------------------

def _cabinet_for(clinic, doctor_id, day, start_m, end_m):
    """Находит кабинет смены, полностью покрывающей интервал, O(m)."""
    for w_start, w_end, cab in clinic["schedule"].get((doctor_id, day), []):
        if to_minutes(w_start) <= start_m and end_m <= to_minutes(w_end):
            return cab
    return None


def has_conflict(sorted_busy, start, end) -> bool:
    """Проверка пересечения с отсортированным списком [(start, end, id)].

    Бинарный поиск позиции вставки и проверка двух соседей: O(log n).
    """
    pos = bisect.bisect_left(sorted_busy, (start,))
    if pos < len(sorted_busy) and overlaps(start, end, *sorted_busy[pos][:2]):
        return True
    if pos > 0 and overlaps(start, end, *sorted_busy[pos - 1][:2]):
        return True
    return False


def _patient_busy(clinic, patient_id, day, start, end) -> bool:
    for a in clinic["appointments"].values():
        if (a["patient_id"] == patient_id and a["date"] == day
                and a["status"] in ACTIVE_STATUSES
                and overlaps(start, end, a["start"], a["end"])):
            return True
    return False


def _cabinet_busy(clinic, cabinet, day, start, end) -> bool:
    for a in clinic["appointments"].values():
        if (a["cabinet"] == cabinet and a["date"] == day
                and a["status"] in ACTIVE_STATUSES
                and overlaps(start, end, a["start"], a["end"])):
            return True
    return False


def book_appointment(clinic, patient_id, doctor_id, day, start,
                     service_codes, channel="phone"):
    """Создаёт запись на приём. Возвращает идентификатор записи.

    Проверки: существование пациента, врача и услуг; соответствие услуг
    специальности врача; попадание в рабочий график; отсутствие
    пересечения с записями врача (O(log n)), пациента и кабинета.
    Вставка в отсортированный список - O(n) из-за сдвига элементов.
    """
    if patient_id not in clinic["patients"]:
        raise BookingError("Пациент не найден")
    if doctor_id not in clinic["doctors"]:
        raise BookingError("Врач не найден")
    if not service_codes:
        raise BookingError("Не выбрано ни одной услуги")
    specialty = clinic["doctors"][doctor_id]["specialty"]
    for code in service_codes:
        srv = clinic["services"].get(code)
        if srv is None:
            raise BookingError(f"Услуга {code} не найдена")
        if srv["specialty"] != specialty:
            raise BookingError(f"Услуга {code} не оказывается врачом "
                               f"специальности «{specialty}»")

    start_m = to_minutes(start)
    end_m = start_m + visit_duration(clinic, service_codes)
    if start_m % SLOT_STEP_MIN:
        raise BookingError("Время начала не совпадает с сеткой расписания")
    cabinet = _cabinet_for(clinic, doctor_id, day, start_m, end_m)
    if cabinet is None:
        raise BookingError("Интервал вне рабочего графика врача")
    end = from_minutes(end_m)

    busy = clinic["by_doctor_day"].setdefault((doctor_id, day), [])
    if has_conflict(busy, start, end):
        raise BookingError("Врач занят в указанное время")
    if _patient_busy(clinic, patient_id, day, start, end):
        raise BookingError("Пациент уже записан на пересекающееся время")
    if _cabinet_busy(clinic, cabinet, day, start, end):
        raise BookingError("Кабинет занят в указанное время")

    app_id = clinic["next_id"]
    clinic["next_id"] += 1
    clinic["appointments"][app_id] = {
        "id": app_id, "patient_id": patient_id, "doctor_id": doctor_id,
        "cabinet": cabinet, "date": day, "start": start, "end": end,
        "services": list(service_codes), "status": STATUS_SCHEDULED,
        "channel": channel,
    }
    bisect.insort(busy, (start, end, app_id))
    return app_id


# ---------------------------------------------------------------------------
# Алгоритм 3. Ближайшее свободное время у врачей специальности
# ---------------------------------------------------------------------------

def find_nearest_slot(clinic, specialty, service_codes, date_from, days=14):
    """Возвращает (дата, время, doctor_id) ближайшего свободного окна
    среди всех врачей специальности или None.

    Для каждой даты строится min-куча первых свободных слотов врачей:
    O(d * (m + n) + d log d) на дату.
    """
    duration = visit_duration(clinic, service_codes)
    doctors = [d_id for d_id, d in clinic["doctors"].items()
               if d["specialty"] == specialty]
    for offset in range(days):
        day = date_from + timedelta(days=offset)
        heap = []
        for d_id in doctors:
            slots = find_free_slots(clinic, d_id, day, duration)
            if slots:
                heapq.heappush(heap, (slots[0], d_id))
        if heap:
            first_time, doctor_id = heapq.heappop(heap)
            return day, first_time, doctor_id
    return None


# ---------------------------------------------------------------------------
# Алгоритм 4. Расчёт стоимости визита с накопительной скидкой
# ---------------------------------------------------------------------------

def loyalty_percent(paid_total) -> int:
    """Процент скидки по сумме ранее оплаченных услуг.
    Бинарный поиск по порогам: O(log L)."""
    thresholds = [t for t, _ in LOYALTY_LEVELS]
    idx = bisect.bisect_right(thresholds, paid_total) - 1
    return LOYALTY_LEVELS[idx][1]


def calc_invoice(clinic, app_id) -> dict:
    """Счёт по записи: позиции, сумма, скидка, итог. O(k)."""
    app = clinic["appointments"][app_id]
    patient = clinic["patients"][app["patient_id"]]
    lines = []
    subtotal = 0
    for code in app["services"]:
        srv = clinic["services"][code]
        lines.append((code, srv["name"], srv["price"]))
        subtotal += srv["price"]
    percent = loyalty_percent(patient["paid_total"])
    discount = round(subtotal * percent / 100, 2)
    return {"lines": lines, "subtotal": subtotal, "percent": percent,
            "discount": discount, "total": round(subtotal - discount, 2)}


def complete_appointment(clinic, app_id) -> dict:
    """Отмечает визит оказанным, формирует счёт и увеличивает
    накопленную сумму пациента."""
    app = clinic["appointments"][app_id]
    if app["status"] not in ACTIVE_STATUSES:
        raise BookingError("Завершить можно только активную запись")
    invoice = calc_invoice(clinic, app_id)
    app["status"] = STATUS_COMPLETED
    clinic["patients"][app["patient_id"]]["paid_total"] += invoice["total"]
    return invoice


# ---------------------------------------------------------------------------
# Алгоритм 5. Отмена записи и предложение окна из листа ожидания
# ---------------------------------------------------------------------------

def add_to_waitlist(clinic, patient_id, specialty, service_codes, day):
    """Ставит заявку пациента в конец листа ожидания, O(1)."""
    clinic["waitlist"].append({
        "patient_id": patient_id, "specialty": specialty,
        "services": list(service_codes), "date": day,
    })


def _remove_busy(busy, app_id):
    for i, item in enumerate(busy):
        if item[2] == app_id:
            del busy[i]
            return


def cancel_appointment(clinic, app_id, no_show=False):
    """Отменяет запись и пытается отдать освободившееся окно первому
    подходящему пациенту из листа ожидания (FIFO).

    Возвращает id новой записи из листа ожидания или None. O(n + w).
    """
    app = clinic["appointments"].get(app_id)
    if app is None:
        raise BookingError("Запись не найдена")
    if app["status"] not in ACTIVE_STATUSES:
        raise BookingError("Запись уже закрыта")
    app["status"] = STATUS_NO_SHOW if no_show else STATUS_CANCELLED
    busy = clinic["by_doctor_day"][(app["doctor_id"], app["date"])]
    _remove_busy(busy, app_id)
    if no_show:
        return None

    specialty = clinic["doctors"][app["doctor_id"]]["specialty"]
    freed = to_minutes(app["end"]) - to_minutes(app["start"])
    queue = clinic["waitlist"]
    for _ in range(len(queue)):
        req = queue.popleft()
        if (req["specialty"] == specialty and req["date"] == app["date"]
                and visit_duration(clinic, req["services"]) <= freed):
            try:
                return book_appointment(clinic, req["patient_id"],
                                        app["doctor_id"], app["date"],
                                        app["start"], req["services"],
                                        channel="waitlist")
            except BookingError:
                pass
        queue.append(req)  # не подошёл - возвращаем в конец очереди
    return None


# ---------------------------------------------------------------------------
# Алгоритм 6. Отчёт о загрузке врачей
# ---------------------------------------------------------------------------

def doctor_load_report(clinic, day):
    """Список (fio, рабочих минут, занятых минут, загрузка %),
    отсортированный по убыванию загрузки. O(D * (m + n) + D log D)."""
    rows = []
    for d_id, doc in clinic["doctors"].items():
        work = sum(to_minutes(e) - to_minutes(s)
                   for s, e, _ in clinic["schedule"].get((d_id, day), []))
        if work == 0:
            continue
        busy = sum(to_minutes(e) - to_minutes(s)
                   for s, e, _ in clinic["by_doctor_day"].get((d_id, day), []))
        rows.append((doc["fio"], work, busy, round(busy * 100 / work, 1)))
    rows.sort(key=lambda r: r[3], reverse=True)
    return rows


# ---------------------------------------------------------------------------
# Демонстрация
# ---------------------------------------------------------------------------

def build_demo_clinic(day: date) -> dict:
    """Демонстрационный набор данных (совпадает с 02_seed.sql)."""
    c = create_clinic()
    add_doctor(c, 1, "Орлова Е. В.", "терапевт")
    add_doctor(c, 2, "Сафонов И. Р.", "терапевт")
    add_doctor(c, 3, "Ким А. С.", "хирург")
    add_doctor(c, 4, "Белова Н. А.", "гигиенист")
    add_service(c, "A16.07.002", "Восстановление зуба пломбой", 60, 6500, "терапевт")
    add_service(c, "A16.07.030", "Обработка корневого канала", 90, 9800, "терапевт")
    add_service(c, "B01.065.001", "Приём стоматолога-терапевта первичный", 15, 1200, "терапевт")
    add_service(c, "A16.07.001", "Удаление зуба простое", 45, 4500, "хирург")
    add_service(c, "A16.07.051", "Профессиональная гигиена", 60, 5500, "гигиенист")
    add_work_interval(c, 1, day, time(9, 0), time(15, 0), "101")
    add_work_interval(c, 2, day, time(12, 0), time(20, 0), "102")
    add_work_interval(c, 3, day, time(9, 0), time(14, 0), "103")
    add_work_interval(c, 4, day, time(15, 0), time(20, 0), "101")
    add_patient(c, 1, "Иванов П. С.", "+7 900 000-00-01", paid_total=12_000)
    add_patient(c, 2, "Петрова А. Н.", "+7 900 000-00-02", paid_total=120_000)
    add_patient(c, 3, "Сидоров К. М.", "+7 900 000-00-03")
    return c


def main():
    """Демонстрация основных сценариев."""
    day = date(2026, 12, 7)
    c = build_demo_clinic(day)
    a1 = book_appointment(c, 1, 1, day, time(9, 0), ["A16.07.002"])
    a2 = book_appointment(c, 2, 1, day, time(10, 0), ["A16.07.030"])
    print("Свободные окна Орловой Е. В. на 60 мин:",
          [t.strftime("%H:%M") for t in find_free_slots(c, 1, day, 60)])
    print("Ближайшее окно терапевта на 90 мин:",
          find_nearest_slot(c, "терапевт", ["A16.07.030"], day))
    add_to_waitlist(c, 3, "терапевт", ["A16.07.002"], day)
    print("Отмена записи", a1, "-> новая запись из листа ожидания:",
          cancel_appointment(c, a1))
    print("Счёт по записи", a2, ":", complete_appointment(c, a2))
    for row in doctor_load_report(c, day):
        print("Загрузка:", row)


if __name__ == "__main__":
    main()
