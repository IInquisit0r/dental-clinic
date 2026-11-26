package ru.mirea.dentalclinic.repository;

import ru.mirea.dentalclinic.model.Identifiable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Хранилище в оперативной памяти на основе хеш-таблицы: поиск по id за O(1). */
public class InMemoryRepository<T extends Identifiable> implements Repository<T> {
    protected final Map<Long, T> items = new LinkedHashMap<>();

    @Override
    public T save(T entity) {
        items.put(entity.getId(), entity);
        return entity;
    }

    @Override
    public Optional<T> findById(long id) { return Optional.ofNullable(items.get(id)); }

    @Override
    public Collection<T> findAll() { return Collections.unmodifiableCollection(items.values()); }
}
