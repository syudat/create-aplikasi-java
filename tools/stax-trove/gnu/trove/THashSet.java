package gnu.trove;
import java.util.*;
public class THashSet<E> implements Set<E> {
    private final THashMap<E, Boolean> map;
    public THashSet() { map = new THashMap<E, Boolean>(); }
    public THashSet(int initialCapacity) { map = new THashMap<E, Boolean>(); }
    public THashSet(int initialCapacity, float loadFactor) { map = new THashMap<E, Boolean>(); }
    public THashSet(TObjectHashingStrategy<E> strategy) { map = new THashMap<E, Boolean>(strategy); }
    public THashSet(int initialCapacity, TObjectHashingStrategy<E> strategy) { map = new THashMap<E, Boolean>(strategy); }
    public THashSet(Collection<? extends E> c) { map = new THashMap<E, Boolean>(); addAll(c); }
    public int size() { return map.size(); }
    public boolean isEmpty() { return map.isEmpty(); }
    public boolean contains(Object o) { return map.containsKey(o); }
    public Iterator<E> iterator() { return new ArrayList<E>(map.keySet()).iterator(); }
    public Object[] toArray() { return map.keySet().toArray(); }
    public <T> T[] toArray(T[] a) { return map.keySet().toArray(a); }
    public boolean add(E e) { return map.put(e, Boolean.TRUE) == null; }
    public boolean remove(Object o) { return map.remove(o) != null; }
    public boolean containsAll(Collection<?> c) { for (Object o : c) if (!contains(o)) return false; return true; }
    public boolean addAll(Collection<? extends E> c) { boolean r = false; for (E e : c) r |= add(e); return r; }
    public boolean retainAll(Collection<?> c) {
        boolean r = false;
        for (E e : new ArrayList<E>(map.keySet())) if (!c.contains(e)) { remove(e); r = true; }
        return r;
    }
    public boolean removeAll(Collection<?> c) { boolean r = false; for (Object o : c) r |= remove(o); return r; }
    public void clear() { map.clear(); }
    public boolean equals(Object o) { return o instanceof Set && size() == ((Set<?>) o).size() && containsAll((Set<?>) o); }
    public int hashCode() { int h = 0; for (E e : map.keySet()) h += e == null ? 0 : e.hashCode(); return h; }
    public String toString() { return map.keySet().toString(); }
}
