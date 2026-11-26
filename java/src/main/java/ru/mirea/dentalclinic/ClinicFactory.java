package ru.mirea.dentalclinic;

import ru.mirea.dentalclinic.model.DentalService;
import ru.mirea.dentalclinic.model.Doctor;
import ru.mirea.dentalclinic.model.Patient;
import ru.mirea.dentalclinic.model.Specialty;
import ru.mirea.dentalclinic.model.TimeSlot;
import ru.mirea.dentalclinic.model.WorkShift;
import ru.mirea.dentalclinic.repository.AppointmentRepository;
import ru.mirea.dentalclinic.repository.InMemoryRepository;
import ru.mirea.dentalclinic.repository.ScheduleRepository;
import ru.mirea.dentalclinic.service.Notifier;
import ru.mirea.dentalclinic.service.ScheduleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

/** Демонстрационный набор данных, идентичный процедурной реализации на Python. */
public final class ClinicFactory {
    public final InMemoryRepository<Doctor> doctors = new InMemoryRepository<>();
    public final InMemoryRepository<Patient> patients = new InMemoryRepository<>();
    public final ScheduleRepository schedule = new ScheduleRepository();
    public final AppointmentRepository appointments = new AppointmentRepository();
    public final ScheduleService scheduleService;

    public final Doctor orlova = new Doctor(1, "Орлова Е. В.", "+7 495 000-10-01", Specialty.THERAPIST);
    public final Doctor safonov = new Doctor(2, "Сафонов И. Р.", "+7 495 000-10-02", Specialty.THERAPIST);
    public final Doctor kim = new Doctor(3, "Ким А. С.", "+7 495 000-10-03", Specialty.SURGEON);
    public final Doctor belova = new Doctor(4, "Белова Н. А.", "+7 495 000-10-04", Specialty.HYGIENIST);

    public final Patient ivanov = new Patient(1, "Иванов П. С.", "+7 900 000-00-01", null, new BigDecimal("12000"));
    public final Patient petrova = new Patient(2, "Петрова А. Н.", "+7 900 000-00-02", null, new BigDecimal("120000"));
    public final Patient sidorov = new Patient(3, "Сидоров К. М.", "+7 900 000-00-03");

    public final Map<String, DentalService> services = Map.of(
            "A16.07.002", new DentalService("A16.07.002", "Восстановление зуба пломбой", 60, new BigDecimal("6500"), Specialty.THERAPIST),
            "A16.07.030", new DentalService("A16.07.030", "Обработка корневого канала", 90, new BigDecimal("9800"), Specialty.THERAPIST),
            "B01.065.001", new DentalService("B01.065.001", "Приём стоматолога-терапевта первичный", 15, new BigDecimal("1200"), Specialty.THERAPIST),
            "A16.07.001", new DentalService("A16.07.001", "Удаление зуба простое", 45, new BigDecimal("4500"), Specialty.SURGEON),
            "A16.07.051", new DentalService("A16.07.051", "Профессиональная гигиена", 60, new BigDecimal("5500"), Specialty.HYGIENIST));

    public ClinicFactory(LocalDate day, Notifier notifier) {
        for (Doctor d : new Doctor[]{orlova, safonov, kim, belova}) doctors.save(d);
        for (Patient p : new Patient[]{ivanov, petrova, sidorov}) patients.save(p);
        shift(orlova, day, 9, 15, "101");
        shift(safonov, day, 12, 20, "102");
        shift(kim, day, 9, 14, "103");
        shift(belova, day, 15, 20, "101");
        scheduleService = new ScheduleService(doctors, schedule, appointments, notifier);
    }

    public void shift(Doctor d, LocalDate day, int fromHour, int toHour, String cabinet) {
        schedule.add(new WorkShift(d, cabinet, new TimeSlot(day, LocalTime.of(fromHour, 0), LocalTime.of(toHour, 0))));
    }

    public DentalService s(String code) { return services.get(code); }
}
