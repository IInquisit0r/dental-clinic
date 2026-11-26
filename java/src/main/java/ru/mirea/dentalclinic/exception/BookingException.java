package ru.mirea.dentalclinic.exception;

/** Базовое исключение бизнес-правил записи на приём. */
public class BookingException extends RuntimeException {
    public BookingException(String message) { super(message); }
}
