package ru.mirea.dentalclinic.repository;

import ru.mirea.dentalclinic.model.WorkShift;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Рабочий график врачей: (врач, дата) -> отсортированный список смен. */
public class ScheduleRepository {
    private record DayKey(long doctorId, LocalDate date) { }

    private final Map<DayKey, List<WorkShift>> shifts = new HashMap<>();

    public void add(WorkShift shift) {
        List<WorkShift> day = shifts.computeIfAbsent(
                new DayKey(shift.doctor().getId(), shift.slot().date()), k -> new ArrayList<>());
        day.add(shift);
        day.sort(Comparator.comparing(WorkShift::slot));
    }

    public List<WorkShift> shiftsOf(long doctorId, LocalDate date) {
        return shifts.getOrDefault(new DayKey(doctorId, date), List.of());
    }
}
