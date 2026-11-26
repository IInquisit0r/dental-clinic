package ru.mirea.dentalclinic.model;

/** Специальности врачей-стоматологов. */
public enum Specialty {
    THERAPIST("терапевт"),
    SURGEON("хирург"),
    ORTHOPEDIST("ортопед"),
    ORTHODONTIST("ортодонт"),
    HYGIENIST("гигиенист");

    private final String title;

    Specialty(String title) { this.title = title; }

    public String getTitle() { return title; }
}
