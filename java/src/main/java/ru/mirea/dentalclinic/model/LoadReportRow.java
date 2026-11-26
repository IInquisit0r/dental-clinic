package ru.mirea.dentalclinic.model;

/** Строка отчёта о загрузке врача за день. */
public record LoadReportRow(Doctor doctor, int workMin, int busyMin) {
    public double loadPercent() {
        return workMin == 0 ? 0 : Math.round(busyMin * 1000.0 / workMin) / 10.0;
    }
}
