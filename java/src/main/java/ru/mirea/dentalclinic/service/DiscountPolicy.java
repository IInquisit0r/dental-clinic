package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

import java.math.BigDecimal;

/** Стратегия расчёта скидки (паттерн «Стратегия»). */
public interface DiscountPolicy {
    int percentFor(Patient patient, BigDecimal subtotal);
}
