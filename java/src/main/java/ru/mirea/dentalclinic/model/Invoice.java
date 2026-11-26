package ru.mirea.dentalclinic.model;

import java.math.BigDecimal;
import java.util.List;

/** Счёт за оказанные услуги визита. */
public record Invoice(List<DentalService> lines, BigDecimal subtotal, int discountPercent,
                      BigDecimal discount, BigDecimal total) {
}
