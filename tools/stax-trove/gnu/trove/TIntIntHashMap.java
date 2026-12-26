package gnu.trove;
import java.util.*;
public class TIntIntHashMap {
    private final HashMap<Integer, Integer> map = new HashMap<Integer, Integer>();
    public TIntIntHashMap() {}
    public TIntIntHashMap(int initialCapacity) {}
    public TIntIntHashMap(int initialCapacity, float loadFactor) {}
    public int put(int key, int value) {
        Integer prev = map.put(Integer.valueOf(key), Integer.valueOf(value));
        return prev == null ? 0 : prev.intValue();
    }
    public int putIfAbsent(int key, int value) {
        Integer prev = map.get(Integer.valueOf(key));
        if (prev == null) { map.put(Integer.valueOf(key), Integer.valueOf(value)); return 0; }
        return prev.intValue();
    }
    public int get(int key) {
        Integer v = map.get(Integer.valueOf(key));
        return v == null ? 0 : v.intValue();
    }
    public boolean containsKey(int key) { return map.containsKey(Integer.valueOf(key)); }
    public boolean containsValue(int value) { return map.containsValue(Integer.valueOf(value)); }
    public int remove(int key) {
        Integer prev = map.remove(Integer.valueOf(key));
        return prev == null ? 0 : prev.intValue();
    }
    public int size() { return map.size(); }
    public boolean isEmpty() { return map.isEmpty(); }
    public void clear() { map.clear(); }
    public int[] keys() {
        int[] out = new int[map.size()]; int i = 0;
        for (Integer k : map.keySet()) out[i++] = k.intValue();
        return out;
    }
    public int[] values() {
        int[] out = new int[map.size()]; int i = 0;
        for (Integer v : map.values()) out[i++] = v.intValue();
        return out;
    }
}
