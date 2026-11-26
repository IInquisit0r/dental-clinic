package ru.mirea.dentalclinic.model;

import java.math.BigDecimal;

/**
 * Медицинская услуга из прейскуранта клиники.
 * Код соответствует номенклатуре медицинских услуг.
 */
public record DentalService(String code, String name, int durationMin, BigDecimal price, Specialty specialty) {
    public static final int SLOT_STEP_MIN = 15;

    public DentalService {
        if (durationMin <= 0 || durationMin % SLOT_STEP_MIN != 0) {
            throw new IllegalArgumentException("Длительность услуги должна быть кратна " + SLOT_STEP_MIN + " мин");
        }
        if (price.signum() < 0) {
            throw new IllegalArgumentException("Цена не может быть отрицательной");
        }
    }
}
