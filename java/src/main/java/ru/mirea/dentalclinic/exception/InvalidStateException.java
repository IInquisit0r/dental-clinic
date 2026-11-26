package ru.mirea.dentalclinic.exception;

/** Недопустимый переход состояния записи. */
public class InvalidStateException extends BookingException {
    private static final long serialVersionUID = 1L;

    public InvalidStateException(String message) { super(message); }
}
