package ai.timefold.solver.core.impl.bavet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.impl.bavet.common.AbstractPrecomputeNode;
import ai.timefold.solver.core.impl.bavet.common.AbstractRootNode;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;

import org.jspecify.annotations.NullMarked;

/**
 * Root nodes of one concrete fact class in {@link AbstractSession}, and the tuples of its facts.
 * Precompute nodes receive every insert, update and retract at once;
 * the subclass decides how the for-each nodes receive them.
 * {@link #update(Object, List)} stays small, so the JIT inlines it and the loop of the subclass into the session.
 */
@NullMarked
abstract sealed class ClassPlan<A>
        permits ImmediateClassPlan, DeferredClassPlan {

    private final Class<A> factClass;
    protected final AbstractForEachUniNode<A>[] forEachNodes;
    private final AbstractPrecomputeNode<?>[] precomputeNodes;

    protected ClassPlan(Class<A> factClass, AbstractForEachUniNode<A>[] forEachNodes,
            AbstractPrecomputeNode<?>[] precomputeNodes) {
        this.factClass = factClass;
        this.forEachNodes = forEachNodes;
        this.precomputeNodes = precomputeNodes;
    }

    /**
     * @param deferred true if updates of the for-each nodes wait until {@link FactHandle#flush()}
     */
    @SuppressWarnings("unchecked")
    static <A> ClassPlan<A> of(Class<A> factClass, List<AbstractRootNode<?>> rootNodeList, boolean deferred) {
        var forEachNodeList = new ArrayList<AbstractForEachUniNode<A>>();
        var precomputeNodeList = new ArrayList<AbstractPrecomputeNode<?>>();
        for (var node : rootNodeList) {
            switch (node) {
                case AbstractForEachUniNode<?> forEachNode ->
                    forEachNodeList.add((AbstractForEachUniNode<A>) forEachNode);
                case AbstractPrecomputeNode<?> precomputeNode -> precomputeNodeList.add(precomputeNode);
                default -> throw new IllegalStateException("Impossible state: unknown root node (%s)."
                        .formatted(node));
            }
        }
        AbstractForEachUniNode<A>[] forEachNodes = forEachNodeList.toArray(AbstractForEachUniNode[]::new);
        var precomputeNodes = precomputeNodeList.toArray(AbstractPrecomputeNode[]::new);
        if (deferred && forEachNodes.length > 0) {
            return new DeferredClassPlan<>(factClass, forEachNodes, precomputeNodes);
        }
        return new ImmediateClassPlan<>(factClass, forEachNodes, precomputeNodes);
    }

    final Class<A> factClass() {
        return factClass;
    }

    final void insert(A fact) {
        for (var node : precomputeNodes) {
            node.insert(fact);
        }
        insertForEach(fact);
    }

    /**
     * @return true if no root node accepts the class; then inserts, updates and retracts do nothing
     */
    final boolean hasNoNodes() {
        return forEachNodes.length == 0 && precomputeNodes.length == 0;
    }

    /**
     * @param dirtyHandleList receives the handle of the fact if the plan defers the update and the handle was clean
     */
    final void update(A fact, List<? super FactHandle<A>> dirtyHandleList) {
        for (var node : precomputeNodes) {
            node.update(fact);
        }
        updateForEach(fact, dirtyHandleList);
    }

    final void retract(A fact) {
        for (var node : precomputeNodes) {
            node.retract(fact);
        }
        retractForEach(fact);
    }

    /**
     * @return a plan with the same facts, without the inactive nodes
     */
    @SuppressWarnings("unchecked")
    final ClassPlan<A> withoutInactiveNodes(Predicate<AbstractRootNode<?>> isActive) {
        var keptPositionList = new ArrayList<Integer>();
        for (var i = 0; i < forEachNodes.length; i++) {
            if (isActive.test(forEachNodes[i])) {
                keptPositionList.add(i);
            }
        }
        AbstractForEachUniNode<A>[] keptForEachNodes = new AbstractForEachUniNode[keptPositionList.size()];
        for (var i = 0; i < keptForEachNodes.length; i++) {
            keptForEachNodes[i] = forEachNodes[keptPositionList.get(i)];
        }
        var keptPrecomputeNodes = Arrays.stream(precomputeNodes)
                .filter(isActive)
                .toArray(AbstractPrecomputeNode[]::new);
        return withKeptNodes(keptForEachNodes, keptPositionList, keptPrecomputeNodes);
    }

    protected abstract void insertForEach(A fact);

    protected abstract void updateForEach(A fact, List<? super FactHandle<A>> dirtyHandleList);

    protected abstract void retractForEach(A fact);

    /**
     * @param keptPositionList for each kept node, its position in {@link #forEachNodes}; ascending
     */
    protected abstract ClassPlan<A> withKeptNodes(AbstractForEachUniNode<A>[] keptForEachNodes,
            List<Integer> keptPositionList, AbstractPrecomputeNode<?>[] keptPrecomputeNodes);

    protected static IllegalStateException alreadyInserted(Object fact) {
        return new IllegalStateException("""
                The fact (%s) was already inserted.
                Maybe your entities mistakenly equal each other?
                Maybe your @%s's collection properties contain duplicates?"""
                .formatted(fact, PlanningSolution.class.getSimpleName()));
    }

}
