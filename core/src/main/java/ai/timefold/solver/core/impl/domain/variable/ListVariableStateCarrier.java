package ai.timefold.solver.core.impl.domain.variable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.inverserelation.InverseRelationShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.NextElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.nextprev.PreviousElementShadowVariableDescriptor;
import ai.timefold.solver.core.impl.score.director.InnerScoreDirector;
import ai.timefold.solver.core.preview.api.domain.metamodel.ElementPosition;
import ai.timefold.solver.core.preview.api.domain.metamodel.PositionInList;

final class ListVariableStateCarrier<Solution_> {

    private final ListVariableDescriptor<Solution_> sourceVariableDescriptor;
    private final Consumer<Object> notifier;

    private ExternalizedIndexVariableProcessor<Solution_> externalizedIndexProcessor = null;
    private ExternalizedListInverseVariableProcessor<Solution_> externalizedInverseProcessor = null;
    private ExternalizedNextPrevElementVariableProcessor<Solution_> externalizedPreviousElementProcessor = null;
    private ExternalizedNextPrevElementVariableProcessor<Solution_> externalizedNextElementProcessor = null;

    private boolean requiresPositionMap = true;
    private InnerScoreDirector<Solution_, ?> scoreDirector;
    private int assignedCount = 0;
    private Map<Object, MutablePosition> elementPositionMap;
    /**
     * Whether {@link #initialize(InnerScoreDirector)} has run at least once.
     * Distinguishes a fresh director setup from a reset (e.g. problem change) that must clear unassigned shadows.
     */
    private boolean initialized = false;

    public ListVariableStateCarrier(ListVariableDescriptor<Solution_> sourceVariableDescriptor,
            Consumer<Object> notifier) {
        this.sourceVariableDescriptor = sourceVariableDescriptor;
        this.notifier = notifier;
    }

    public void linkShadowVariable(IndexShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        this.externalizedIndexProcessor = new ExternalizedIndexVariableProcessor<>(shadowVariableDescriptor);
    }

    public void linkShadowVariable(InverseRelationShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        this.externalizedInverseProcessor =
                new ExternalizedListInverseVariableProcessor<>(shadowVariableDescriptor, sourceVariableDescriptor);
    }

    public void linkShadowVariable(PreviousElementShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        this.externalizedPreviousElementProcessor =
                ExternalizedNextPrevElementVariableProcessor.ofPrevious(shadowVariableDescriptor);
    }

    public void linkShadowVariable(NextElementShadowVariableDescriptor<Solution_> shadowVariableDescriptor) {
        this.externalizedNextElementProcessor = ExternalizedNextPrevElementVariableProcessor.ofNext(shadowVariableDescriptor);
    }

    public void initialize(InnerScoreDirector<Solution_, ?> scoreDirector) {
        var isFirstInitialization = !initialized;
        initialized = true;
        this.scoreDirector = scoreDirector;
        this.assignedCount = 0;

        this.requiresPositionMap = externalizedIndexProcessor == null || externalizedInverseProcessor == null
                || externalizedPreviousElementProcessor == null || externalizedNextElementProcessor == null;
        if (requiresPositionMap) {
            if (elementPositionMap == null) {
                // The map holds the assigned elements only; the statistics pass of setWorkingSolution(),
                // which always runs just before the first initialization, already counted them.
                var assignedValueCount =
                        scoreDirector.getValueRangeManager().getInitializationStatistics().assignedListValueCount();
                elementPositionMap = new IdentityHashMap<>(assignedValueCount);
            } else {
                elementPositionMap.clear();
            }
        } else {
            elementPositionMap = null;
        }

        // We need to update stale shadow variables after a problem change,
        // where expectShadowVariablesInCorrectState is already true.
        var isAnythingExternalized = externalizedIndexProcessor != null || externalizedInverseProcessor != null ||
                externalizedPreviousElementProcessor != null || externalizedNextElementProcessor != null;
        var shouldUnassignElements = isAnythingExternalized &&
                !(scoreDirector.expectShadowVariablesInCorrectState() && isFirstInitialization);
        // Without the position map, all shadows are externalized and possibly stale,
        // so the assigned elements are tracked separately to find the unassigned ones.
        var assignedElementSet = shouldUnassignElements && !requiresPositionMap
                ? Collections.newSetFromMap(new IdentityHashMap<>())
                : null;

        var workingSolution = scoreDirector.getWorkingSolution();
        // elements must be added even if we are not updating shadows
        sourceVariableDescriptor.getEntityDescriptor().visitAllEntities(workingSolution, entity -> {
            var index = 0;
            var assignedElements = sourceVariableDescriptor.getValue(entity);
            for (var element : assignedElements) {
                addElement(entity, assignedElements, element, index);
                if (assignedElementSet != null) {
                    assignedElementSet.add(element);
                }
                index++;
            }
        });

        if (shouldUnassignElements) {
            // Unassigned elements can be reachable through the value range only (if no entity collection holds them),
            // or through the entity collections only (if no value range includes them); both are visited.
            // Unassigning an element twice is harmless: the processors only act on a change.
            Predicate<Object> isAssigned = assignedElementSet == null ? elementPositionMap::containsKey
                    : assignedElementSet::contains;
            var iterator = scoreDirector.getValueRangeManager()
                    .getFromSolution(sourceVariableDescriptor.getValueRangeDescriptor(), workingSolution)
                    .createOriginalIterator();
            while (iterator.hasNext()) {
                var element = iterator.next();
                if (!isAssigned.test(element)) {
                    unassignShadowVariables(element);
                }
            }
            sourceVariableDescriptor.getEntityDescriptor().getSolutionDescriptor().visitEntitiesByEntityClass(
                    workingSolution, sourceVariableDescriptor.getElementType(), element -> {
                        if (!isAssigned.test(element)) {
                            unassignShadowVariables(element);
                        }
                        return false; // Visit all of them.
                    });
        }
    }

