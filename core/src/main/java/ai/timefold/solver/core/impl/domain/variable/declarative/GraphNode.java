package ai.timefold.solver.core.impl.domain.variable.declarative;

import java.util.List;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public record GraphNode<Solution_>(Object entity, List<VariableUpdater<Solution_>> variableReferences,
        int graphNodeId, int entityId, int @Nullable [] groupEntityIds, boolean hasDynamicEdges,
        boolean isLoopable) {

    public GraphNode(Object entity, List<VariableUpdater<Solution_>> variableReferences, int graphNodeId, int entityId,
            int @Nullable [] groupEntityIds, boolean hasDynamicEdges) {
        this(entity, variableReferences, graphNodeId, entityId, groupEntityIds, hasDynamicEdges,
                variableReferences.stream().anyMatch(VariableUpdater::isLoopable));
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof GraphNode<?> that))
            return false;
        return graphNodeId == that.graphNodeId;
    }

    @Override
    public int hashCode() {
        return Integer.hashCode(graphNodeId);
    }

    @Override
    public String toString() {
        return entity + ":" + variableReferences.stream().map(VariableUpdater::id).toList();
    }
}
