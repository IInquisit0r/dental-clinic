package ru.mirea.dentalclinic.model;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/** Полуинтервал времени [start, end) на конкретную дату. */
public record TimeSlot(LocalDate date, LocalTime start, LocalTime end) implements Comparable<TimeSlot> {
    public TimeSlot {
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("Начало интервала должно быть раньше окончания");
        }
    }

    public static TimeSlot of(LocalDate date, LocalTime start, int durationMin) {
        return new TimeSlot(date, start, start.plusMinutes(durationMin));
    }

    public boolean overlaps(TimeSlot other) {
        return date.equals(other.date) && start.isBefore(other.end) && other.start.isBefore(end);
    }

    public boolean contains(TimeSlot other) {
        return date.equals(other.date) && !other.start.isBefore(start) && !other.end.isAfter(end);
    }

    public int durationMin() { return (int) Duration.between(start, end).toMinutes(); }

    @Override
    public int compareTo(TimeSlot o) {
        int c = date.compareTo(o.date);
        return c != 0 ? c : start.compareTo(o.start);
    }
}
