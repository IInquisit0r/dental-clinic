package ru.mirea.dentalclinic.model;

/** Смена врача в кабинете (элемент рабочего графика). */
public record WorkShift(Doctor doctor, String cabinet, TimeSlot slot) {
}
