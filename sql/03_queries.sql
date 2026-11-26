SET search_path TO dental;

-- 1. Свободные окна врача Орловой на 60 минут
SELECT * FROM free_slots(1, DATE '2026-12-07', 60);

-- 2. Расписание дня с пациентами и стоимостью
SELECT to_char(lower(a.period), 'HH24:MI') AS начало,
       d.last_name AS врач, c.number AS каб,
       p.last_name || ' ' || left(p.first_name, 1) || '.' AS пациент,
       a.status, sum(s.price * s.quantity) AS сумма
FROM appointment a
JOIN doctor d USING (doctor_id)
JOIN patient p USING (patient_id)
JOIN cabinet c USING (cabinet_id)
LEFT JOIN appointment_service s USING (appointment_id)
WHERE lower(a.period)::date = DATE '2026-12-07'
GROUP BY a.appointment_id, d.last_name, c.number, p.last_name, p.first_name
ORDER BY lower(a.period);

-- 3. Загрузка врачей
SELECT doctor, work_min, busy_min,
       round(100.0 * busy_min / work_min, 1) AS load_pct
FROM v_doctor_load WHERE work_day = DATE '2026-12-07'
ORDER BY load_pct DESC;
