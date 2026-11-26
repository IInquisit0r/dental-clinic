package ru.mirea.dentalclinic;

import ru.mirea.dentalclinic.model.Patient;
import ru.mirea.dentalclinic.service.Notifier;

import java.util.ArrayList;
import java.util.List;

/** Тестовый двойник уведомлений: запоминает отправленные сообщения. */
class RecordingNotifier implements Notifier {
    final List<String> messages = new ArrayList<>();

    @Override
    public void notify(Patient patient, String message) { messages.add(patient.getFullName() + ": " + message); }
}
