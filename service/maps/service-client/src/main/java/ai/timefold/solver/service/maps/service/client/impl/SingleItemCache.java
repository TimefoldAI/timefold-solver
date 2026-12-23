package ai.timefold.solver.service.maps.service.client.impl;

public class SingleItemCache<T> {

    private Object key;
    private T item;

    public boolean isInCache(Object key) {
        return key.equals(this.key);
    }

    public void put(Object key, T item) {
        this.key = key;
        this.item = item;
    }

    public T get() {
        return item;
    }

    public void delete() {
        key = null;
        item = null;
    }

}
