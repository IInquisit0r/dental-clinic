package ru.mirea.dentalclinic.exception;

/** Интервал не попадает в рабочий график врача или в сетку расписания. */
public class OutsideScheduleException extends BookingException {
    public OutsideScheduleException(String message) { super(message); }
}
