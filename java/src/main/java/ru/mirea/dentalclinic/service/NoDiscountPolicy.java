package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

import java.math.BigDecimal;

/** Скидка не предоставляется. */
public class NoDiscountPolicy implements DiscountPolicy {
    @Override
    public int percentFor(Patient patient, BigDecimal subtotal) { return 0; }
}
