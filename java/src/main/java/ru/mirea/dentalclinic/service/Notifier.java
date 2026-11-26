package ru.mirea.dentalclinic.service;

import ru.mirea.dentalclinic.model.Patient;

/** Канал уведомления пациента (SMS, мессенджер, e-mail). */
public interface Notifier {
    void notify(Patient patient, String message);
}
