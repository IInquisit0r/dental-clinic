package ru.mirea.dentalclinic.exception;

/** Интервал пересекается с другой записью врача, пациента или кабинета. */
public class SlotConflictException extends BookingException {
    public SlotConflictException(String message) { super(message); }
}
