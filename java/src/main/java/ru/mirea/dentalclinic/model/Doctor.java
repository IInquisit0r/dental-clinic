package ru.mirea.dentalclinic.model;

/** Врач-стоматолог определённой специальности. */
public class Doctor extends Person {
    private final Specialty specialty;

    public Doctor(long id, String fullName, String phone, Specialty specialty) {
        super(id, fullName, phone);
        this.specialty = specialty;
    }

    public Specialty getSpecialty() { return specialty; }

    @Override
    public String role() { return "Врач-стоматолог (" + specialty.getTitle() + ")"; }
}
