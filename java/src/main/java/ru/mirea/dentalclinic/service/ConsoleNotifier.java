package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

/** Демонстрационная реализация: вывод уведомления в консоль. */
public class ConsoleNotifier implements Notifier {
    @Override
    public void notify(Patient patient, String message) {
        System.out.println("[SMS " + patient.getPhone() + "] " + message);
    }
}
