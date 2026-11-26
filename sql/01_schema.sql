-- Физическая модель данных: запись пациентов на приём
-- в частной стоматологической клинике. СУБД PostgreSQL 18.
CREATE EXTENSION IF NOT EXISTS btree_gist;

DROP SCHEMA IF EXISTS dental CASCADE;
CREATE SCHEMA dental;
SET search_path TO dental;

CREATE TYPE appointment_status AS ENUM
    ('scheduled', 'confirmed', 'completed', 'cancelled', 'no_show');
CREATE TYPE booking_channel AS ENUM ('phone', 'site', 'reception', 'aggregator', 'waitlist');
CREATE TYPE payment_method AS ENUM ('cash', 'card', 'sbp', 'transfer');

CREATE TABLE specialty (
    specialty_id  SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name          VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE doctor (
    doctor_id     INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    last_name     VARCHAR(60) NOT NULL,
    first_name    VARCHAR(60) NOT NULL,
    middle_name   VARCHAR(60),
    specialty_id  SMALLINT NOT NULL REFERENCES specialty,
    phone         VARCHAR(20),
    is_active     BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE cabinet (
    cabinet_id    SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    number        VARCHAR(10) NOT NULL UNIQUE,
    description   VARCHAR(100)
);

CREATE TABLE patient (
    patient_id    INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    last_name     VARCHAR(60) NOT NULL,
    first_name    VARCHAR(60) NOT NULL,
    middle_name   VARCHAR(60),
    birth_date    DATE CHECK (birth_date > DATE '1900-01-01'),
    phone         VARCHAR(20) NOT NULL UNIQUE CHECK (phone ~ '^\+7[0-9]{10}$'),
    email         VARCHAR(120),
    pd_consent_at TIMESTAMP NOT NULL,          -- согласие на обработку ПДн
    created_at    TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE contract (                       -- договор на платные медицинские услуги
    contract_id   INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    patient_id    INTEGER NOT NULL REFERENCES patient ON DELETE RESTRICT,
    number        VARCHAR(20) NOT NULL UNIQUE,
    signed_on     DATE NOT NULL,
    is_remote     BOOLEAN NOT NULL DEFAULT FALSE  -- заключён дистанционно
);

CREATE TABLE service (
    service_code  VARCHAR(20) PRIMARY KEY,     -- код по номенклатуре медицинских услуг
    name          VARCHAR(150) NOT NULL,
    specialty_id  SMALLINT NOT NULL REFERENCES specialty,
    duration_min  SMALLINT NOT NULL CHECK (duration_min > 0 AND duration_min % 15 = 0),
    price         NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    is_active     BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE work_shift (
    shift_id      INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    doctor_id     INTEGER NOT NULL REFERENCES doctor,
    cabinet_id    SMALLINT NOT NULL REFERENCES cabinet,
    period        TSRANGE NOT NULL CHECK (NOT isempty(period)),
    -- врач не может работать в двух сменах одновременно
    EXCLUDE USING gist (doctor_id WITH =, period WITH &&),
    -- кабинет не может быть закреплён за двумя врачами одновременно
    EXCLUDE USING gist (cabinet_id WITH =, period WITH &&)
);

CREATE TABLE appointment (
    appointment_id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    patient_id     INTEGER NOT NULL REFERENCES patient,
    doctor_id      INTEGER NOT NULL REFERENCES doctor,
    cabinet_id     SMALLINT NOT NULL REFERENCES cabinet,
    period         TSRANGE NOT NULL CHECK (NOT isempty(period)),
    status         appointment_status NOT NULL DEFAULT 'scheduled',
    channel        booking_channel NOT NULL DEFAULT 'phone',
    created_at     TIMESTAMP NOT NULL DEFAULT now(),
    note           TEXT,
    -- запрет пересечений действующих записей врача, кабинета и пациента
    EXCLUDE USING gist (doctor_id WITH =, period WITH &&)
        WHERE (status IN ('scheduled', 'confirmed', 'completed')),
    EXCLUDE USING gist (cabinet_id WITH =, period WITH &&)
        WHERE (status IN ('scheduled', 'confirmed', 'completed')),
    EXCLUDE USING gist (patient_id WITH =, period WITH &&)
        WHERE (status IN ('scheduled', 'confirmed'))
);

CREATE TABLE appointment_service (
    appointment_id INTEGER NOT NULL REFERENCES appointment ON DELETE CASCADE,
    service_code   VARCHAR(20) NOT NULL REFERENCES service,
    quantity       SMALLINT NOT NULL DEFAULT 1 CHECK (quantity > 0),
    price          NUMERIC(10, 2) NOT NULL CHECK (price >= 0),  -- цена на момент записи
    PRIMARY KEY (appointment_id, service_code)
);

CREATE TABLE payment (
    payment_id     INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    appointment_id INTEGER NOT NULL REFERENCES appointment,
    contract_id    INTEGER NOT NULL REFERENCES contract,
    amount         NUMERIC(10, 2) NOT NULL CHECK (amount > 0),
    discount_pct   SMALLINT NOT NULL DEFAULT 0 CHECK (discount_pct BETWEEN 0 AND 100),
    method         payment_method NOT NULL,
    paid_at        TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE waitlist (
    waitlist_id    INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    patient_id     INTEGER NOT NULL REFERENCES patient,
    specialty_id   SMALLINT NOT NULL REFERENCES specialty,
    desired_date   DATE NOT NULL,
    duration_min   SMALLINT NOT NULL CHECK (duration_min > 0),
    created_at     TIMESTAMP NOT NULL DEFAULT now(),
    resolved       BOOLEAN NOT NULL DEFAULT FALSE
);

-- Индексы для частых запросов
CREATE INDEX ix_appointment_doctor_day ON appointment (doctor_id, lower(period));
CREATE INDEX ix_appointment_patient ON appointment (patient_id);
CREATE INDEX ix_waitlist_open ON waitlist (specialty_id, desired_date) WHERE NOT resolved;

-- Триггер: запись должна целиком попадать в смену врача в том же кабинете
CREATE FUNCTION check_appointment_in_shift() RETURNS trigger AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM work_shift s
        WHERE s.doctor_id = NEW.doctor_id
          AND s.cabinet_id = NEW.cabinet_id
          AND s.period @> NEW.period) THEN
        RAISE EXCEPTION 'Запись вне рабочего графика врача (врач %, %)', NEW.doctor_id, NEW.period;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_appointment_in_shift
    BEFORE INSERT OR UPDATE OF period, doctor_id, cabinet_id ON appointment
    FOR EACH ROW EXECUTE FUNCTION check_appointment_in_shift();

-- Функция: свободные окна врача на дату (аналог алгоритма 1)
CREATE FUNCTION free_slots(p_doctor INTEGER, p_day DATE, p_duration INTEGER)
RETURNS TABLE (slot_start TIMESTAMP, cabinet_number VARCHAR) AS $$
    SELECT g, c.number
    FROM work_shift s
    JOIN cabinet c USING (cabinet_id)
    CROSS JOIN LATERAL generate_series(lower(s.period),
                                       upper(s.period) - make_interval(mins => p_duration),
                                       interval '15 minutes') AS g
    WHERE s.doctor_id = p_doctor
      AND lower(s.period)::date = p_day
      AND NOT EXISTS (
          SELECT 1 FROM appointment a
          WHERE a.doctor_id = p_doctor
            AND a.status IN ('scheduled', 'confirmed', 'completed')
            AND a.period && tsrange(g, g + make_interval(mins => p_duration)))
    ORDER BY g;
$$ LANGUAGE sql STABLE;

-- Представление: загрузка врачей по дням (аналог алгоритма 6)
CREATE VIEW v_doctor_load AS
WITH work AS (
    SELECT doctor_id, lower(period)::date AS work_day,
           sum(extract(epoch FROM upper(period) - lower(period)) / 60) AS work_min
    FROM work_shift
    GROUP BY doctor_id, lower(period)::date
), busy AS (
    SELECT doctor_id, lower(period)::date AS work_day,
           sum(extract(epoch FROM upper(period) - lower(period)) / 60) AS busy_min
    FROM appointment
    WHERE status IN ('scheduled', 'confirmed', 'completed')
    GROUP BY doctor_id, lower(period)::date
)
SELECT d.doctor_id,
       d.last_name || ' ' || left(d.first_name, 1) || '.' AS doctor,
       w.work_day,
       w.work_min::int AS work_min,
       coalesce(b.busy_min, 0)::int AS busy_min
FROM work w
JOIN doctor d USING (doctor_id)
LEFT JOIN busy b USING (doctor_id, work_day);
