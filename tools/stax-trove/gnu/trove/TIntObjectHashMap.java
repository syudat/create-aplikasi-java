package gnu.trove;
import java.util.*;
public class TIntObjectHashMap<V> {
    private final HashMap<Integer, V> map = new HashMap<Integer, V>();
    public TIntObjectHashMap() {}
    public TIntObjectHashMap(int initialCapacity) {}
    public TIntObjectHashMap(int initialCapacity, float loadFactor) {}
    public TIntObjectHashMap(int initialCapacity, float loadFactor, int noEntryKey) {}
    public V put(int key, V value) { return map.put(Integer.valueOf(key), value); }
    public V putIfAbsent(int key, V value) {
        V cur = map.get(Integer.valueOf(key));
        if (cur == null && !map.containsKey(Integer.valueOf(key))) { map.put(Integer.valueOf(key), value); return null; }
        return cur;
    }
    public V get(int key) { return map.get(Integer.valueOf(key)); }
    public V remove(int key) { return map.remove(Integer.valueOf(key)); }
    public boolean containsKey(int key) { return map.containsKey(Integer.valueOf(key)); }
    public boolean containsValue(Object value) { return map.containsValue(value); }
    public int size() { return map.size(); }
    public boolean isEmpty() { return map.isEmpty(); }
    public void clear() { map.clear(); }
    public int[] keys() {
        int[] out = new int[map.size()]; int i = 0;
        for (Integer k : map.keySet()) out[i++] = k.intValue();
        return out;
    }
    public Object[] values() { return map.values().toArray(); }
    public boolean forEachEntry(TIntObjectProcedure<? super V> procedure) {
        for (Map.Entry<Integer, V> e : map.entrySet()) {
            if (!procedure.execute(e.getKey().intValue(), e.getValue())) return false;
        }
        return true;
    }
    public boolean forEachKey(TIntProcedure procedure) {
        for (Integer k : map.keySet()) if (!procedure.execute(k.intValue())) return false;
        return true;
    }
    public boolean forEachValue(TObjectProcedure<? super V> procedure) {
        for (V v : map.values()) if (!procedure.execute(v)) return false;
        return true;
    }
}
