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
 * A map holds only the facts which its node holds a tuple for; any other fact reaches the node with a null tuple,
 * and the node decides if that is an error.
 * Thus a duplicate insert fails only if the node holds a tuple for the fact.
 */
@NullMarked
final class ImmediateClassPlan<A> extends ClassPlan<A> {

    /**
     * Index matches {@link #forEachNodes}.
     */
    private final Map<A, UniTuple<A>>[] factToTupleMaps;

    @SuppressWarnings("unchecked")
    ImmediateClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes) {
        this(factClass, forEachNodes, precomputeNodes, new Map[forEachNodes.length]);
        for (var i = 0; i < factToTupleMaps.length; i++) {
            factToTupleMaps[i] = HashMap.newHashMap(1000);
        }
    }

    private ImmediateClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes, Map<A, UniTuple<A>>[] factToTupleMaps) {
        super(factClass, forEachNodes, precomputeNodes);
        this.factToTupleMaps = factToTupleMaps;
    }

    @Override
    protected void insertForEach(A fact) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var tuple = forEachNodes[i].insertFact(fact);
            if (tuple != null && factToTupleMaps[i].put(fact, tuple) != null) {
                throw alreadyInserted(fact);
            }
        }
    }

    @Override
    protected void updateForEach(A fact, List<? super FactHandle<A>> dirtyHandleList) {
        for (var i = 0; i < forEachNodes.length; i++) {
            var tuple = factToTupleMaps[i].get(fact);
            var updated = forEachNodes[i].updateFact(fact, tuple);
            if (updated != tuple) { // The fact passed or failed the filter of the node.
                if (updated == null) {
                    factToTupleMaps[i].remove(fact);
                } else {
                    factToTupleMaps[i].put(fact, updated);
                }
            }
        }
    }

    @Override
    protected void retractForEach(A fact) {
        for (var i = 0; i < forEachNodes.length; i++) {
            forEachNodes[i].retractFact(fact, factToTupleMaps[i].remove(fact));
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected ClassPlan<A> withKeptNodes(AbstractForEachUniNode<A>[] keptForEachNodes, List<Integer> keptPositionList,
            AbstractPrecomputeNode<?>[] keptPrecomputeNodes) {
        Map<A, UniTuple<A>>[] keptFactToTupleMaps = new Map[keptForEachNodes.length];
        for (var i = 0; i < keptForEachNodes.length; i++) {
            keptFactToTupleMaps[i] = factToTupleMaps[keptPositionList.get(i)];
        }
        return new ImmediateClassPlan<>(factClass(), keptForEachNodes, keptPrecomputeNodes, keptFactToTupleMaps);
    }

}
