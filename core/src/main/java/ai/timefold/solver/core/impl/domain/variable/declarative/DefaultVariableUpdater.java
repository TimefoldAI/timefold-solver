package ai.timefold.solver.core.impl.domain.variable.declarative;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.BiFunction;

import ai.timefold.solver.core.impl.domain.common.accessor.MemberAccessor;
import ai.timefold.solver.core.preview.api.domain.metamodel.VariableMetaModel;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public record DefaultVariableUpdater<Solution_>(
        VariableMetaModel<Solution_, ?, ?> id,
        int groupId,
        DeclarativeShadowVariableDescriptor<Solution_> variableDescriptor,
        EntityConsistencyState<Solution_, Object> entityConsistencyState,
        MemberAccessor memberAccessor,
        BiFunction<@Nullable Solution_, Object, Object> calculator,
        Object @Nullable [] groupEntities) implements VariableUpdater<Solution_> {

    public DefaultVariableUpdater(VariableMetaModel<Solution_, ?, ?> id,
            int groupId,
            DeclarativeShadowVariableDescriptor<Solution_> variableDescriptor,
            EntityConsistencyState<Solution_, Object> entityConsistencyState,
            MemberAccessor memberAccessor,
            MemberAccessor calculatorAccessor) {
        this(id, groupId, variableDescriptor, entityConsistencyState, memberAccessor,
                calculatorAccessor.getGetterMethodParameterType() != null
                        ? (solution, entity) -> calculatorAccessor.executeGetter(entity, solution)
                        : (_ignore, entity) -> calculatorAccessor.executeGetter(entity),
                null);
    }

    public DefaultVariableUpdater(DeclarativeShadowVariableDescriptor<Solution_> variableDescriptor,
            DefaultShadowVariableSessionFactory.GraphDescriptor<Solution_> graphDescriptor,
            int groupId) {
        this(variableDescriptor.getVariableMetaModel(),
                groupId,
                variableDescriptor,
                graphDescriptor.consistencyTracker().getDeclarativeEntityConsistencyState(
                        variableDescriptor.getEntityDescriptor()),
                variableDescriptor.getMemberAccessor(),
                variableDescriptor.getCalculator());
    }

    public DefaultVariableUpdater<Solution_> withGroupEntities(Object[] groupEntities) {
        return new DefaultVariableUpdater<>(id, groupId, variableDescriptor, entityConsistencyState, memberAccessor,
                calculator, groupEntities);
    }

    @Override
    public boolean isLoopable() {
        return variableDescriptor.isLoopable();
    }

    @Override
    public boolean update(Object entity, boolean isEntityInconsistent,
            ChangedVariableNotifier<Solution_> changedVariableNotifier) {
        if (isEntityInconsistent) {
            return updateIfChanged(entity, null, changedVariableNotifier);
        }
        return updateIfChanged(entity, changedVariableNotifier);
    }

    public boolean updateIfChanged(Object entity, ChangedVariableNotifier<Solution_> changedVariableNotifier) {
        return updateIfChanged(entity, calculator.apply(changedVariableNotifier.getWorkingSolution(), entity),
                changedVariableNotifier);
    }

    public boolean updateIfChanged(Object entity, @Nullable Object newValue,
            ChangedVariableNotifier<Solution_> changedVariableNotifier) {
        var oldValue = variableDescriptor.getValue(entity);
        if (!Objects.equals(oldValue, newValue)) {
            if (groupEntities == null) {
                changedVariableNotifier.beforeVariableChanged().accept(variableDescriptor, entity);
                variableDescriptor.setValue(entity, newValue);
                changedVariableNotifier.afterVariableChanged().accept(variableDescriptor, entity);
            } else {
                for (var groupEntity : groupEntities) {
                    changedVariableNotifier.beforeVariableChanged().accept(variableDescriptor, groupEntity);
                    variableDescriptor.setValue(groupEntity, newValue);
                    changedVariableNotifier.afterVariableChanged().accept(variableDescriptor, groupEntity);
                }
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof DefaultVariableUpdater<?> that))
            return false;
        return groupId == that.groupId && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, groupId);
    }

    @Override
    public String toString() {
        return (groupEntities == null) ? "%s (%d)".formatted(id.name(), groupId)
                : "%s (%d) %s".formatted(id.name(), groupId, Arrays.toString(groupEntities));
    }
}
