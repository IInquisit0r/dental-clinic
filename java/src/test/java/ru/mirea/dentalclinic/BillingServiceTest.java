package ru.mirea.dentalclinic;

import org.junit.jupiter.api.Test;
import ru.mirea.dentalclinic.exception.InvalidStateException;
import ru.mirea.dentalclinic.model.Patient;
import ru.mirea.dentalclinic.service.BillingService;
import ru.mirea.dentalclinic.service.LoyaltyDiscountPolicy;
import ru.mirea.dentalclinic.service.NoDiscountPolicy;
import ru.mirea.dentalclinic.service.PromoDiscountPolicy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BillingServiceTest {
    static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    @Test
    void loyaltyLevels() {
        var policy = new LoyaltyDiscountPolicy();
        assertEquals(0, policy.percentFor(new Patient(9, "Т", "", null, new BigDecimal("29999")), BigDecimal.ZERO));
        assertEquals(3, policy.percentFor(new Patient(9, "Т", "", null, new BigDecimal("30000")), BigDecimal.ZERO));
        assertEquals(5, policy.percentFor(new Patient(9, "Т", "", null, new BigDecimal("100000")), BigDecimal.ZERO));
        assertEquals(7, policy.percentFor(new Patient(9, "Т", "", null, new BigDecimal("1000000")), BigDecimal.ZERO));
    }

    @Test
    void invoiceAndCompletion() {
        ClinicFactory c = new ClinicFactory(DAY, new RecordingNotifier());
        var a = c.scheduleService.book(c.petrova, c.orlova, DAY, LocalTime.of(9, 0),
                List.of(c.s("B01.065.001"), c.s("A16.07.002")), "site");
        var inv = new BillingService(new LoyaltyDiscountPolicy()).complete(a);
        assertEquals(0, new BigDecimal("7700").compareTo(inv.subtotal()));
        assertEquals(5, inv.discountPercent());
        assertEquals(0, new BigDecimal("7315").compareTo(inv.total()));
        assertEquals(0, new BigDecimal("127315").compareTo(c.petrova.getPaidTotal()));
        assertThrows(InvalidStateException.class, a::complete);
    }

    @Test
    void strategiesAreInterchangeable() {
        ClinicFactory c = new ClinicFactory(DAY, new RecordingNotifier());
        var a = c.scheduleService.book(c.sidorov, c.orlova, DAY, LocalTime.of(9, 0),
                List.of(c.s("A16.07.030")), "site");
        assertEquals(0, new BillingService(new NoDiscountPolicy()).invoice(a).discountPercent());
        assertEquals(10, new BillingService(new PromoDiscountPolicy(10, new BigDecimal("5000"))).invoice(a).discountPercent());
        assertEquals(0, new BillingService(new PromoDiscountPolicy(10, new BigDecimal("50000"))).invoice(a).discountPercent());
    }
}
