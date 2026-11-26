package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

import java.math.BigDecimal;

/** Акционная скидка при сумме визита не ниже порога. */
public class PromoDiscountPolicy implements DiscountPolicy {
    private final int percent;
    private final BigDecimal minSubtotal;

    public PromoDiscountPolicy(int percent, BigDecimal minSubtotal) {
        if (percent < 0 || percent > 100) throw new IllegalArgumentException("Некорректный процент");
        this.percent = percent;
        this.minSubtotal = minSubtotal;
    }

    @Override
    public int percentFor(Patient patient, BigDecimal subtotal) {
        return subtotal.compareTo(minSubtotal) >= 0 ? percent : 0;
    }
}
