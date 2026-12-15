package ai.timefold.solver.core.impl.bavet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.timefold.solver.core.impl.bavet.common.AbstractPrecomputeNode;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;

import org.jspecify.annotations.NullMarked;

/**
 * Keeps one fact-to-tuple map for each for-each node; an update reaches each node at once.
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
            if (factToTupleMaps[i].putIfAbsent(fact, tuple == null ? NO_TUPLE : tuple) != null) {
                throw alreadyInserted(fact);
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void updateForEach(A fact, List<? super FactHandle<A>> dirtyHandleList) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var stored = factToTupleMaps[i].get(fact);
            if (stored == null) {
                throw neverInserted(fact);
            }
            var tuple = stored == NO_TUPLE ? null : (UniTuple<A>) stored;
            var updated = forEachNodes[i].updateFact(fact, tuple);
            if (updated != tuple) {
                factToTupleMaps[i].put(fact, updated == null ? NO_TUPLE : updated);
            }
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void retractForEach(A fact) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var stored = factToTupleMaps[i].remove(fact);
            if (stored == null) {
                throw neverInserted(fact);
            }
            forEachNodes[i].retractFact(fact, stored == NO_TUPLE ? null : (UniTuple<A>) stored);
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
