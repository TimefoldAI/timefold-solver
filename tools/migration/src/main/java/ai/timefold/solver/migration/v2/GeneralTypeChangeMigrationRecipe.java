package ai.timefold.solver.migration.v2;

import java.util.List;

import ai.timefold.solver.migration.AbstractRecipe;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.ChangeType;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

public class GeneralTypeChangeMigrationRecipe extends AbstractRecipe {

    private static final String VALUE_RANGE_PACKAGE = "ai.timefold.solver.core.impl.domain.valuerange.";
    private static final String COMPOSITE_COUNTABLE_VALUE_RANGE =
            VALUE_RANGE_PACKAGE + "buildin.composite.CompositeCountableValueRange";
    private static final String COMPOSITE_VALUE_RANGE = VALUE_RANGE_PACKAGE + "CompositeValueRange";
    private static final String LIST_VALUE_RANGE = VALUE_RANGE_PACKAGE + "ListValueRange";

    @Override
    public String getDisplayName() {
        return "Migrate legacy code to the new class structure";
    }

    @Override
    public String getDescription() {
        return "Migrate all legacy classes to the new class structure.";
    }

    @Override
    public List<Recipe> getRecipeList() {
        return List.of(
                // Planning Id
                new ChangeType("ai.timefold.solver.core.api.domain.lookup.PlanningId",
                        "ai.timefold.solver.core.api.domain.common.PlanningId", true),
                // Score API
                new ChangeType("ai.timefold.solver.core.api.score.director.ScoreDirector",
                        "ai.timefold.solver.core.impl.score.director.ScoreDirector", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.simple.SimpleScore",
                        "ai.timefold.solver.core.api.score.SimpleScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.simplelong.SimpleLongScore",
                        "ai.timefold.solver.core.api.score.SimpleScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.simplebigdecimal.SimpleBigDecimalScore",
                        "ai.timefold.solver.core.api.score.SimpleBigDecimalScore", true),

                new ChangeType("ai.timefold.solver.core.api.score.buildin.hardsoft.HardSoftScore",
                        "ai.timefold.solver.core.api.score.HardSoftScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.hardsoftlong.HardSoftLongScore",
                        "ai.timefold.solver.core.api.score.HardSoftScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.hardsoftbigdecimal.HardSoftBigDecimalScore",
                        "ai.timefold.solver.core.api.score.HardSoftBigDecimalScore", true),

                new ChangeType("ai.timefold.solver.core.api.score.buildin.hardmediumsoft.HardMediumSoftScore",
                        "ai.timefold.solver.core.api.score.HardMediumSoftScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.hardmediumsoftlong.HardMediumSoftLongScore",
                        "ai.timefold.solver.core.api.score.HardMediumSoftScore", true),
                new ChangeType(
                        "ai.timefold.solver.core.api.score.buildin.hardmediumsoftbigdecimal.HardMediumSoftBigDecimalScore",
                        "ai.timefold.solver.core.api.score.HardMediumSoftBigDecimalScore", true),

                new ChangeType("ai.timefold.solver.core.api.score.buildin.bendable.BendableScore",
                        "ai.timefold.solver.core.api.score.BendableScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.bendablelong.BendableLongScore",
                        "ai.timefold.solver.core.api.score.BendableScore", true),
                new ChangeType("ai.timefold.solver.core.api.score.buildin.bendablebigdecimal.BendableBigDecimalScore",
                        "ai.timefold.solver.core.api.score.BendableBigDecimalScore", true),
                // ConstraintRef
                new ChangeType("ai.timefold.solver.core.api.score.constraint.ConstraintRef",
                        "ai.timefold.solver.core.api.score.stream.ConstraintRef", true),
                // Problem fact
                new ChangeType("ai.timefold.solver.core.api.solver.ProblemFactChange",
                        "ai.timefold.solver.core.api.solver.change.ProblemChange", true),
                // Value Range
                new ChangeType("ai.timefold.solver.core.api.domain.valuerange.CountableValueRange",
                        "ai.timefold.solver.core.api.domain.valuerange.ValueRange", true),
                // Must come before the composite type changes.
                new CompositeConstructorToComposeRecipe(),
                new ChangeType(COMPOSITE_COUNTABLE_VALUE_RANGE, LIST_VALUE_RANGE, true),
                new ChangeType(COMPOSITE_VALUE_RANGE, LIST_VALUE_RANGE, true),
                new ChangeType(
                        "ai.timefold.solver.core.impl.domain.valuerange.buildin.composite.NullAllowingCountableValueRange",
                        "ai.timefold.solver.core.impl.domain.valuerange.NullAllowingValueRange", true));
    }

