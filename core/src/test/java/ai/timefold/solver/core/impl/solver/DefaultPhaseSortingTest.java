package ai.timefold.solver.core.impl.solver;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import ai.timefold.solver.core.api.score.calculator.EasyScoreCalculator;
import ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig;
import ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import ai.timefold.solver.core.testdomain.list.sort.comparator.ListOneValuePerEntityEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableEntity;
import ai.timefold.solver.core.testdomain.list.sort.comparator.TestdataListSortableSolution;
import ai.timefold.solver.core.testdomain.list.sort.factory.ListOneValuePerEntityFactoryEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.list.sort.factory.TestdataListFactorySortableEntity;
import ai.timefold.solver.core.testdomain.list.sort.factory.TestdataListFactorySortableSolution;
import ai.timefold.solver.core.testdomain.sort.comparator.OneValuePerEntityComparatorEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.sort.comparator.TestdataComparatorSortableEntity;
import ai.timefold.solver.core.testdomain.sort.comparator.TestdataComparatorSortableSolution;
import ai.timefold.solver.core.testdomain.sort.factory.OneValuePerEntityFactoryEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.sort.factory.TestdataFactorySortableEntity;
import ai.timefold.solver.core.testdomain.sort.factory.TestdataFactorySortableSolution;
import ai.timefold.solver.core.testutil.PlannerTestUtils;

import org.junit.jupiter.api.Test;

/**
 * Without configured phases, the construction heuristic must sort as an explicit {@code <constructionHeuristic/>} does,
 * for both comparatorClass and comparatorFactoryClass.
 */
class DefaultPhaseSortingTest {

    @Test
    void basicVariableComparatorClass() {
        assertSameAsExplicitPhase(TestdataComparatorSortableSolution.class, TestdataComparatorSortableEntity.class,
                OneValuePerEntityComparatorEasyScoreCalculator.class, "0hard/-3soft",
                () -> TestdataComparatorSortableSolution.generateSolution(3, 3, false),
                solution -> solution.getEntityList().stream()
                        .map(entity -> entity.getCode() + "=" + entity.getValue().getCode())
                        .toList());
    }

    @Test
    void basicVariableComparatorFactoryClass() {
        assertSameAsExplicitPhase(TestdataFactorySortableSolution.class, TestdataFactorySortableEntity.class,
                OneValuePerEntityFactoryEasyScoreCalculator.class, "0hard/-3soft",
                () -> TestdataFactorySortableSolution.generateSolution(3, 3, false),
                solution -> solution.getEntityList().stream()
                        .map(entity -> entity.getCode() + "=" + entity.getValue().getCode())
                        .toList());
    }

    @Test
    void listVariableComparatorClass() {
        assertSameAsExplicitPhase(TestdataListSortableSolution.class, TestdataListSortableEntity.class,
                ListOneValuePerEntityEasyScoreCalculator.class, "-3hard/-30soft",
                () -> TestdataListSortableSolution.generateSolution(3, 3, true),
                solution -> solution.getEntityList().stream()
                        .map(entity -> entity.getCode() + "=" + entity.getValueList())
                        .toList());
    }

    @Test
    void listVariableComparatorFactoryClass() {
        assertSameAsExplicitPhase(TestdataListFactorySortableSolution.class, TestdataListFactorySortableEntity.class,
                ListOneValuePerEntityFactoryEasyScoreCalculator.class, "-3hard/-30soft",
                () -> TestdataListFactorySortableSolution.generateSolution(3, 3, true),
                solution -> solution.getEntityList().stream()
                        .map(entity -> entity.getCode() + "=" + entity.getValueList())
                        .toList());
    }

    /**
     * The input order differs from the sorted order, so only a sorted construction heuristic gives the explicit phase's result.
     * The best score limit is the optimum, so the local search does not change the construction heuristic's result.
     */
    @SuppressWarnings({ "rawtypes" })
    private static <Solution_> void assertSameAsExplicitPhase(Class<Solution_> solutionClass, Class<?> entityClass,
            Class<? extends EasyScoreCalculator> scoreCalculatorClass, String optimalScore,
            Supplier<Solution_> problemSupplier, Function<Solution_, List<String>> assignment) {
        Supplier<SolverConfig> solverConfigSupplier = () -> new SolverConfig()
                .withSolutionClass(solutionClass)
                .withEntityClasses(entityClass)
                .withEasyScoreCalculatorClass(scoreCalculatorClass)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit(optimalScore));
        var defaultPhaseSolution = PlannerTestUtils.solve(solverConfigSupplier.get(), problemSupplier.get());
        var explicitPhaseSolution = PlannerTestUtils.solve(solverConfigSupplier.get()
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig()), problemSupplier.get());
        assertThat(assignment.apply(defaultPhaseSolution))
                .isEqualTo(assignment.apply(explicitPhaseSolution));
    }
}
