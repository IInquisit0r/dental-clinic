package ru.mirea.dentalclinic.exception;

/** Интервал пересекается с другой записью врача, пациента или кабинета. */
public class SlotConflictException extends BookingException {
    private static final long serialVersionUID = 1L;

    public SlotConflictException(String message) { super(message); }
}