    /**
     * Replaces {@code new CompositeCountableValueRange<>(childValueRangeList)}
     * and {@code new CompositeValueRange<>(childValueRangeList)}
     * with {@code ListValueRange.compose(childValueRangeList)},
     * and their constructor references with {@code ListValueRange::compose}.
     * A type change alone would make a range whose values are the child ranges.
     */
    static final class CompositeConstructorToComposeRecipe extends Recipe {

        private static final MethodMatcher COMPOSITE_COUNTABLE_CONSTRUCTOR_MATCHER =
                new MethodMatcher(COMPOSITE_COUNTABLE_VALUE_RANGE + " <constructor>(java.util.List)");
        private static final MethodMatcher COMPOSITE_CONSTRUCTOR_MATCHER =
                new MethodMatcher(COMPOSITE_VALUE_RANGE + " <constructor>(java.util.List)");

        @Override
        public String getDisplayName() {
            return "Replace the composite value range constructor with `ListValueRange.compose(...)`";
        }

        @Override
        public String getDescription() {
            return "The composite value range was replaced by `ListValueRange.compose(...)`.";
        }

        @Override
        public TreeVisitor<?, ExecutionContext> getVisitor() {
            return Preconditions.check(
                    Preconditions.or(new UsesMethod<>(COMPOSITE_COUNTABLE_CONSTRUCTOR_MATCHER),
                            new UsesMethod<>(COMPOSITE_CONSTRUCTOR_MATCHER)),
                    new JavaVisitor<>() {

                        @Override
                        public J visitMemberReference(J.MemberReference memberReference, ExecutionContext ctx) {
                            J visited = super.visitMemberReference(memberReference, ctx);
                            if (!(visited instanceof J.MemberReference reference) || !isCompositeConstructor(reference)) {
                                return visited;
                            }
                            // The type changes that follow rename the containing type.
                            var compose = reference.withReference(reference.getReference().withSimpleName("compose"));
                            // A static method reference cannot go through a parameterized type; type arguments go to the method.
                            if (compose.getContaining() instanceof J.ParameterizedType type && type.getTypeParameters() != null
                                    && type.getClazz() instanceof Expression clazz) {
                                return compose.withContaining(clazz)
                                        .getPadding().withTypeParameters(type.getPadding().getTypeParameters());
                            }
                            return compose;
                        }

                        @Override
                        public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                            J visited = super.visitNewClass(newClass, ctx);
                            if (!(visited instanceof J.NewClass nc) || nc.getBody() != null || !isCompositeConstructor(nc)) {
                                return visited;
                            }
                            maybeAddImport(LIST_VALUE_RANGE);
                            J.MethodInvocation compose = JavaTemplate.builder("ListValueRange.compose(#{any(java.util.List)})")
                                    .imports(LIST_VALUE_RANGE)
                                    .javaParser(JavaParser.fromJavaVersion()
                                            .dependsOn(
                                                    """
                                                            package ai.timefold.solver.core.impl.domain.valuerange;
                                                            public class ListValueRange<T> {
                                                                public static <T> ListValueRange<T> compose(java.util.List<?> childValueRangeList) {
                                                                    return null;
                                                                }
                                                            }
                                                            """))
                                    .build()
                                    .apply(getCursor(), nc.getCoordinates().replace(), nc.getArguments().get(0));
                            // Keep explicit type arguments, which the diamond would infer; the diamond holds one J.Empty.
                            if (nc.getClazz() instanceof J.ParameterizedType type && type.getTypeParameters() != null
                                    && !(type.getTypeParameters().size() == 1
                                            && type.getTypeParameters().getFirst() instanceof J.Empty)) {
                                return compose.getPadding().withTypeParameters(type.getPadding().getTypeParameters());
                            }
                            return compose;
                        }
                    });
        }

        private static boolean isCompositeConstructor(Expression expression) {
            return COMPOSITE_COUNTABLE_CONSTRUCTOR_MATCHER.matches(expression)
                    || COMPOSITE_CONSTRUCTOR_MATCHER.matches(expression);
        }
    }
}
