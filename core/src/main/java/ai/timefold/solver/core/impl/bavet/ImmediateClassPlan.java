package ai.timefold.solver.core.impl.bavet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.timefold.solver.core.impl.bavet.common.AbstractPrecomputeNode;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Keeps one fact-to-tuple map for each for-each node; an update reaches each node at once.
 * A fact missing from a map reaches its node with a null tuple; the node decides if that is an error.
 */
@NullMarked
final class ImmediateClassPlan<A> extends ClassPlan<A> {

    /**
     * Value of a fact map for a fact which its node holds no tuple for.
     */
    private static final Object NO_TUPLE = new Object();

    /**
     * Index matches {@link #forEachNodes}; value is the tuple or {@link #NO_TUPLE}.
     */
    private final Map<A, Object>[] factToTupleMaps;

    @SuppressWarnings("unchecked")
    ImmediateClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes) {
        this(factClass, forEachNodes, precomputeNodes, new Map[forEachNodes.length]);
        for (var i = 0; i < factToTupleMaps.length; i++) {
            factToTupleMaps[i] = HashMap.newHashMap(1000);
        }
    }

    private ImmediateClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes, Map<A, Object>[] factToTupleMaps) {
        super(factClass, forEachNodes, precomputeNodes);
        this.factToTupleMaps = factToTupleMaps;
    }

    @Override
    protected void insertForEach(A fact) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var tuple = forEachNodes[i].insertFact(fact);
            if (factToTupleMaps[i].putIfAbsent(fact, tupleOrSentinel(tuple)) != null) {
                throw alreadyInserted(fact);
            }
        }
    }

    private static <A> Object tupleOrSentinel(@Nullable UniTuple<A> tuple) {
        return tuple == null ? NO_TUPLE : tuple;
    }

    @Override
    void update(A fact, List<? super FactHandle<A>> dirtyHandleList) {
        for (var node : precomputeNodes) {
            node.update(fact);
        }
        for (var i = 0; i < forEachNodes.length; i++) {
            var stored = factToTupleMaps[i].get(fact);
            var tuple = ImmediateClassPlan.<A> toTuple(stored);
            var updated = forEachNodes[i].updateFact(fact, tuple);
            if (updated != tuple) {
                factToTupleMaps[i].put(fact, tupleOrSentinel(updated));
            }
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static <A> @Nullable UniTuple<A> toTuple(@Nullable Object stored) {
        if (stored instanceof UniTuple tuple) {
            return tuple;
        } else {
            return null;
        }
    }

    @Override
    protected void retractForEach(A fact) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var stored = factToTupleMaps[i].remove(fact);
            var tuple = ImmediateClassPlan.<A> toTuple(stored);
            forEachNodes[i].retractFact(fact, tuple);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected ClassPlan<A> withKeptNodes(AbstractForEachUniNode<A>[] keptForEachNodes, List<Integer> keptPositionList,
            AbstractPrecomputeNode<?>[] keptPrecomputeNodes) {
        Map<A, Object>[] keptFactToTupleMaps = new Map[keptForEachNodes.length];
        for (var i = 0; i < keptForEachNodes.length; i++) {
            keptFactToTupleMaps[i] = factToTupleMaps[keptPositionList.get(i)];
        }
        return new ImmediateClassPlan<>(factClass(), keptForEachNodes, keptPrecomputeNodes, keptFactToTupleMaps);
    }

}