    private void unassignShadowVariables(Object element) {
        if (externalizedIndexProcessor != null) {
            externalizedIndexProcessor.unassignElement(scoreDirector, element);
        }
        if (externalizedInverseProcessor != null) {
            externalizedInverseProcessor.unassignElement(scoreDirector, element);
        }
        if (externalizedNextElementProcessor != null) {
            externalizedNextElementProcessor.unsetElement(scoreDirector, element);
        }
        if (externalizedPreviousElementProcessor != null) {
            externalizedPreviousElementProcessor.unsetElement(scoreDirector, element);
        }
    }

    private void addElement(Object entity, List<Object> elements, Object element, int index) {
        if (requiresPositionMap) {
            var oldPosition = elementPositionMap.put(element, new MutablePosition(entity, index));
            if (oldPosition != null) {
                throw new IllegalStateException(
                        "The supply for list variable (%s) is corrupted, because the element (%s) at index (%d) already exists (%s)."
                                .formatted(sourceVariableDescriptor, element, index, oldPosition));
            }
        }
        var elementUpdateSent = false;
        if (externalizedIndexProcessor != null) {
            elementUpdateSent = externalizedIndexProcessor.addElement(scoreDirector, element, index);
        }
        if (externalizedInverseProcessor != null) {
            elementUpdateSent = externalizedInverseProcessor.addElement(scoreDirector, entity, element) || elementUpdateSent;
        }
        if (externalizedPreviousElementProcessor != null) {
            elementUpdateSent = externalizedPreviousElementProcessor.setElement(scoreDirector, elements, element, index)
                    || elementUpdateSent;
        }
        if (externalizedNextElementProcessor != null) {
            elementUpdateSent =
                    externalizedNextElementProcessor.setElement(scoreDirector, elements, element, index) || elementUpdateSent;
        }
        assignedCount++;
        // Trigger the notifier only if some piece of state is not externalized
        // and could therefore have changed without any shadow variable update event to report it.
        // If every piece of state is externalized (!requiresPositionMap)
        // and none of it fired an event,
        // nothing actually changed.
        if (!elementUpdateSent && requiresPositionMap) {
            notifier.accept(element);
        }
    }

    public void unassignElement(Object element) {
        if (requiresPositionMap) {
            var oldPosition = elementPositionMap.remove(element);
            if (oldPosition == null) {
                throw new IllegalStateException(
                        "The supply for list variable (%s) is corrupted, because the element (%s) did not exist before unassigning."
                                .formatted(sourceVariableDescriptor, element));
            }
        }
        var elementUpdateSent = false;
        if (externalizedIndexProcessor != null) {
            elementUpdateSent = externalizedIndexProcessor.unassignElement(scoreDirector, element);
        }
        if (externalizedInverseProcessor != null) {
            elementUpdateSent = externalizedInverseProcessor.unassignElement(scoreDirector, element) || elementUpdateSent;
        }
        if (externalizedPreviousElementProcessor != null) {
            elementUpdateSent = externalizedPreviousElementProcessor.unsetElement(scoreDirector, element) || elementUpdateSent;
        }
        if (externalizedNextElementProcessor != null) {
            elementUpdateSent = externalizedNextElementProcessor.unsetElement(scoreDirector, element) || elementUpdateSent;
        }
        assignedCount--;
        // Unlike addElement()/changeElement(), this does not also guard on requiresPositionMap:
        // externalizedIndexProcessor is non-null whenever requiresPositionMap is false,
        // and it always fires on this index-to-null transition, so elementUpdateSent is already true
        // and the notifier is never spuriously triggered here.
        if (!elementUpdateSent) {
            notifier.accept(element);
        }
    }

