-- Тестовые сценарии ограничений целостности (каждый в отдельной транзакции)
SET search_path TO dental;
\set ON_ERROR_STOP off

\echo 'ТС-SQL-1: пересечение с записью врача -> ожидается ошибка exclusion'
BEGIN;
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 1, 1, '[2026-12-07 09:30, 2026-12-07 10:30)');
ROLLBACK;

\echo 'ТС-SQL-2: запись вне смены -> ожидается ошибка триггера'
BEGIN;
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 1, 1, '[2026-12-07 14:30, 2026-12-07 15:30)');
ROLLBACK;

\echo 'ТС-SQL-3: пациент одновременно у двух врачей -> ожидается ошибка exclusion'
BEGIN;
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 1, 1, '[2026-12-07 12:00, 2026-12-07 13:00)');
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 2, 2, '[2026-12-07 12:30, 2026-12-07 13:00)');
ROLLBACK;

\echo 'ТС-SQL-4: отменённая запись не блокирует время -> ожидается успех'
BEGIN;
UPDATE appointment SET status = 'cancelled' WHERE appointment_id = 1;
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 1, 1, '[2026-12-07 09:00, 2026-12-07 10:00)') RETURNING appointment_id, status;
ROLLBACK;

\echo 'ТС-SQL-5: длительность услуги не кратна 15 мин -> ожидается ошибка CHECK'
BEGIN;
INSERT INTO service VALUES ('X.1', 'Тест', 1, 20, 100, TRUE);
ROLLBACK;

\echo 'ТС-SQL-6: телефон в неверном формате -> ожидается ошибка CHECK'
BEGIN;
INSERT INTO patient (last_name, first_name, phone, pd_consent_at) VALUES ('Тест', 'Т', '8-900', now());
ROLLBACK;

\echo 'ТС-SQL-7: смежные записи (конец = начало) допустимы -> ожидается успех'
BEGIN;
INSERT INTO appointment (patient_id, doctor_id, cabinet_id, period)
VALUES (3, 1, 1, '[2026-12-07 11:30, 2026-12-07 12:30)') RETURNING appointment_id;
ROLLBACK;
