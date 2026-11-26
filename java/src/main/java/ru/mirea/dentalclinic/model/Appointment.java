package ru.mirea.dentalclinic.model;

import ru.mirea.dentalclinic.exception.InvalidStateException;

import java.util.List;

/** Запись пациента на приём к врачу. Инкапсулирует жизненный цикл записи. */
public class Appointment implements Identifiable {
    private final long id;
    private final Patient patient;
    private final Doctor doctor;
    private final String cabinet;
    private final TimeSlot slot;
    private final List<DentalService> services;
    private final String channel;
    private AppointmentStatus status = AppointmentStatus.SCHEDULED;

    public Appointment(long id, Patient patient, Doctor doctor, String cabinet,
                       TimeSlot slot, List<DentalService> services, String channel) {
        this.id = id;
        this.patient = patient;
        this.doctor = doctor;
        this.cabinet = cabinet;
        this.slot = slot;
        this.services = List.copyOf(services);
        this.channel = channel;
    }

    @Override
    public long getId() { return id; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public String getCabinet() { return cabinet; }
    public TimeSlot getSlot() { return slot; }
    public List<DentalService> getServices() { return services; }
    public String getChannel() { return channel; }
    public AppointmentStatus getStatus() { return status; }
    public boolean isActive() { return status.isActive(); }

    public void confirm() { moveTo(AppointmentStatus.CONFIRMED); }
    public void complete() { moveTo(AppointmentStatus.COMPLETED); }
    public void cancel() { moveTo(AppointmentStatus.CANCELLED); }
    public void markNoShow() { moveTo(AppointmentStatus.NO_SHOW); }

    private void moveTo(AppointmentStatus next) {
        if (!status.allowedNext().contains(next)) {
            throw new InvalidStateException("Переход " + status + " -> " + next + " недопустим");
        }
        status = next;
    }

    @Override
    public String toString() {
        return "Запись №" + id + " " + slot.date() + " " + slot.start() + "-" + slot.end()
                + ", " + doctor.getFullName() + ", каб. " + cabinet + ", " + patient.getFullName()
                + " [" + status + "]";
    }
}
