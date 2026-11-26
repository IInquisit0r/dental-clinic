package ru.mirea.dentalclinic.repository;

import ru.mirea.dentalclinic.model.Identifiable;

import java.util.Collection;
import java.util.Optional;

/** Обобщённый интерфейс хранилища сущностей. */
public interface Repository<T extends Identifiable> {
    T save(T entity);
    Optional<T> findById(long id);
    Collection<T> findAll();
}
