package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

import java.math.BigDecimal;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Накопительная скидка по сумме ранее оплаченных услуг; поиск уровня - O(log L). */
public class LoyaltyDiscountPolicy implements DiscountPolicy {
    private final NavigableMap<BigDecimal, Integer> levels = new TreeMap<>();

    public LoyaltyDiscountPolicy() {
        levels.put(BigDecimal.ZERO, 0);
        levels.put(new BigDecimal("30000"), 3);
        levels.put(new BigDecimal("100000"), 5);
        levels.put(new BigDecimal("250000"), 7);
    }

    @Override
    public int percentFor(Patient patient, BigDecimal subtotal) {
        return levels.floorEntry(patient.getPaidTotal()).getValue();
    }
}
