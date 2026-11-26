package ru.mirea.dentalclinic.model;

import java.util.EnumSet;
import java.util.Set;

/** Состояния записи на приём и допустимые переходы между ними. */
public enum AppointmentStatus {
    SCHEDULED, CONFIRMED, COMPLETED, CANCELLED, NO_SHOW;

    public boolean isActive() { return this == SCHEDULED || this == CONFIRMED; }

    public Set<AppointmentStatus> allowedNext() {
        return switch (this) {
            case SCHEDULED -> EnumSet.of(CONFIRMED, COMPLETED, CANCELLED, NO_SHOW);
            case CONFIRMED -> EnumSet.of(COMPLETED, CANCELLED, NO_SHOW);
            default -> EnumSet.noneOf(AppointmentStatus.class);
        };
    }
}
