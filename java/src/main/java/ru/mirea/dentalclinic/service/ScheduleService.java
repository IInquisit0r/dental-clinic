package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.exception.BookingException;
import ru.mirea.dentalclinic.exception.OutsideScheduleException;
import ru.mirea.dentalclinic.exception.SlotConflictException;
import ru.mirea.dentalclinic.model.Appointment;
import ru.mirea.dentalclinic.model.DentalService;
import ru.mirea.dentalclinic.model.Doctor;
import ru.mirea.dentalclinic.model.LoadReportRow;
import ru.mirea.dentalclinic.model.Patient;
import ru.mirea.dentalclinic.model.Specialty;
import ru.mirea.dentalclinic.model.TimeSlot;
import ru.mirea.dentalclinic.model.WaitRequest;
import ru.mirea.dentalclinic.model.WorkShift;
import ru.mirea.dentalclinic.repository.AppointmentRepository;
import ru.mirea.dentalclinic.repository.Repository;
import ru.mirea.dentalclinic.repository.ScheduleRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/** Сервис расписания: поиск окон, запись, отмена, лист ожидания, отчёт о загрузке. */
public class ScheduleService {
    public static final int STEP_MIN = DentalService.SLOT_STEP_MIN;

    /** Результат поиска ближайшего окна. */
    public record SlotOffer(Doctor doctor, TimeSlot slot) { }

    private final Repository<Doctor> doctors;
    private final ScheduleRepository schedule;
    private final AppointmentRepository appointments;
    private final Notifier notifier;
    private final Deque<WaitRequest> waitlist = new ArrayDeque<>();

    public ScheduleService(Repository<Doctor> doctors, ScheduleRepository schedule,
                           AppointmentRepository appointments, Notifier notifier) {
        this.doctors = doctors;
        this.schedule = schedule;
        this.appointments = appointments;
        this.notifier = notifier;
    }

    /** Алгоритм 1: свободные окна врача заданной длительности, O(m + n + s). */
    public List<LocalTime> findFreeSlots(Doctor doctor, LocalDate date, int durationMin) {
        List<LocalTime> result = new ArrayList<>();
        List<Appointment> busy = new ArrayList<>(appointments.busyOfDoctor(doctor.getId(), date));
        int j = 0;
        for (WorkShift shift : schedule.shiftsOf(doctor.getId(), date)) {
            int cursor = toMin(shift.slot().start());
            int end = toMin(shift.slot().end());
            while (j < busy.size() && toMin(busy.get(j).getSlot().end()) <= cursor) j++;
            int k = j;
            while (cursor + durationMin <= end) {
                if (k < busy.size() && toMin(busy.get(k).getSlot().start()) < cursor + durationMin) {
                    cursor = Math.max(cursor, toMin(busy.get(k).getSlot().end()));
                    k++;
                    int rem = cursor % STEP_MIN;
                    if (rem != 0) cursor += STEP_MIN - rem;
                    continue;
                }
                result.add(LocalTime.of(cursor / 60, cursor % 60));
                cursor += STEP_MIN;
            }
        }
        return result;
    }

    /** Алгоритм 2: создание записи с проверкой всех ограничений. */
    public Appointment book(Patient patient, Doctor doctor, LocalDate date, LocalTime start,
                            List<DentalService> services, String channel) {
        if (services == null || services.isEmpty()) throw new BookingException("Не выбрано ни одной услуги");
        for (DentalService s : services) {
            if (s.specialty() != doctor.getSpecialty()) {
                throw new BookingException("Услуга " + s.code() + " не оказывается врачом специальности «"
                        + doctor.getSpecialty().getTitle() + "»");
            }
        }
        if (toMin(start) % STEP_MIN != 0) {
            throw new OutsideScheduleException("Время начала не совпадает с сеткой расписания");
        }
        int duration = services.stream().mapToInt(DentalService::durationMin).sum();
        TimeSlot slot = TimeSlot.of(date, start, duration);
        WorkShift shift = schedule.shiftsOf(doctor.getId(), date).stream()
                .filter(sh -> sh.slot().contains(slot)).findFirst()
                .orElseThrow(() -> new OutsideScheduleException("Интервал вне рабочего графика врача"));

        if (appointments.hasDoctorConflict(doctor.getId(), slot)) {
            throw new SlotConflictException("Врач занят в указанное время");
        }
        for (Appointment other : appointments.activeOnDate(date)) {
            if (!other.getSlot().overlaps(slot)) continue;
            if (other.getPatient().equals(patient)) {
                throw new SlotConflictException("Пациент уже записан на пересекающееся время");
            }
            if (other.getCabinet().equals(shift.cabinet())) {
                throw new SlotConflictException("Кабинет занят в указанное время");
            }
        }
        Appointment a = new Appointment(appointments.nextId(), patient, doctor, shift.cabinet(),
                slot, services, channel);
        appointments.save(a);
        notifier.notify(patient, "Вы записаны: " + date + " " + start + ", " + doctor.getFullName()
                + ", кабинет " + shift.cabinet());
        return a;
    }

