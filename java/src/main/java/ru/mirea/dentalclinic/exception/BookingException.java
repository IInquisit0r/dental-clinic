package ru.mirea.dentalclinic.exception;

/** Базовое исключение бизнес-правил записи на приём. */
public class BookingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BookingException(String message) { super(message); }
}
