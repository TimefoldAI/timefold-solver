package ai.timefold.solver.core.impl.domain.variable.declarative;

import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

final class AffectedEntitiesUpdater<Solution_>
        implements Consumer<BitSet> {

    // From WorkingReferenceGraph.
    private final BaseTopologicalOrderGraph graph;
    private final List<GraphNode<Solution_>> nodeList; // Immutable.
    private final ChangedVariableNotifier<Solution_> changedVariableNotifier;

    // Internal state; expensive to create, therefore we reuse.
    private final LoopedTracker loopedTracker;
    private final BitSet visited;
    private final BitSet visitedComponents;
    private final boolean ignoreInconsistentSolutions;
    private final NodeTopologicalOrderQueue changeQueue;
    private boolean consistencyProcessed;

    AffectedEntitiesUpdater(BaseTopologicalOrderGraph graph, List<GraphNode<Solution_>> nodeList,
            Function<Object, List<GraphNode<Solution_>>> entityToContainingNode,
            int entityCount, ChangedVariableNotifier<Solution_> changedVariableNotifier,
            boolean ignoreInconsistentSolutions) {
        this.graph = graph;
        this.nodeList = nodeList;
        this.changedVariableNotifier = changedVariableNotifier;
        var instanceCount = nodeList.size();
        this.loopedTracker = new LoopedTracker(instanceCount,
                createNodeToEntityNodes(entityCount, nodeList, entityToContainingNode));
        this.visited = new BitSet(instanceCount);
        this.visitedComponents = new BitSet(instanceCount);
        this.changeQueue = new NodeTopologicalOrderQueue(graph, instanceCount);
        this.ignoreInconsistentSolutions = ignoreInconsistentSolutions;
        this.consistencyProcessed = false;
    }

    static <Solution_> int[][] createNodeToEntityNodes(int entityCount,
            List<GraphNode<Solution_>> nodeList,
            Function<Object, List<GraphNode<Solution_>>> entityToContainingNode) {
        record EntityIdPair(Object entity, int entityId) {
            @Override
            public boolean equals(Object o) {
                if (!(o instanceof EntityIdPair that))
                    return false;
                return entityId == that.entityId;
            }

            @Override
            public int hashCode() {
                return Objects.hashCode(entityId);
            }
        }
        int[][] out = new int[entityCount][];
        var entityIdPairSet = nodeList.stream()
                .map(node -> new EntityIdPair(node.entity(), node.entityId()))
                .collect(Collectors.toSet());
        for (var entityIdPair : entityIdPairSet) {
            out[entityIdPair.entityId()] = entityToContainingNode.apply(entityIdPair.entity).stream()
                    .mapToInt(GraphNode::graphNodeId)
                    .toArray();
        }
        return out;
    }

    @Override
    public void accept(BitSet changed) {
        initializeChangeQueue(changed);

        while (!changeQueue.isEmpty()) {
            // The queue holds each node at most once, so a polled node is never one that was already visited.
            var nextNode = changeQueue.poll();
            visited.set(nextNode);
            var shadowVariable = nodeList.get(nextNode);
            var isChanged = updateEntityShadowVariables(shadowVariable, graph.isLooped(loopedTracker, nextNode));

            if (isChanged) {
                var iterator = graph.nodeForwardEdges(nextNode);
                while (iterator.hasNext()) {
                    var nextNodeForwardEdge = iterator.nextInt();
                    if (!visited.get(nextNodeForwardEdge)) {
                        changeQueue.offer(nextNodeForwardEdge);
                    }
                }
            }
        }

        // Prepare for the next time updateChanged() is called.
        // No need to clear changeQueue, as that already finishes empty.
        consistencyProcessed = true;
        loopedTracker.clear();
        visited.clear();
        visitedComponents.clear();
    }

    private void initializeChangeQueue(BitSet changed) {
        // BitSet iteration: get the first set bit at or after 0,
        // then get the first set bit after that bit.
        // Iteration ends when nextSetBit returns -1.
        // This has the potential to overflow, since to do the
        // test, we necessarily need to do nextSetBit(i + 1),
        // and i + 1 can be negative if Integer.MAX_VALUE is set
        // in the BitSet.
        // This should never happen, since arrays in Java are limited
        // to slightly less than Integer.MAX_VALUE.
        for (var i = changed.nextSetBit(0); i >= 0; i = changed.nextSetBit(i + 1)) {
            changeQueue.offer(i);
            if (i == Integer.MAX_VALUE) {
                break; // or (i+1) would overflow
            }
        }
        changed.clear();
    }

    private boolean updateEntityShadowVariables(GraphNode<Solution_> entityVariable, boolean isVariableInconsistent) {
        if (entityVariable.isLoopable()) {
            if (isVariableInconsistent) {
                return updateLoopableVariable(entityVariable);
            } else if (visitedComponents.get(graph.getTopologicalOrder(entityVariable.graphNodeId()))) {
                // variable was already updated and was in a loop; queue next nodes
                return true;
            }
        }

        var entity = entityVariable.entity();
        var shadowVariableReferences = entityVariable.variableReferences();
        var anyChanged = false;

        // Do not need to update anyChanged here; the graph already marked
        // all nodes whose looped status changed for us

        if (!(ignoreInconsistentSolutions && consistencyProcessed)) {
            anyChanged |= updateConsistencyOfNode(entityVariable);
        }

        for (var shadowVariableReference : shadowVariableReferences) {
            anyChanged |= shadowVariableReference.update(entity, isVariableInconsistent, changedVariableNotifier);
        }

        return anyChanged;
    }

    private boolean updateConsistencyOfNode(GraphNode<Solution_> node) {
        var entity = node.entity();
        var shadowVariableReferences = node.variableReferences();
        var entityConsistencyState = shadowVariableReferences.get(0).entityConsistencyState();
        var anyChanged = false;

        var groupEntities = shadowVariableReferences.get(0).groupEntities();
        var groupEntityIds = node.groupEntityIds();

        if (groupEntities != null) {
            for (var i = 0; i < groupEntityIds.length; i++) {
                var groupEntity = groupEntities[i];
                var groupEntityId = groupEntityIds[i];
                anyChanged |=
                        updateLoopedStatusOfEntity(groupEntity, groupEntityId, entityConsistencyState);
            }
        } else {
            anyChanged |=
                    updateLoopedStatusOfEntity(entity, node.entityId(), entityConsistencyState);
        }
        return anyChanged;
    }

    private boolean updateLoopableVariable(GraphNode<Solution_> nodeInComponent) {
        // All nodes in the same SCC have the same topological order
        var componentRepresentative = nodeInComponent.graphNodeId();
        var componentId = graph.getTopologicalOrder(componentRepresentative);
        if (visitedComponents.get(componentId)) {
            return true;
        }
        visitedComponents.set(componentId);
        var componentIterator = graph.nodeComponent(componentRepresentative);
        var anyNonLoopable = false;

        // First, set all values in the component to null
        while (componentIterator.hasNext()) {
            var node = componentIterator.next();
            var graphNode = nodeList.get(node);
            anyNonLoopable |= !graphNode.isLoopable();
            var variableReferences = graphNode.variableReferences();
            for (var i = 0; i < variableReferences.size(); i++) {
                variableReferences.get(i).update(graphNode.entity(), true,
                        changedVariableNotifier);
            }
        }

        if (anyNonLoopable) {
            // the loop has some non-loopable variables; cannot sanely settle the loop
            componentIterator = graph.nodeComponent(componentRepresentative);
            while (componentIterator.hasNext()) {
                var node = componentIterator.next();
                updateConsistencyOfNode(nodeList.get(node));
            }
            return true;
        }

        // Next, do the first calculation
        componentIterator = graph.nodeComponent(componentRepresentative);
        while (componentIterator.hasNext()) {
            var node = componentIterator.next();
            var graphNode = nodeList.get(node);
            var variableReferences = graphNode.variableReferences();
            for (var i = 0; i < variableReferences.size(); i++) {
                variableReferences.get(i).update(graphNode.entity(), false,
                        changedVariableNotifier);
            }
        }

        // Now, do a second calculation, to verify nothing changed,
        // and if something changed, a third one, to see if it settled
        var anyChanged = false;
        for (int loopCount = 0; loopCount < 2; loopCount++) {
            anyChanged = false;
            componentIterator = graph.nodeComponent(componentRepresentative);
            while (componentIterator.hasNext()) {
                var node = componentIterator.next();
                var graphNode = nodeList.get(node);
                var variableReferences = graphNode.variableReferences();
                for (var i = 0; i < variableReferences.size(); i++) {
                    if (variableReferences.get(i).update(graphNode.entity(), false,
                            changedVariableNotifier)) {
                        anyChanged = true;
                        break;
                    }
                }
            }
            if (!anyChanged) {
                break;
            }
        }

        if (anyChanged) {
            // Something changed, so revert values to null
            componentIterator = graph.nodeComponent(componentRepresentative);
            while (componentIterator.hasNext()) {
                var node = componentIterator.next();
                var graphNode = nodeList.get(node);
                var variableReferences = graphNode.variableReferences();
                updateConsistencyOfNode(nodeList.get(node));
                for (var i = 0; i < variableReferences.size(); i++) {
                    variableReferences.get(i).update(graphNode.entity(), true,
                            changedVariableNotifier);
                }
            }
            return true;
        }

        // Nothing changed, so set all nodes in the component as non-looped
        componentIterator = graph.nodeComponent(componentRepresentative);
        while (componentIterator.hasNext()) {
            var node = componentIterator.next();
            loopedTracker.mark(node, LoopedStatus.NOT_LOOPED);
            var entityNode = nodeList.get(node);
            // Note: this is not fully safe if someone uses both loopable and not-loopable variables
            // on the same entity, where the non-loopable variable is in a separate loop than the loopable variable,
            // but for a prototype that only has loopable variables it works
            if (entityNode.groupEntityIds() != null) {
                for (var entityId : entityNode.groupEntityIds()) {
                    loopedTracker.entityOverride(entityId, LoopedStatus.NOT_LOOPED);
                }
            } else {
                loopedTracker.entityOverride(entityNode.entityId(), LoopedStatus.NOT_LOOPED);
            }
        }
        componentIterator = graph.nodeComponent(componentRepresentative);
        while (componentIterator.hasNext()) {
            updateConsistencyOfNode(nodeList.get(componentIterator.next()));
        }
        return true;
    }

    private <Entity_> boolean updateLoopedStatusOfEntity(Entity_ entity, int entityId,
            EntityConsistencyState<Solution_, Entity_> entityConsistencyState) {
        var oldLooped = entityConsistencyState.getEntityInconsistentValue(entity);
        var isEntityLooped = loopedTracker.isEntityInconsistent(graph, entityId, oldLooped);
        if (!Objects.equals(oldLooped, isEntityLooped)) {
            entityConsistencyState.setEntityIsInconsistent(changedVariableNotifier, entity, isEntityLooped);
        }
        // We return true if the entity's loop status changed at any point;
        // Since an entity might correspond to multiple nodes, we want all nodes
        // for that entity to be marked as changed, not just the first node the
        // updater encounters
        return loopedTracker.didEntityInconsistentStatusChange(entityId);
    }

    /**
     * See {@link ConsistencyTracker#setUnknownConsistencyValues}
     */
    void setUnknownInconsistencyValues() {
        for (var node : nodeList) {
            var entityConsistencyState = node.variableReferences().get(0).entityConsistencyState();
            if (node.groupEntityIds() != null) {
                for (var i = 0; i < node.groupEntityIds().length; i++) {
                    var groupEntity = node.variableReferences().get(0).groupEntities()[i];
                    var groupEntityId = node.groupEntityIds()[i];
                    updateLoopedStatusOfEntitySkippingProcessor(groupEntity, groupEntityId, entityConsistencyState);
                }
            } else {
                updateLoopedStatusOfEntitySkippingProcessor(node.entity(), node.entityId(), entityConsistencyState);
            }
        }
    }

    private <Entity_> void updateLoopedStatusOfEntitySkippingProcessor(Entity_ entity, int entityId,
            EntityConsistencyState<Solution_, Entity_> entityConsistencyState) {
        var oldLooped = entityConsistencyState.getEntityInconsistentValueFromProcessorOrNull(entity);
        if (oldLooped == null) {
            var isEntityLooped = loopedTracker.isEntityInconsistent(graph, entityId, oldLooped);
            entityConsistencyState.setEntityIsInconsistentSkippingProcessor(entity, isEntityLooped);
        } else {
            entityConsistencyState.setEntityIsInconsistentSkippingProcessor(entity, oldLooped);
        }
    }

}
