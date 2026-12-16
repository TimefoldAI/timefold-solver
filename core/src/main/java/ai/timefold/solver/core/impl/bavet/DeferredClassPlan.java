package ai.timefold.solver.core.impl.bavet;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.timefold.solver.core.impl.bavet.common.AbstractPrecomputeNode;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;

import org.jspecify.annotations.NullMarked;

/**
 * Keeps one {@link FactHandle} for each fact; an update only marks the handle dirty,
 * and {@link FactHandle#flush()} updates each dirty fact once in each node.
 */
@NullMarked
final class DeferredClassPlan<A> extends ClassPlan<A> {

    private final Map<A, FactHandle<A>> handleMap;

    DeferredClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes) {
        this(factClass, forEachNodes, precomputeNodes, HashMap.newHashMap(1000));
    }

    private DeferredClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes, Map<A, FactHandle<A>> handleMap) {
        super(factClass, forEachNodes, precomputeNodes);
        this.handleMap = handleMap;
    }

    @Override
    protected void insertForEach(A fact) {
        var handle = handleMap.get(fact);
        if (handle == null) {
            handle = new FactHandle<>(fact, forEachNodes);
            handleMap.put(fact, handle);
        } else if (!handle.isInsertable()) {
            throw alreadyInserted(fact);
        }
        handle.insert();
    }

    @Override
    protected void updateForEach(A fact, List<? super FactHandle<A>> dirtyHandleList) {
        var handle = handleMap.get(fact);
        if (handle == null) { // The nodes decide at flush if an unknown fact is an error.
            handle = new FactHandle<>(fact, forEachNodes);
            handleMap.put(fact, handle);
        }
        if (handle.markDirty()) {
            dirtyHandleList.add(handle);
        }
    }

    @Override
    protected void retractForEach(A fact) {
        var handle = handleMap.remove(fact);
        if (handle == null) { // The nodes decide if an unknown fact is an error.
            handle = new FactHandle<>(fact, forEachNodes);
        }
        handle.retract();
    }

    /**
     * @return a plan with the same handles, which keep only the tuples of the kept nodes
     */
    @Override
    protected ClassPlan<A> withKeptNodes(AbstractForEachUniNode<A>[] keptForEachNodes, List<Integer> keptPositionList,
            AbstractPrecomputeNode<?>[] keptPrecomputeNodes) {
        for (var handle : handleMap.values()) {
            handle.retarget(keptForEachNodes, keptPositionList);
        }
        return new DeferredClassPlan<>(factClass(), keptForEachNodes, keptPrecomputeNodes, handleMap);
    }

}
