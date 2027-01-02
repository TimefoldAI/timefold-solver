package ai.timefold.solver.core.api.domain.solution;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedCollection;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;

/**
 * Specifies that a property (or a field) on a {@link PlanningSolution} class is a {@link Collection} of planning entities.
 * <p>
 * Every element in the planning entity collection must have the {@link PlanningEntity} annotation.
 * Every element in the planning entity collection will be registered with the solver.
 * <p>
 * Every planning entity of the solution, genuine or shadow, assigned or not,
 * must be in a {@link PlanningEntityCollectionProperty} or a {@link PlanningEntityProperty}.
 * The solver does not track an entity outside of them, so it would not update its shadow variables.
 * <p>
 * For solver reproducibility, the collection must have a deterministic, stable iteration order.
 * It must not contain duplicates (as defined by {@link Object#equals(Object)}).
 * It is recommended to use any {@link SequencedCollection}, such as {@link List} or {@link LinkedHashSet}.
 *
 * @see PlanningEntityProperty
 */
@Target({ METHOD, FIELD })
@Retention(RUNTIME)
public @interface PlanningEntityCollectionProperty {

}
