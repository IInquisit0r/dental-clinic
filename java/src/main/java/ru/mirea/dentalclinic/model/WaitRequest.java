package ru.mirea.dentalclinic.model;

import java.time.LocalDate;
import java.util.List;

/** Заявка листа ожидания: пациент хочет попасть к специалисту на дату. */
public record WaitRequest(Patient patient, Specialty specialty, List<DentalService> services, LocalDate date) {
    public int durationMin() {
        return services.stream().mapToInt(DentalService::durationMin).sum();
    }
}
