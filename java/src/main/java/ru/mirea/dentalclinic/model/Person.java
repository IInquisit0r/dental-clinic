package ru.mirea.dentalclinic.model;

import java.util.Objects;

/** Абстрактный участник процесса: пациент или сотрудник клиники. */
public abstract class Person implements Identifiable {
    private final long id;
    private final String fullName;
    private final String phone;

    protected Person(long id, String fullName, String phone) {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("ФИО не может быть пустым");
        }
        this.id = id;
        this.fullName = fullName;
        this.phone = phone;
    }

    @Override
    public long getId() { return id; }

    public String getFullName() { return fullName; }

    public String getPhone() { return phone; }

    /** Роль участника в бизнес-процессе. */
    public abstract String role();

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return id == ((Person) o).id;
    }

    @Override
    public int hashCode() { return Objects.hash(getClass(), id); }

    @Override
    public String toString() { return role() + " " + fullName; }
}
