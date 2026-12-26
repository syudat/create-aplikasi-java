package gnu.trove;
public interface TObjectIntIterator<T> {
    boolean hasNext();
    void advance();
    T key();
    int value();
    int setValue(int val);
    void remove();
}
