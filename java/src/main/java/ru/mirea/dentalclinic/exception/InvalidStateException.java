package ru.mirea.dentalclinic.exception;

/** Недопустимый переход состояния записи. */
public class InvalidStateException extends BookingException {
    public InvalidStateException(String message) { super(message); }
}
