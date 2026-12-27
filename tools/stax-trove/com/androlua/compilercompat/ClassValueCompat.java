package com.androlua.compilercompat;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Pengganti java.lang.ClassValue untuk Android di bawah API 34.
 * Semantik mengikuti ClassValue: computeValue dipanggil sekali per Class
 * (hasil null pun disimpan), get mengembalikan hasil cache, remove membuangnya.
 */
public abstract class ClassValueCompat<T> {
    private static final Object NULL_VALUE = new Object();
    private final ConcurrentMap<Class<?>, Object> cache = new ConcurrentHashMap<Class<?>, Object>();

    protected ClassValueCompat() {
    }

    protected abstract T computeValue(Class<?> type);

    @SuppressWarnings("unchecked")
    public T get(Class<?> type) {
        if (type == null) throw new NullPointerException("type");
        Object value = cache.get(type);
        if (value == null) {
            T computed = computeValue(type);
            Object stored = computed == null ? NULL_VALUE : computed;
            Object previous = cache.putIfAbsent(type, stored);
            value = previous == null ? stored : previous;
        }
        return value == NULL_VALUE ? null : (T) value;
    }

    public void remove(Class<?> type) {
        if (type == null) throw new NullPointerException("type");
        cache.remove(type);
    }
}
