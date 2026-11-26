package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Appointment;
import ru.mirea.dentalclinic.model.DentalService;
import ru.mirea.dentalclinic.model.Invoice;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Расчёт стоимости визита и закрытие записи. */
public class BillingService {
    private final DiscountPolicy discountPolicy;

    public BillingService(DiscountPolicy discountPolicy) { this.discountPolicy = discountPolicy; }

    public Invoice invoice(Appointment a) {
        BigDecimal subtotal = a.getServices().stream()
                .map(DentalService::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int percent = discountPolicy.percentFor(a.getPatient(), subtotal);
        BigDecimal discount = subtotal.multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return new Invoice(a.getServices(), subtotal, percent, discount, subtotal.subtract(discount));
    }

    /** Отмечает визит оказанным, формирует счёт и учитывает оплату пациента. */
    public Invoice complete(Appointment a) {
        Invoice inv = invoice(a);
        a.complete();
        a.getPatient().addPayment(inv.total());
        return inv;
    }
}