    /** Алгоритм 3: ближайшее окно у врачей специальности (min-куча). */
    public Optional<SlotOffer> findNearest(Specialty specialty, List<DentalService> services,
                                           LocalDate from, int days) {
        int duration = services.stream().mapToInt(DentalService::durationMin).sum();
        List<Doctor> candidates = doctors.findAll().stream()
                .filter(d -> d.getSpecialty() == specialty).toList();
        for (int i = 0; i < days; i++) {
            LocalDate date = from.plusDays(i);
            PriorityQueue<SlotOffer> heap = new PriorityQueue<>(
                    Comparator.comparing((SlotOffer o) -> o.slot().start())
                            .thenComparingLong(o -> o.doctor().getId()));
            for (Doctor d : candidates) {
                List<LocalTime> free = findFreeSlots(d, date, duration);
                if (!free.isEmpty()) heap.add(new SlotOffer(d, TimeSlot.of(date, free.get(0), duration)));
            }
            if (!heap.isEmpty()) return Optional.of(heap.poll());
        }
        return Optional.empty();
    }

    public void addToWaitlist(WaitRequest request) { waitlist.addLast(request); }

    public int waitlistSize() { return waitlist.size(); }

    /** Алгоритм 5: отмена записи и передача окна первому подходящему из листа ожидания. */
    public Optional<Appointment> cancel(Appointment a) {
        a.cancel();
        appointments.release(a);
        notifier.notify(a.getPatient(), "Ваша запись " + a.getSlot().date() + " " + a.getSlot().start() + " отменена");
        Iterator<WaitRequest> it = waitlist.iterator();
        while (it.hasNext()) {
            WaitRequest r = it.next();
            if (r.specialty() == a.getDoctor().getSpecialty() && r.date().equals(a.getSlot().date())
                    && r.durationMin() <= a.getSlot().durationMin()) {
                try {
                    Appointment created = book(r.patient(), a.getDoctor(), a.getSlot().date(),
                            a.getSlot().start(), r.services(), "waitlist");
                    it.remove();
                    return Optional.of(created);
                } catch (BookingException ignored) {
                    // заявка остаётся в очереди
                }
            }
        }
        return Optional.empty();
    }

    /** Фиксация неявки: окно освобождается, лист ожидания не обрабатывается. */
    public void markNoShow(Appointment a) {
        a.markNoShow();
        appointments.release(a);
    }

    /** Алгоритм 6: загрузка врачей за день по убыванию. */
    public List<LoadReportRow> loadReport(LocalDate date) {
        List<LoadReportRow> rows = new ArrayList<>();
        for (Doctor d : doctors.findAll()) {
            int work = schedule.shiftsOf(d.getId(), date).stream().mapToInt(s -> s.slot().durationMin()).sum();
            if (work == 0) continue;
            int busy = appointments.busyOfDoctor(d.getId(), date).stream()
                    .mapToInt(a -> a.getSlot().durationMin()).sum();
            rows.add(new LoadReportRow(d, work, busy));
        }
        rows.sort(Comparator.comparingDouble(LoadReportRow::loadPercent).reversed());
        return rows;
    }

    private static int toMin(LocalTime t) { return t.getHour() * 60 + t.getMinute(); }
}
