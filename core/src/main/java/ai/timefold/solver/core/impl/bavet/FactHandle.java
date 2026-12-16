package ai.timefold.solver.core.impl.bavet;

import java.util.Arrays;
import java.util.List;

import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * The tuples of one fact of a deferred class in {@link AbstractSession}, by position in its for-each nodes.
 * Updates mark the handle dirty; {@link #flush()} sends them to the nodes.
 */
@NullMarked
final class FactHandle<A> {

    private final A fact;
    private final @Nullable UniTuple<A>[] tuples;

    private AbstractForEachUniNode<A>[] forEachNodes;
    private boolean inserted = false;
    private boolean dirty = false;
    private boolean retracted = false;

    @SuppressWarnings("unchecked")
    FactHandle(A fact, AbstractForEachUniNode<A>[] forEachNodes) {
        this.fact = fact;
        this.forEachNodes = forEachNodes;
        this.tuples = new UniTuple[forEachNodes.length];
    }

    /**
     * Inserts the fact into the nodes and keeps the tuples they create; call once.
     */
    void insert() {
        inserted = true;
        for (var i = 0; i < forEachNodes.length; i++) {
            tuples[i] = forEachNodes[i].insert(fact);
        }
    }

    /**
     * @return true if an update of an unknown fact created the handle, and no node holds a tuple for the fact
     */
    boolean isInsertable() {
        if (inserted) {
            return false;
        }
        for (var tuple : tuples) {
            if (tuple != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return true if the handle was clean; the caller then queues it for {@link #flush()}
     */
    boolean markDirty() {
        if (dirty) {
            return false;
        }
        dirty = true;
        return true;
    }

    /**
     * Retracts the tuples from the nodes; a queued handle then skips its {@link #flush()}.
     */
    void retract() {
        retracted = true;
        for (var i = 0; i < forEachNodes.length; i++) {
            forEachNodes[i].retract(fact, tuples[i]);
        }
    }

    void flush() {
        dirty = false;
        if (retracted) {
            return;
        }
        for (var i = 0; i < forEachNodes.length; i++) {
            tuples[i] = forEachNodes[i].update(fact, tuples[i]);
        }
    }

    /**
     * Keeps the tuples of the kept nodes only.
     *
     * @param keptNodes the new for-each nodes
     * @param keptPositionList for each kept node, its position in the old nodes; ascending
     */
    void retarget(AbstractForEachUniNode<A>[] keptNodes, List<Integer> keptPositionList) {
        for (var i = 0; i < keptNodes.length; i++) { // Positions only shift left.
            tuples[i] = tuples[keptPositionList.get(i)];
        }
        Arrays.fill(tuples, keptNodes.length, tuples.length, null);
        forEachNodes = keptNodes;
    }

}