    /**
     * @param checkPrevious false if the previous element cannot have changed
     * @param checkNext false if the next element cannot have changed
     * @return true if the position of the element changed
     */
    public boolean changeElement(Object entity, List<Object> elements, int index, boolean checkPrevious,
            boolean checkNext) {
        var element = elements.get(index);
        var difference = processElementPosition(entity, element, index);
        var elementUpdateSent = false;
        if (difference.indexChanged && externalizedIndexProcessor != null) {
            // On the same entity, the stored index is the shadow value, so it is set without reading it again.
            // A new entity may keep its index, so that case still compares.
            elementUpdateSent =
                    difference.entityChanged ? externalizedIndexProcessor.changeElement(scoreDirector, element, index)
                            : externalizedIndexProcessor.setIndex(scoreDirector, element, index);
        }
        if (difference.entityChanged && externalizedInverseProcessor != null) {
            elementUpdateSent = externalizedInverseProcessor.setInverse(scoreDirector, entity, element) || elementUpdateSent;
        }
        // Next and previous still might have changed,
        // even if the index and entity did not.
        // Those are based on what happened elsewhere in the list.
        if (checkPrevious && externalizedPreviousElementProcessor != null) {
            elementUpdateSent = externalizedPreviousElementProcessor.setElement(scoreDirector, elements, element, index)
                    || elementUpdateSent;
        }
        if (checkNext && externalizedNextElementProcessor != null) {
            elementUpdateSent =
                    externalizedNextElementProcessor.setElement(scoreDirector, elements, element, index) || elementUpdateSent;
        }
        // Trigger the notifier only if some piece of state is not externalized
        // and could therefore have changed without any shadow variable update event to report it.
        // If every piece of state is externalized (!requiresPositionMap)
        // and none of it fired an event,
        // nothing actually changed.
        if (!elementUpdateSent && requiresPositionMap) {
            notifier.accept(element);
        }
        return difference.anythingChanged;
    }

    private ChangeType processElementPosition(Object entity, Object element, int index) {
        if (requiresPositionMap) { // Update the position and figure out if it is different from previous.
            var oldPosition = elementPositionMap.get(element);
            if (oldPosition == null) {
                elementPositionMap.put(element, new MutablePosition(entity, index));
                assignedCount++;
                return ChangeType.BOTH;
            }
            var changeType = comparePositions(entity, oldPosition.getEntity(), index, oldPosition.getIndex());
            if (changeType.anythingChanged) { // Replace the map value in-place, to avoid a put() on the hot path.
                if (changeType.entityChanged) {
                    oldPosition.setEntity(entity);
                }
                if (changeType.indexChanged) {
                    oldPosition.setIndex(index);
                }
            }
            return changeType;
        } else { // Read the position and figure out if it is different from previous.
            var oldEntity = getInverseSingleton(element);
            if (oldEntity == null) {
                assignedCount++;
                return ChangeType.BOTH;
            }
            var oldIndex = getIndex(element);
            if (oldIndex < 0) { // Technically impossible, but we handle it anyway.
                return ChangeType.BOTH;
            }
            return comparePositions(entity, oldEntity, index, oldIndex);
        }
    }

    private static ChangeType comparePositions(Object entity, Object otherEntity, int index, int otherIndex) {
        if (entity != otherEntity) {
            return ChangeType.BOTH; // Entity changed, so index changed too.
        } else if (index != otherIndex) {
            return ChangeType.INDEX;
        } else {
            return ChangeType.NEITHER;
        }
    }

    public boolean isElementAssigned(Object planningValue) {
        if (requiresPositionMap) {
            return elementPositionMap.containsKey(planningValue);
        } else { // At this point, all shadows are externalized.
            return externalizedInverseProcessor.getInverseSingleton(planningValue) != null;
        }
    }

    public ElementPosition getElementPosition(Object planningValue) {
        if (requiresPositionMap) {
            var mutablePosition = elementPositionMap.get(planningValue);
            if (mutablePosition == null) {
                return ElementPosition.unassigned();
            }
            return mutablePosition.getPosition();
        } else { // At this point, all shadows are externalized.
            var inverse = externalizedInverseProcessor.getInverseSingleton(planningValue);
            if (inverse == null) {
                return ElementPosition.unassigned();
            }
            return ElementPosition.of(inverse, externalizedIndexProcessor.getIndex(planningValue));
        }
    }

