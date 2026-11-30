package ai.timefold.solver.core.impl.domain.variable;

import java.util.Objects;
import java.util.function.Consumer;

import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.inverserelation.InverseRelationShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.NextElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.PreviousElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.score.director.InnerScoreDirector;
import ai.timefold.solver.core.impl.score.director.ValueRangeManager;
import ai.timefold.solver.core.preview.api.domain.metamodel.ElementPosition;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
final class DefaultListVariableState<Solution_> implements ListVariableState<Solution_, Object, Object> {

    private final ListVariableDescriptor<Solution_> sourceVariableDescriptor;
    private final ListVariableStateCarrier<Solution_> stateCarrier;

    private boolean previousExternalized = false;
    private boolean nextExternalized = false;

    @Nullable
    private Solution_ workingSolution;
    @Nullable
    private ValueRangeManager<Solution_> valueRangeManager;
    // Negative if the values of the list variable's value range are not counted since the last reset.
    private long cachedValueCount = -1L;

    public DefaultListVariableState(ListVariableDescriptor<Solution_> sourceVariableDescriptor,
            Consumer<Object> notifier) {
        this.sourceVariableDescriptor = sourceVariableDescriptor;
        this.stateCarrier = new ListVariableStateCarrier<>(sourceVariableDescriptor, notifier);
    }

    @Override
    public void externalize(IndexShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        stateCarrier.linkShadowVariable(shadowVariableDescriptor);
    }

    @Override
    public void externalize(InverseRelationShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        stateCarrier.linkShadowVariable(shadowVariableDescriptor);
    }

    @Override
    public void externalize(PreviousElementShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        stateCarrier.linkShadowVariable(shadowVariableDescriptor);
        previousExternalized = true;
    }

    @Override
    public void externalize(NextElementShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        stateCarrier.linkShadowVariable(shadowVariableDescriptor);
        nextExternalized = true;
    }

    @Override
    public int getIndexOrFail(Object planningValue) {
        var index = stateCarrier.getIndex(planningValue);
        if (index < 0) {
            throw new IllegalStateException("The element (%s) is not assigned to any list variable.".formatted(planningValue));
        }
        return index;
    }

    @Override
    public int getIndexOrElse(Object planningValue, int defaultValue) {
        var index = stateCarrier.getIndex(planningValue);
        if (index < 0) {
            return defaultValue;
        }
        return index;
    }

    @Override
    public void resetWorkingSolution(InnerScoreDirector<Solution_, ?> scoreDirector) {
        this.workingSolution = scoreDirector.getWorkingSolution();
        this.valueRangeManager = scoreDirector.getValueRangeManager();
        // Counting the values requires the value range, which is only built when the unassigned count is requested.
        this.cachedValueCount = -1L;
        // Will run over all entities and mark all present elements as assigned.
        stateCarrier.initialize(scoreDirector);
    }

    @Override
    public void beforeListVariableChanged(InnerScoreDirector<Solution_, ?> scoreDirector, Object entity, int fromIndex,
            int toIndex) {
        // No need to do anything.
    }

    @Override
    public void afterListVariableChanged(InnerScoreDirector<Solution_, ?> scoreDirector, Object entity, int fromIndex,
            int toIndex) {
        var assignedElements = sourceVariableDescriptor.getValue(entity);
        var elementCount = assignedElements.size();
        // Include the last element of the previous part of the list, if any, for the next element shadow var.
        // But only if the next element shadow var is externalized; otherwise, there is nothing to update.
        var firstChangeIndex = nextExternalized ? Math.max(0, fromIndex - 1) : fromIndex;
        // Include the first element of the next part of the list, if any, for the previous element shadow var.
        // But only if the previous element shadow var is externalized; otherwise, there is nothing to update.
        var lastChangeIndex = previousExternalized ? Math.min(toIndex + 1, elementCount) : toIndex;
        for (var index = firstChangeIndex; index < elementCount; index++) {
            var checkPrevious = index >= fromIndex && index <= toIndex;
            var checkNext = index >= fromIndex - 1 && index < toIndex;
            // Outside [fromIndex, toIndex), the list kept its order, so only the elements at its two ends got a new neighbour.
            var positionsDiffer = stateCarrier.changeElement(entity, assignedElements, index, checkPrevious, checkNext);
            if (!positionsDiffer && index >= lastChangeIndex) {
                // Position is unchanged and we are past the part of the list that changed.
                // We can terminate the loop prematurely.
                return;
            }
        }
    }

    @Override
    public void afterListElementUnassigned(InnerScoreDirector<Solution_, ?> scoreDirector, Object unassignedElement) {
        stateCarrier.unassignElement(unassignedElement);
    }

    @Override
    public ElementPosition getElementPosition(Object planningValue) {
        return stateCarrier.getElementPosition(planningValue);
    }

    @Override
    public @Nullable Object getInverseSingleton(Object planningValue) {
        return stateCarrier.getInverseSingleton(planningValue);
    }

    @Override
    public boolean isAssigned(Object element) {
        return stateCarrier.isElementAssigned(element);
    }

    @Override
    public boolean isPinned(Object element) {
        if (!sourceVariableDescriptor.supportsPinning()) {
            return false;
        }
        // Deliberately not via getElementPosition(): the pinning test needs only the entity and the index,
        // and building an ElementPosition for them allocates once per candidate value.
        return stateCarrier.isElementPinned(Objects.requireNonNull(workingSolution), element);
    }

    @Override
    public int getUnassignedCount() {
        if (cachedValueCount < 0) {
            cachedValueCount = Objects.requireNonNull(valueRangeManager).countOnSolution(
                    sourceVariableDescriptor.getValueRangeDescriptor(), Objects.requireNonNull(workingSolution));
        }
        var unassignedCount = cachedValueCount - stateCarrier.getAssignedCount();
        if (unassignedCount < 0) {
            throw new IllegalStateException("""
                    The list variable (%s) has more assigned values (%d) than values in its value range (%d).
                    Maybe a value outside of the value range is assigned, or a value is assigned more than once?"""
                    .formatted(sourceVariableDescriptor, stateCarrier.getAssignedCount(), cachedValueCount));
        }
        return (int) unassignedCount;
    }

    @Override
    public @Nullable Object getPreviousElement(Object element) {
        return stateCarrier.getPreviousElement(element);
    }

    @Override
    public @Nullable Object getNextElement(Object element) {
        return stateCarrier.getNextElement(element);
    }

    @Override
    public ListVariableDescriptor<Solution_> getSourceVariableDescriptor() {
        return sourceVariableDescriptor;
    }

    @Override
    public String toString() {
        return "%s(%s)".formatted(getClass().getSimpleName(), sourceVariableDescriptor.getVariableName());
    }

}
