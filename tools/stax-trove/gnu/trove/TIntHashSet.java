package gnu.trove;
import java.util.*;
public class TIntHashSet {
    private final HashSet<Integer> set = new HashSet<Integer>();
    public TIntHashSet() {}
    public TIntHashSet(int initialCapacity) {}
    public TIntHashSet(int[] array) { for (int v : array) add(v); }
    public boolean add(int val) { return set.add(Integer.valueOf(val)); }
    public boolean contains(int val) { return set.contains(Integer.valueOf(val)); }
    public boolean remove(int val) { return set.remove(Integer.valueOf(val)); }
    public int size() { return set.size(); }
    public boolean isEmpty() { return set.isEmpty(); }
    public void clear() { set.clear(); }
    public int[] toArray() {
        int[] out = new int[set.size()]; int i = 0;
        for (Integer v : set) out[i++] = v.intValue();
        return out;
    }
    public boolean forEach(TIntProcedure procedure) {
        for (Integer v : set) if (!procedure.execute(v.intValue())) return false;
        return true;
    }
}