    /**
     * Answers the same question as
     * {@code getElementPosition(planningValue) instanceof PositionInList p && descriptor.isElementPinned(solution,
     * p.entity(), p.index())},
     * without building the {@link ElementPosition}.
     * The pinning test only needs the entity and the index,
     * and this class already holds both,
     * so materializing a position for it allocates once per call on a path walked per candidate value.
     *
     * @param workingSolution the solution the pinning question is asked about
     * @param planningValue the element to test
     * @return false if the element is unassigned, as an unassigned element is never pinned
     */
    public boolean isElementPinned(Solution_ workingSolution, Object planningValue) {
        if (requiresPositionMap) {
            var mutablePosition = elementPositionMap.get(planningValue);
            if (mutablePosition == null) { // Unassigned.
                return false;
            }
            return sourceVariableDescriptor.isElementPinned(workingSolution, mutablePosition.getEntity(),
                    mutablePosition.getIndex());
        } else { // At this point, all shadows are externalized.
            var inverse = externalizedInverseProcessor.getInverseSingleton(planningValue);
            if (inverse == null) { // Unassigned.
                return false;
            }
            return sourceVariableDescriptor.isElementPinned(workingSolution, inverse,
                    externalizedIndexProcessor.getIndex(planningValue));
        }
    }

    public int getIndex(Object planningValue) {
        if (externalizedIndexProcessor == null) {
            var position = elementPositionMap.get(planningValue);
            if (position == null) {
                return -1;
            }
            return position.getIndex();
        }
        var indexOrNull = externalizedIndexProcessor.getIndex(planningValue);
        return indexOrNull == null ? -1 : indexOrNull;
    }

    public Object getInverseSingleton(Object planningValue) {
        if (externalizedInverseProcessor == null) {
            var position = elementPositionMap.get(planningValue);
            if (position == null) {
                return null;
            }
            return position.getEntity();
        }
        return externalizedInverseProcessor.getInverseSingleton(planningValue);
    }

    public Object getPreviousElement(Object element) {
        if (externalizedPreviousElementProcessor == null) {
            var mutablePosition = elementPositionMap.get(element);
            if (mutablePosition == null) {
                return null;
            }
            var index = mutablePosition.getIndex();
            if (index == 0) {
                return null;
            }
            return sourceVariableDescriptor.getValue(mutablePosition.getEntity())
                    .get(index - 1);
        }
        return externalizedPreviousElementProcessor.getElement(element);
    }

    public Object getNextElement(Object element) {
        if (externalizedNextElementProcessor == null) {
            var mutablePosition = elementPositionMap.get(element);
            if (mutablePosition == null) {
                return null;
            }
            var list = sourceVariableDescriptor.getValue(mutablePosition.getEntity());
            var index = mutablePosition.getIndex();
            if (index == list.size() - 1) {
                return null;
            }
            return list.get(index + 1);
        }
        return externalizedNextElementProcessor.getElement(element);
    }

    /**
     * @return how many elements are in the list variable, the sum of the sizes of all lists
     */
    public int getAssignedCount() {
        return assignedCount;
    }

    private enum ChangeType {

        BOTH(true, true),
        INDEX(false, true),
        NEITHER(false, false);

        final boolean anythingChanged;
        final boolean entityChanged;
        final boolean indexChanged;

        ChangeType(boolean entityChanged, boolean indexChanged) {
            this.anythingChanged = entityChanged || indexChanged;
            this.entityChanged = entityChanged;
            this.indexChanged = indexChanged;
        }

    }

    /**
     * This class is used to avoid creating a new {@link PositionInList} object every time we need to return a position.
     * The actual value is held in a map and can be updated without doing a put() operation,
     * which is more efficient.
     * The {@link PositionInList} object is only created when it is actually requested,
     * and stored until the next time the mutable state is updated and therefore the cache invalidated.
     */
    private static final class MutablePosition {

        private Object entity;
        private int index;
        private PositionInList position;

        public MutablePosition(Object entity, int index) {
            this.entity = entity;
            this.index = index;
        }

        public Object getEntity() {
            return entity;
        }

        public void setEntity(Object entity) {
            this.entity = entity;
            this.position = null;
        }

        public int getIndex() {
            return index;
        }

        public void setIndex(int index) {
            this.index = index;
            this.position = null;
        }

        public PositionInList getPosition() {
            if (position == null) {
                position = ElementPosition.of(entity, index);
            }
            return position;
        }

        @Override
        public String toString() { // Mimics PositionInList's toString().
            return entity + "[" + index + "]";
        }

    }

}
