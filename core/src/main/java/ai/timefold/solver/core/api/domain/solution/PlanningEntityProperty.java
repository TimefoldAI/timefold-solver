package ai.timefold.solver.core.api.domain.solution;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;

/**
 * Specifies that a property (or a field) on a {@link PlanningSolution} class is a planning entity.
 * <p>
 * The planning entity must have the {@link PlanningEntity} annotation.
 * The planning entity will be registered with the solver.
 * <p>
 * Every planning entity of the solution, genuine or shadow, assigned or not,
 * must be in a {@link PlanningEntityCollectionProperty} or a {@link PlanningEntityProperty}.
 * The solver does not track an entity outside of them, so it would not update its shadow variables.
 */
@Target({ METHOD, FIELD })
@Retention(RUNTIME)
public @interface PlanningEntityProperty {

}
