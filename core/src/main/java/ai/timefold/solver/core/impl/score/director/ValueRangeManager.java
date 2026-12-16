package ai.timefold.solver.core.impl.score.director;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.solver.ProblemSizeStatistics;
import ai.timefold.solver.core.api.solver.change.ProblemChange;
import ai.timefold.solver.core.impl.domain.entity.descriptor.EntityDescriptor;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.AbstractValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.valuerange.descriptor.FromEntityPropertyValueRangeDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.GenuineVariableDescriptor;
import ai.timefold.solver.core.impl.domain.variable.descriptor.ListVariableDescriptor;
import ai.timefold.solver.core.impl.heuristic.selector.common.ReachableValues;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionSorter;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Caches value ranges for the current working solution,
 * allowing to quickly access these cached value ranges when needed.
 *
 * <p>
 * Outside a {@link ProblemChange}, value ranges are not allowed to change.
 * Call {@link #reset(Object)} every time the working solution changes through a problem fact,
 * so that all caches can be invalidated.
 *
 * <p>
 * Two score directors can never share the same instance of this class;
 * this class contains state that is specific to a particular instance of a working solution.
 * Even a clone of that same solution must not share the same instance of this class,
 * unless {@link #reset(Object)} is called with the clone;
 * failing to follow this rule will result in score corruptions as the cached value ranges reference
 * objects from the original working solution pre-clone.
 *
 * @see ValueRange
 * @see ValueRangeProvider
 */
@NullMarked
public final class ValueRangeManager<Solution_> {

    private final SolutionDescriptor<Solution_> solutionDescriptor;
    // Single value range descriptor requires no array
    private @Nullable ValueRangeState<Solution_, ?, ?> singleValueRangeState;
    // Using multiple value range descriptors
    private final @Nullable ValueRangeState<Solution_, ?, ?> @Nullable [] multipleValueRangeState;
    private @Nullable Solution_ cachedWorkingSolution = null;
    private @Nullable ValueRangeStatistics<Solution_> statistics;
    private @Nullable Map<EntityDescriptor<Solution_>, List<Object>> movableEntityListMap;

    public static <Solution_> ValueRangeManager<Solution_> of(SolutionDescriptor<Solution_> solutionDescriptor,
            Solution_ solution) {
        var valueRangeManager = new ValueRangeManager<>(solutionDescriptor);
        valueRangeManager.reset(solution);
        return valueRangeManager;
    }

    /**
     * It is not recommended for code other than {@link ScoreDirector} to create instances of this class.
     * See class-level documentation for more details.
     * For safety, prefer using {@link #of(SolutionDescriptor, Object)} to create an instance of this class
     * with a solution already set.
     */
    public ValueRangeManager(SolutionDescriptor<Solution_> solutionDescriptor) {
        this.solutionDescriptor = Objects.requireNonNull(solutionDescriptor);
        var count = solutionDescriptor.getValueRangeDescriptorCount();
        if (count > 1) {
            this.multipleValueRangeState = new ValueRangeState[count];
        } else {
            this.multipleValueRangeState = null;
        }
    }

    /**
     * The statistics belong to the working solution; {@link #reset(Object)} discards them when it changes.
     */
    private ValueRangeStatistics<Solution_> ensureStatisticsInitialized() {
        if (statistics == null) {
            statistics = new ValueRangeStatistics<>(this, solutionDescriptor, Objects.requireNonNull(cachedWorkingSolution));
        }
        return statistics;
    }

    ValueRangeStatistics<Solution_> getStatistics() {
        return ensureStatisticsInitialized();
    }

    public SolutionInitializationStatistics getInitializationStatistics() {
        if (cachedWorkingSolution == null) {
            throw new IllegalStateException(
                    "Impossible state: initialization statistics requested before the working solution is known.");
        }
        return getInitializationStatistics(null);
    }

    public SolutionInitializationStatistics getInitializationStatistics(@Nullable Consumer<Object> finisher) {
        if (cachedWorkingSolution == null) {
            throw new IllegalStateException(
                    "Impossible state: initialization statistics requested before the working solution is known.");
        }
        return ensureStatisticsInitialized().computeInitializationStatistics(finisher);
    }

    public ProblemSizeStatistics getProblemSizeStatistics() {
        return ensureStatisticsInitialized().getProblemSizeStatistics();
    }

    private <Entity_, Value_> ValueRangeState<Solution_, Entity_, Value_>
            fromDescriptor(AbstractValueRangeDescriptor<Solution_> descriptor) {
        if (multipleValueRangeState == null) {
            // Null array means there are only one variable range descriptor
            if (singleValueRangeState == null) {
                singleValueRangeState = new ValueRangeState<>(descriptor, Objects.requireNonNull(cachedWorkingSolution));
            }
            return (ValueRangeState<Solution_, Entity_, Value_>) singleValueRangeState;
        } else {
            var descriptorState = multipleValueRangeState[descriptor.getOrdinal()];
            if (descriptorState == null) {
                descriptorState = new ValueRangeState<>(descriptor, Objects.requireNonNull(cachedWorkingSolution));
                multipleValueRangeState[descriptor.getOrdinal()] = descriptorState;
            }
            return (ValueRangeState<Solution_, Entity_, Value_>) descriptorState;
        }
    }

    /**
     * Unlike {@link #fromDescriptor(AbstractValueRangeDescriptor)}, does not create the state.
     */
    @SuppressWarnings("unchecked")
    private <Entity_, Value_> @Nullable ValueRangeState<Solution_, Entity_, Value_>
            findDescriptorState(AbstractValueRangeDescriptor<Solution_> descriptor) {
        return multipleValueRangeState == null ? (ValueRangeState<Solution_, Entity_, Value_>) singleValueRangeState
                : (ValueRangeState<Solution_, Entity_, Value_>) multipleValueRangeState[descriptor.getOrdinal()];
    }

    /**
     * As defined by {@link #getFromSolution(AbstractValueRangeDescriptor, Object)},
     * but the solution is taken from the cached working solution.
     * This requires {@link #reset(Object)} to be called before the first call to this method,
     * and therefore this method will throw an exception if called before the score director is instantiated.
     *
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public <Value_> ValueRange<Value_> getFromSolution(AbstractValueRangeDescriptor<Solution_> valueRangeDescriptor) {
        if (cachedWorkingSolution == null) {
            throw new IllegalStateException("Impossible state: value range (%s) requested before the working solution is known."
                    .formatted(valueRangeDescriptor));
        }
        return getFromSolution(valueRangeDescriptor, cachedWorkingSolution);
    }

    public <Value_> ValueRange<Value_> getFromSolution(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor,
            @Nullable SelectionSorter<Solution_, Value_> sorter) {
        if (cachedWorkingSolution == null) {
            throw new IllegalStateException("Impossible state: value range (%s) requested before the working solution is known."
                    .formatted(abstractValueRangeDescriptor));
        }
        return getFromSolution(abstractValueRangeDescriptor, cachedWorkingSolution, sorter);
    }

    public <Value_> ValueRange<Value_> getFromSolution(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor,
            Solution_ solution) {
        return getFromSolution(abstractValueRangeDescriptor, solution, null);
    }

    public <Value_> ValueRange<Value_> getFromSolution(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor,
            Solution_ solution, @Nullable SelectionSorter<Solution_, Value_> sorter) {
        ValueRangeState<Solution_, ?, Value_> descriptor = fromDescriptor(abstractValueRangeDescriptor);
        return descriptor.getFromSolution(solution, sorter);
    }

    /**
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public <Entity_, Value_> ValueRange<Value_>
            getFromEntity(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor, Entity_ entity) {
        return getFromEntity(abstractValueRangeDescriptor, entity, null);
    }

    /**
     * A value range from the solution is the same for every entity,
     * so it is the value range of {@link #getFromSolution(AbstractValueRangeDescriptor, Object, SelectionSorter)}.
     *
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public <Entity_, Value_> ValueRange<Value_> getFromEntity(
            AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor, Entity_ entity,
            @Nullable SelectionSorter<Solution_, Value_> sorter) {
        ValueRangeState<Solution_, Entity_, Value_> descriptor = fromDescriptor(abstractValueRangeDescriptor);
        return descriptor.getFromEntity(entity, sorter);
    }

    /**
     * Returns the size of the working solution's value range,
     * built by {@link #getFromSolution(AbstractValueRangeDescriptor)} and cached until {@link #reset(Object)}.
     *
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public long countOnSolution(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor) {
        return getFromSolution(abstractValueRangeDescriptor).getSize();
    }

    /**
     * Returns the size of {@link #getFromEntity(AbstractValueRangeDescriptor, Object)}.
     * If the entity's value range is not cached yet and comes from a single {@link ValueRangeProvider},
     * the size is read from the provider's result directly and nothing is cached,
     * so that counting values does not build and deduplicate value ranges.
     * A value range from the solution is the same for every entity,
     * so it is counted by {@link #countOnSolution(AbstractValueRangeDescriptor)}, which caches it.
     *
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public <Entity_, Value_> long countOnEntity(AbstractValueRangeDescriptor<Solution_> abstractValueRangeDescriptor,
            Entity_ entity) {
        if (abstractValueRangeDescriptor.canExtractValueRangeFromSolution()) {
            return countOnSolution(abstractValueRangeDescriptor);
        }
        var state = this.<Entity_, Value_> findDescriptorState(abstractValueRangeDescriptor);
        if (state != null) {
            var cachedSize = state.getCachedEntityValueRangeSize(entity);
            if (cachedSize >= 0) {
                return cachedSize;
            }
        }
        if (abstractValueRangeDescriptor instanceof FromEntityPropertyValueRangeDescriptor<Solution_> propertyDescriptor) {
            var solution = requireWorkingSolution("value range size", abstractValueRangeDescriptor);
            return addNullValue(abstractValueRangeDescriptor, propertyDescriptor.getValueRangeSize(solution, entity));
        }
        return getFromEntity(abstractValueRangeDescriptor, entity).getSize();
    }

    public <Entity_, Value_> ReachableValues<Entity_, Value_>
            getReachableValues(GenuineVariableDescriptor<Solution_> variableDescriptor) {
        return getReachableValues(variableDescriptor, null);
    }

    public <Entity_, Value_> ReachableValues<Entity_, Value_> getReachableValues(
            GenuineVariableDescriptor<Solution_> variableDescriptor, @Nullable SelectionSorter<Solution_, Value_> sorter) {
        ValueRangeState<Solution_, Entity_, Value_> descriptor = fromDescriptor(variableDescriptor.getValueRangeDescriptor());
        return descriptor.getReachableValues(variableDescriptor, sorter);
    }

    /**
     * Movability only changes with a problem change, which calls {@link #reset(Object)}.
     *
     * @return unmodifiable, random access; the movable entities of the given descriptor in the working solution
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    @SuppressWarnings("unchecked")
    public <Entity_> List<Entity_> getMovableEntityList(EntityDescriptor<Solution_> entityDescriptor) {
        if (movableEntityListMap == null) {
            movableEntityListMap = new IdentityHashMap<>();
        }
        var solution = requireWorkingSolution("movable entities", entityDescriptor);
        return (List<Entity_>) movableEntityListMap.computeIfAbsent(entityDescriptor, descriptor -> {
            var movableFilter = descriptor.createMovableEntityFilter(solution);
            var entities = descriptor.extractEntities(solution).stream();
            return (movableFilter == null ? entities : entities.filter(movableFilter)).toList();
        });
    }

    private Solution_ requireWorkingSolution(String what, Object requestedFor) {
        if (cachedWorkingSolution == null) {
            throw new IllegalStateException("Impossible state: %s (%s) requested before the working solution is known."
                    .formatted(what, requestedFor));
        }
        return cachedWorkingSolution;
    }

    /**
     * @return unmodifiable, random access; the values of the given list variable's solution value range,
     *         without null and without pinned values
     * @throws IllegalStateException if called before {@link #reset(Object)} is called
     */
    public <Value_> List<Value_> getMovableValueList(ListVariableDescriptor<Solution_> variableDescriptor) {
        requireWorkingSolution("movable values", variableDescriptor);
        return this.<Object, Value_> fromDescriptor(variableDescriptor.getValueRangeDescriptor())
                .getMovableValueList(variableDescriptor);
    }

    public void reset(@Nullable Solution_ workingSolution) {
        singleValueRangeState = null;
        movableEntityListMap = null;
        if (multipleValueRangeState != null) {
            Arrays.fill(multipleValueRangeState, null);
        }
        // The statistics are computed from the value ranges and the entities, so they are stale too.
        statistics = null;
        // We only update the cached solution if it is not null; null means to only reset the maps and the statistics.
        if (workingSolution != null) {
            cachedWorkingSolution = workingSolution;
        }
    }

    /**
     * @return the size plus the null value if the value range accepts it
     * @throws IllegalArgumentException if that does not fit in a long, as building the value range does
     */
    private static long addNullValue(AbstractValueRangeDescriptor<?> valueRangeDescriptor, long size) {
        if (!valueRangeDescriptor.acceptsNullInValueRange()) {
            return size;
        }
        // Same behavior as NullAllowingValueRange
        if (size == Long.MAX_VALUE) {
            throw new IllegalArgumentException("""
                    The value range (%s) has a size (%d) that does not fit in a long after null is added.
                    Maybe use a narrower range."""
                    .formatted(valueRangeDescriptor, size));
        }
        return size + 1;
    }

}
