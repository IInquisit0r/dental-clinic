package ru.mirea.dentalclinic.repository;

import ru.mirea.dentalclinic.model.Appointment;
import ru.mirea.dentalclinic.model.TimeSlot;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Хранилище записей с индексом «врач + дата» -> TreeMap(время начала -> запись).
 * Красно-чёрное дерево даёт проверку пересечения за O(log n).
 */
public class AppointmentRepository extends InMemoryRepository<Appointment> {
    private record DayKey(long doctorId, LocalDate date) { }

    private final Map<DayKey, NavigableMap<LocalTime, Appointment>> doctorIndex = new HashMap<>();
    private long sequence = 1;

    public long nextId() { return sequence++; }

    @Override
    public Appointment save(Appointment a) {
        super.save(a);
        if (a.isActive()) {
            index(a.getDoctor().getId(), a.getSlot().date()).put(a.getSlot().start(), a);
        }
        return a;
    }

    /** Удаляет запись из индекса занятости (после отмены или неявки). */
    public void release(Appointment a) {
        NavigableMap<LocalTime, Appointment> day = index(a.getDoctor().getId(), a.getSlot().date());
        day.remove(a.getSlot().start(), a);
    }

    public boolean hasDoctorConflict(long doctorId, TimeSlot slot) {
        NavigableMap<LocalTime, Appointment> day = index(doctorId, slot.date());
        Map.Entry<LocalTime, Appointment> before = day.floorEntry(slot.start());
        if (before != null && before.getValue().getSlot().overlaps(slot)) return true;
        Map.Entry<LocalTime, Appointment> after = day.ceilingEntry(slot.start());
        return after != null && after.getValue().getSlot().overlaps(slot);
    }

    /** Записи, занимающие время врача на дату (активные и оказанные), по времени начала. */
    public Collection<Appointment> busyOfDoctor(long doctorId, LocalDate date) {
        return index(doctorId, date).values();
    }

    public List<Appointment> activeOnDate(LocalDate date) {
        List<Appointment> result = new ArrayList<>();
        for (Appointment a : items.values()) {
            if (a.isActive() && a.getSlot().date().equals(date)) result.add(a);
        }
        return result;
    }

    private NavigableMap<LocalTime, Appointment> index(long doctorId, LocalDate date) {
        return doctorIndex.computeIfAbsent(new DayKey(doctorId, date), k -> new TreeMap<>());
    }
}
