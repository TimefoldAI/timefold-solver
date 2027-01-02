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
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.solver.change.ProblemChange;

/**
 * Specifies that a property (or a field) on a {@link PlanningSolution} class is a {@link Collection} of problem facts.
 * A problem fact must not change during solving (except through a {@link ProblemChange} event).
 * <p>
 * The constraints in a {@link ConstraintProvider} rely on problem facts for {@link ConstraintFactory#forEach(Class)}.
 * <p>
 * The collection must not hold {@link PlanningEntity planning entities}, genuine or shadow,
 * not even when its declared element type allows them; the solver fails fast if it does.
 * Planning entities belong in a {@link PlanningEntityCollectionProperty} or a {@link PlanningEntityProperty},
 * and they are automatically available as facts for {@link ConstraintFactory#forEach(Class)}.
 * <p>
 * For solver reproducibility, the collection must have a deterministic, stable iteration order.
 * It must not contain duplicates (as defined by {@link Object#equals(Object)}).
 * It is recommended to use any {@link SequencedCollection}, such as {@link List} or {@link LinkedHashSet}.
 * 
 * @see ProblemFactProperty
 */
@Target({ METHOD, FIELD })
@Retention(RUNTIME)
public @interface ProblemFactCollectionProperty {

}
