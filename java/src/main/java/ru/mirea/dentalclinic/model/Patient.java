package ru.mirea.dentalclinic.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Пациент клиники. Хранит накопленную сумму оплат для программы лояльности. */
public class Patient extends Person {
    private final LocalDate birthDate;
    private BigDecimal paidTotal;

    public Patient(long id, String fullName, String phone, LocalDate birthDate, BigDecimal paidTotal) {
        super(id, fullName, phone);
        this.birthDate = birthDate;
        this.paidTotal = paidTotal == null ? BigDecimal.ZERO : paidTotal;
    }

    public Patient(long id, String fullName, String phone) {
        this(id, fullName, phone, null, BigDecimal.ZERO);
    }

    public LocalDate getBirthDate() { return birthDate; }

    public BigDecimal getPaidTotal() { return paidTotal; }

    public void addPayment(BigDecimal amount) {
        if (amount.signum() < 0) throw new IllegalArgumentException("Отрицательная сумма оплаты");
        paidTotal = paidTotal.add(amount);
    }

    @Override
    public String role() { return "Пациент"; }
}
