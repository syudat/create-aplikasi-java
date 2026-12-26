package gnu.trove;
import java.util.*;
public class THashMap<K, V> implements Map<K, V> {
    private final TObjectHashingStrategy<K> strategy;
    private final HashMap<Object, V> map = new HashMap<Object, V>();
    private final HashMap<Object, K> keys = new HashMap<Object, K>();
    public THashMap() { this((TObjectHashingStrategy<K>) null); }
    public THashMap(int initialCapacity) { this((TObjectHashingStrategy<K>) null); }
    public THashMap(int initialCapacity, float loadFactor) { this((TObjectHashingStrategy<K>) null); }
    public THashMap(TObjectHashingStrategy<K> strategy) { this.strategy = strategy; }
    public THashMap(int initialCapacity, TObjectHashingStrategy<K> strategy) { this.strategy = strategy; }
    public THashMap(Map<? extends K, ? extends V> m) { this((TObjectHashingStrategy<K>) null); putAll(m); }
    private Object wrap(final K k) {
        if (strategy == null || k == null) return k;
        return new Object() {
            public int hashCode() { return strategy.computeHashCode(k); }
            public boolean equals(Object o) {
                if (o == this) return true;
                Object other = keys.get(o);
                return other != null && strategy.equals(k, (K) other);
            }
        };
    }
    private Object find(K k) {
        if (strategy == null || k == null) return k;
        for (Object w : keys.keySet()) {
            if (strategy.equals(k, keys.get(w))) return w;
        }
        return null;
    }
    public int size() { return map.size(); }
    public boolean isEmpty() { return map.isEmpty(); }
    public boolean containsKey(Object key) {
        if (strategy == null || key == null) return map.containsKey(key);
        return find((K) key) != null;
    }
    public boolean containsValue(Object value) { return map.containsValue(value); }
    public V get(Object key) {
        if (strategy == null || key == null) return map.get(key);
        Object w = find((K) key);
        return w == null ? null : map.get(w);
    }
    public V put(K key, V value) {
        if (strategy == null || key == null) return map.put(key, value);
        Object w = find(key);
        if (w == null) { w = wrap(key); keys.put(w, key); }
        return map.put(w, value);
    }
    public V putIfAbsent(K key, V value) {
        V cur = get(key);
        if (cur == null && !containsKey(key)) { put(key, value); return null; }
        return cur;
    }
    public V remove(Object key) {
        if (strategy == null || key == null) return map.remove(key);
        Object w = find((K) key);
        if (w == null) return null;
        keys.remove(w);
        return map.remove(w);
    }
    public void putAll(Map<? extends K, ? extends V> m) {
        for (Map.Entry<? extends K, ? extends V> e : m.entrySet()) put(e.getKey(), e.getValue());
    }
    public void clear() { map.clear(); keys.clear(); }
    public Set<K> keySet() {
        if (strategy == null) return (Set<K>) (Set<?>) map.keySet();
        return new HashSet<K>(keys.values());
    }
    public Collection<V> values() { return map.values(); }
    public Set<Map.Entry<K, V>> entrySet() {
        Set<Map.Entry<K, V>> out = new HashSet<Map.Entry<K, V>>();
        for (Map.Entry<Object, V> e : map.entrySet()) {
            K k = strategy == null || e.getKey() == null ? (K) e.getKey() : keys.get(e.getKey());
            out.add(new AbstractMap.SimpleEntry<K, V>(k, e.getValue()));
        }
        return out;
    }
    public boolean equals(Object o) { return o instanceof Map && entrySet().equals(((Map<?, ?>) o).entrySet()); }
    public int hashCode() { return entrySet().hashCode(); }
    public String toString() { return entrySet().toString(); }
}
