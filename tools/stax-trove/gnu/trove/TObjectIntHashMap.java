package gnu.trove;
import java.util.*;
public class TObjectIntHashMap<T> {
    private final HashMap<T, Integer> map = new HashMap<T, Integer>();
    public TObjectIntHashMap() {}
    public TObjectIntHashMap(int initialCapacity) {}
    public TObjectIntHashMap(int initialCapacity, float loadFactor) {}
    public int put(T key, int value) {
        Integer prev = map.put(key, Integer.valueOf(value));
        return prev == null ? 0 : prev.intValue();
    }
    public int putIfAbsent(T key, int value) {
        Integer prev = map.get(key);
        if (prev == null) { map.put(key, Integer.valueOf(value)); return 0; }
        return prev.intValue();
    }
    public int get(Object key) {
        Integer v = map.get(key);
        return v == null ? 0 : v.intValue();
    }
    public boolean contains(Object key) { return map.containsKey(key); }
    public boolean containsKey(Object key) { return map.containsKey(key); }
    public boolean containsValue(int value) { return map.containsValue(Integer.valueOf(value)); }
    public int remove(Object key) {
        Integer prev = map.remove(key);
        return prev == null ? 0 : prev.intValue();
    }
    public int size() { return map.size(); }
    public boolean isEmpty() { return map.isEmpty(); }
    public void clear() { map.clear(); }
    public Object[] keys() { return map.keySet().toArray(); }
    public int[] values() {
        int[] out = new int[map.size()]; int i = 0;
        for (Integer v : map.values()) out[i++] = v.intValue();
        return out;
    }
    public TObjectIntIterator<T> iterator() {
        final Iterator<Map.Entry<T, Integer>> it = map.entrySet().iterator();
        return new TObjectIntIterator<T>() {
            private Map.Entry<T, Integer> cur;
            public boolean hasNext() { return it.hasNext(); }
            public void advance() { cur = it.next(); }
            public T key() { return cur.getKey(); }
            public int value() { return cur.getValue().intValue(); }
            public int setValue(int val) { return cur.setValue(Integer.valueOf(val)).intValue(); }
            public void remove() { it.remove(); }
        };
    }
}
