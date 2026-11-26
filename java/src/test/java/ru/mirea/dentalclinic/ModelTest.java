package ru.mirea.dentalclinic;

import org.junit.jupiter.api.Test;
import ru.mirea.dentalclinic.model.AppointmentStatus;
import ru.mirea.dentalclinic.model.DentalService;
import ru.mirea.dentalclinic.model.Specialty;
import ru.mirea.dentalclinic.model.TimeSlot;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class ModelTest {
    static final LocalDate DAY = LocalDate.of(2026, 12, 7);

    @Test
    void timeSlotOverlapIsHalfOpen() {
        TimeSlot a = TimeSlot.of(DAY, LocalTime.of(9, 0), 60);
        assertFalse(a.overlaps(TimeSlot.of(DAY, LocalTime.of(10, 0), 30)));
        assertTrue(a.overlaps(TimeSlot.of(DAY, LocalTime.of(9, 45), 30)));
        assertFalse(a.overlaps(TimeSlot.of(DAY.plusDays(1), LocalTime.of(9, 0), 60)));
        assertThrows(IllegalArgumentException.class,
                () -> new TimeSlot(DAY, LocalTime.of(10, 0), LocalTime.of(9, 0)));
    }

    @Test
    void serviceValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> new DentalService("X", "Bad", 20, BigDecimal.ONE, Specialty.THERAPIST));
        assertThrows(IllegalArgumentException.class,
                () -> new DentalService("X", "Bad", 30, new BigDecimal("-1"), Specialty.THERAPIST));
    }

    @Test
    void statusTransitions() {
        assertTrue(AppointmentStatus.SCHEDULED.allowedNext().contains(AppointmentStatus.CONFIRMED));
        assertTrue(AppointmentStatus.COMPLETED.allowedNext().isEmpty());
        assertFalse(AppointmentStatus.CANCELLED.isActive());
    }
}
