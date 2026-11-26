package ru.mirea.dentalclinic.exception;

/** Интервал не попадает в рабочий график врача или в сетку расписания. */
public class OutsideScheduleException extends BookingException {
    private static final long serialVersionUID = 1L;

    public OutsideScheduleException(String message) { super(message); }
}
