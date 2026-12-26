package gnu.trove;
public interface TObjectHashingStrategy<T> {
    int computeHashCode(T object);
    boolean equals(T o1, T o2);
}
