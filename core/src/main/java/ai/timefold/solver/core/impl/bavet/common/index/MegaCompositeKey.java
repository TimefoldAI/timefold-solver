package ai.timefold.solver.core.impl.bavet.common.index;

import java.util.Arrays;

record MegaCompositeKey(Object... properties) implements CompositeKey {

    static final MegaCompositeKey EMPTY = new MegaCompositeKey();
    static final MegaCompositeKey SINGLE_NULL = new MegaCompositeKey((Object) null);

    @SuppressWarnings("unchecked")
    @Override
    public <Key_> Key_ get(int id) {
        return (Key_) properties[id];
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        // Each part uses equals(), as Joiners.equal() and the indexers do; deepEquals() would match arrays by content,
        // so a key change would go unnoticed and the tuple would stay in the bucket of its old key.
        return o instanceof MegaCompositeKey that &&
                Arrays.equals(properties, that.properties);
    }

    @Override
    public int hashCode() {
        // Often used in hash-based collections; the JDK-generated default is too slow. Consistent with equals().
        return Arrays.hashCode(properties);
    }

    @Override
    public String toString() {
        return Arrays.toString(properties);
    }

}
