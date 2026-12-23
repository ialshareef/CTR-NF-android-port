package android.util;

/** Stand-in for tests: keys in ascending order, as Android's. */
public class SparseArray<E> {
    private final java.util.TreeMap<Integer, E> map = new java.util.TreeMap<>();
    public void put(int k, E v) { map.put(k, v); }
    public E get(int k) { return map.get(k); }
    public void remove(int k) { map.remove(k); }
    public void clear() { map.clear(); }
    public int size() { return map.size(); }
    public int keyAt(int i) { return new java.util.ArrayList<>(map.keySet()).get(i); }
    public E valueAt(int i) { return new java.util.ArrayList<>(map.values()).get(i); }
}
