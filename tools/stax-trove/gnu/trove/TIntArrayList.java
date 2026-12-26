package gnu.trove;
import java.util.*;
public class TIntArrayList {
    private final ArrayList<Integer> list = new ArrayList<Integer>();
    public TIntArrayList() {}
    public TIntArrayList(int capacity) {}
    public TIntArrayList(int[] array) { for (int v : array) add(v); }
    public void add(int val) { list.add(Integer.valueOf(val)); }
    public int get(int index) { return list.get(index).intValue(); }
    public int set(int index, int val) { return list.set(index, Integer.valueOf(val)).intValue(); }
    public int size() { return list.size(); }
    public boolean isEmpty() { return list.isEmpty(); }
    public void clear() { list.clear(); }
    public boolean contains(int val) { return list.contains(Integer.valueOf(val)); }
    public int[] toNativeArray() {
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).intValue();
        return out;
    }
    public int[] toArray() { return toNativeArray(); }
}
