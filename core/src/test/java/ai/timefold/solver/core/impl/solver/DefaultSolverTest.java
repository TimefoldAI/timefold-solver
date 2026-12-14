package ai.timefold.solver.core.impl.solver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.score.calculator.AnalyzableIncrementalScoreCalculator;
import ai.timefold.solver.core.api.score.calculator.ConstraintMatchRegistry;
import ai.timefold.solver.core.api.score.calculator.EasyScoreCalculator;
import ai.timefold.solver.core.api.score.calculator.IncrementalScoreCalculator;
import ai.timefold.solver.core.api.score.stream.ConstraintRef;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.api.solver.SolverRunSummary;
import ai.timefold.solver.core.api.solver.phase.PhaseCommand;
import ai.timefold.solver.core.api.solver.phase.PhaseCommandContext;
import ai.timefold.solver.core.api.solver.phase.PhaseType;
import ai.timefold.solver.core.api.solver.termination.TerminationType;
import ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig;
import ai.timefold.solver.core.config.constructionheuristic.placer.QueuedEntityPlacerConfig;
import ai.timefold.solver.core.config.constructionheuristic.placer.QueuedValuePlacerConfig;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder;
import ai.timefold.solver.core.config.heuristic.selector.entity.EntitySelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.entity.EntitySorterManner;
import ai.timefold.solver.core.config.heuristic.selector.entity.pillar.PillarSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.list.DestinationSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.list.SubListSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.MoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.factory.MoveIteratorFactoryConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarSwapMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.RuinRecreateMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.SwapMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListRuinRecreateMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListSwapMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.SubListChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.SubListSwapMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.kopt.KOptListMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.value.ValueSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.value.ValueSorterManner;
import ai.timefold.solver.core.config.localsearch.LocalSearchNeighborhoodsConfig;
import ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig;
import ai.timefold.solver.core.config.localsearch.LocalSearchType;
import ai.timefold.solver.core.config.phase.custom.CustomPhaseConfig;
import ai.timefold.solver.core.config.score.director.ScoreDirectorFactoryConfig;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.config.solver.PreviewFeature;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationCompositionStyle;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import ai.timefold.solver.core.impl.domain.variable.ListVariableState;
import ai.timefold.solver.core.impl.heuristic.move.AbstractSelectorBasedMove;
import ai.timefold.solver.core.impl.heuristic.selector.move.factory.MoveIteratorFactory;
import ai.timefold.solver.core.impl.localsearch.scope.LocalSearchStepScope;
import ai.timefold.solver.core.impl.phase.DefaultPhaseId;
import ai.timefold.solver.core.impl.phase.Phase;
import ai.timefold.solver.core.impl.phase.event.PhaseLifecycleListenerAdapter;
import ai.timefold.solver.core.impl.phase.scope.AbstractPhaseScope;
import ai.timefold.solver.core.impl.phase.scope.AbstractStepScope;
import ai.timefold.solver.core.impl.score.DummySimpleScoreEasyScoreCalculator;
import ai.timefold.solver.core.impl.score.director.InnerScoreDirector;
import ai.timefold.solver.core.impl.score.director.ScoreDirector;
import ai.timefold.solver.core.impl.score.director.VariableDescriptorAwareScoreDirector;
import ai.timefold.solver.core.impl.solver.DefaultSolverJob.FirstInitializedSolutionPhaseLifecycleListener;
import ai.timefold.solver.core.impl.solver.DefaultSolverJob.StartSolverJobPhaseLifecycleListener;
import ai.timefold.solver.core.impl.solver.scope.SolverScope;
import ai.timefold.solver.core.impl.solver.termination.DefaultTerminationId;
import ai.timefold.solver.core.impl.util.MathUtils;
import ai.timefold.solver.core.impl.util.Pair;
import ai.timefold.solver.core.preview.api.move.builtin.Moves;
import ai.timefold.solver.core.preview.api.neighborhood.Neighborhood;
import ai.timefold.solver.core.preview.api.neighborhood.NeighborhoodBuilder;
import ai.timefold.solver.core.preview.api.neighborhood.NeighborhoodProvider;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.TestdataValue;
import ai.timefold.solver.core.testdomain.classloader.TestdataSeparateClassLoaderDomain;
import ai.timefold.solver.core.testdomain.common.DummyHardSoftEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.list.TestdataListEntity;
import ai.timefold.solver.core.testdomain.list.TestdataListSolution;
import ai.timefold.solver.core.testdomain.list.TestdataListValue;
import ai.timefold.solver.core.testdomain.list.TestdataListVarEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.list.pinned.TestdataPinnedListEntity;
import ai.timefold.solver.core.testdomain.list.pinned.TestdataPinnedListSolution;
import ai.timefold.solver.core.testdomain.list.pinned.TestdataPinnedListValue;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListEntity;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListSolution;
import ai.timefold.solver.core.testdomain.list.pinned.index.TestdataPinnedWithIndexListValue;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListEntity;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListSolution;
import ai.timefold.solver.core.testdomain.list.unassignedvar.TestdataAllowsUnassignedValuesListValue;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingStoredValuesSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingValue;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.TestdataListUnassignedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.TestdataListUnassignedEntityProvidingScoreCalculator;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.TestdataListUnassignedEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.sortedset.TestdataListUnassignedEntityProvidingSortedSetEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.unassignedvar.sortedset.TestdataListUnassignedEntityProvidingSortedSetSolution;
import ai.timefold.solver.core.testdomain.mixed.multientity.TestdataMixedEntityEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.mixed.multientity.TestdataMixedMultiEntityFirstEntity;
import ai.timefold.solver.core.testdomain.mixed.multientity.TestdataMixedMultiEntitySecondEntity;
import ai.timefold.solver.core.testdomain.mixed.multientity.TestdataMixedMultiEntitySecondValue;
import ai.timefold.solver.core.testdomain.mixed.multientity.TestdataMixedMultiEntitySolution;
import ai.timefold.solver.core.testdomain.mixed.singleentity.MixedCustomMoveIteratorFactory;
import ai.timefold.solver.core.testdomain.mixed.singleentity.MixedCustomPhaseCommand;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedEntity;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedOtherValue;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedSolution;
import ai.timefold.solver.core.testdomain.mixed.singleentity.TestdataMixedValue;
import ai.timefold.solver.core.testdomain.mixed.singleentity.multipleprovider.TestdataMixedMultipleProviderEntity;
import ai.timefold.solver.core.testdomain.mixed.singleentity.multipleprovider.TestdataMixedMultipleProviderSolution;
import ai.timefold.solver.core.testdomain.mixed.singleentity.unassignedvar.TestdataUnassignedMixedEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.mixed.singleentity.unassignedvar.TestdataUnassignedMixedEntity;
import ai.timefold.solver.core.testdomain.mixed.singleentity.unassignedvar.TestdataUnassignedMixedSolution;
import ai.timefold.solver.core.testdomain.multientity.TestdataHerdEntity;
import ai.timefold.solver.core.testdomain.multientity.TestdataLeadEntity;
import ai.timefold.solver.core.testdomain.multientity.TestdataMultiEntitySolution;
import ai.timefold.solver.core.testdomain.multivar.TestdataMultiVarEntity;
import ai.timefold.solver.core.testdomain.multivar.TestdataMultiVarSolution;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedEntity;
import ai.timefold.solver.core.testdomain.pinned.TestdataPinnedSolution;
import ai.timefold.solver.core.testdomain.score.TestdataHardSoftScoreSolution;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentEntity;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentSolution;
import ai.timefold.solver.core.testdomain.shadow.concurrent.TestdataConcurrentValue;
import ai.timefold.solver.core.testdomain.shadow.inverserelation.TestdataInverseRelationConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.inverserelation.TestdataInverseRelationEntity;
import ai.timefold.solver.core.testdomain.shadow.inverserelation.TestdataInverseRelationSolution;
import ai.timefold.solver.core.testdomain.shadow.inverserelation.TestdataInverseRelationValue;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldConstraintProvider;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldEntity;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldSolution;
import ai.timefold.solver.core.testdomain.shadow.no_inconsistent_field.TestdataDependencyNoInconsistentFieldValue;
import ai.timefold.solver.core.testdomain.sort.comparator.OneValuePerEntityComparatorEasyScoreCalculator;
import ai.timefold.solver.core.testdomain.sort.comparator.TestdataComparatorSortableEntity;
import ai.timefold.solver.core.testdomain.sort.comparator.TestdataComparatorSortableSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.TestdataEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multientity.TestdataMultiEntityEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multientity.TestdataMultiEntityEntityProvidingScoreCalculator;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multientity.TestdataMultiEntityEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multientity.TestdataMultiEntitySolutionRangeEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multivar.TestdataAllowsUnassignedMultiVarEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multivar.TestdataAllowsUnassignedMultiVarEntityProvidingScoreCalculator;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.multivar.TestdataAllowsUnassignedMultiVarEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.TestdataAllowsUnassignedEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.TestdataAllowsUnassignedEntityProvidingScoreCalculator;
import ai.timefold.solver.core.testdomain.valuerange.entityproviding.unassignedvar.TestdataAllowsUnassignedEntityProvidingSolution;
import ai.timefold.solver.core.testutil.BestScoreChangedEvent;
import ai.timefold.solver.core.testutil.MockClock;
import ai.timefold.solver.core.testutil.NoChangeCustomPhaseCommand;
import ai.timefold.solver.core.testutil.PlannerTestUtils;

import org.assertj.core.api.Assertions;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@ExtendWith(SoftAssertionsExtension.class)
@Execution(ExecutionMode.CONCURRENT)
class DefaultSolverTest {

    @Test
    void solve() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2")));

        solution = PlannerTestUtils.solveAssertingEvents(solverConfig, solution,
                BestScoreChangedEvent.constructionHeuristic(SimpleScore.ZERO, 0));
        assertThat(solution).isNotNull();
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValue() == null)).isEmpty();
    }

    @Test
    void solveAndSummarizeReturnsSameSolutionAsSolve() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();

        var solution = solver.solve(TestdataSolution.generateSolution(3, 4));
        var result = solver.solveAndSummarize(TestdataSolution.generateSolution(3, 4));

        assertThat(result.solution().getScore()).isEqualTo(solution.getScore());
        assertThat(result.solution().getEntityList())
                .map(entity -> entity.getValue().getCode())
                .containsExactlyElementsOf(solution.getEntityList().stream()
                        .map(entity -> entity.getValue().getCode())
                        .toList());
    }

    @Test
    void solveAndSummarize() throws InterruptedException, ExecutionException {
        var clock = new MockClock(Clock.systemDefaultZone());
        var solverConfig = new SolverConfig(clock)
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig().withSpentLimit(Duration.ofSeconds(1)));
        var solution = TestdataSolution.generateSolution(2, 2);
        solution.getEntityList().forEach(entity -> entity.setValue(null));
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        var localSearchStepEnded = new CountDownLatch(1);
        ((DefaultSolver<TestdataSolution>) solver).addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void stepEnded(AbstractStepScope<TestdataSolution> stepScope) {
                if (stepScope instanceof LocalSearchStepScope<TestdataSolution>) {
                    localSearchStepEnded.countDown();
                }
            }
        });

        var executor = Executors.newSingleThreadExecutor();
        try {
            var future = executor.submit(() -> solver.solveAndSummarize(solution));
            assertThat(localSearchStepEnded.await(10, TimeUnit.SECONDS)).isTrue();
            clock.tick(Duration.ofMillis(1001));
            await().atMost(Duration.ofSeconds(1)).until(future::isDone);

            var summary = future.get();
            assertSoftly(softly -> {
                softly.assertThat(summary.solvingDuration()).isEqualTo(Duration.ofMillis(1001));
                softly.assertThat(summary.moveEvaluationCount()).isPositive();
                softly.assertThat(summary.moveEvaluationSpeed())
                        .isEqualTo(MathUtils.getSpeed(summary.moveEvaluationCount(), 1001));
                softly.assertThat(summary.scoreCalculationCount()).isPositive();
                softly.assertThat(summary.scoreCalculationSpeed())
                        .isEqualTo(MathUtils.getSpeed(summary.scoreCalculationCount(), 1001));
                softly.assertThat(summary.solutionInitialized()).isTrue();
                softly.assertThat(summary.problemSizeStatistics()).isNotNull();
                softly.assertThat(summary.terminatedEarly()).isFalse();
                softly.assertThat(summary.termination())
                        .isEqualTo(new DefaultTerminationId(TerminationType.SPENT_LIMIT, ROOT_TERMINATION_ID, 0, null));
                softly.assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.LOCAL_SEARCH, 1));
                softly.assertThat(summary.timeToBestSolution()).isEqualTo(Duration.ZERO);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    private static final DefaultTerminationId ROOT_TERMINATION_ID =
            new DefaultTerminationId(TerminationType.OR, null, 0, null);

    private static SolverRunSummary solveAndSummarizeUninitialized(SolverConfig solverConfig) {
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        return solver.solveAndSummarize(TestdataSolution.generateUninitializedSolution(2, 2));
    }

    @Test
    void summaryWhenLastPhaseCompleted() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig());

        var summary = solveAndSummarizeUninitialized(solverConfig);
        assertThat(summary.terminatedEarly()).isFalse();
        assertThat(summary.termination()).isNull();
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.CONSTRUCTION_HEURISTIC, 0));
    }

    @Test
    void summaryWithPhaseTermination() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(),
                        new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig().withStepCountLimit(3)));

        var summary = solveAndSummarizeUninitialized(solverConfig);
        var phaseRootId = new DefaultTerminationId(TerminationType.OR, null, 0, 1);
        assertThat(summary.terminatedEarly()).isFalse();
        assertThat(summary.termination())
                .isEqualTo(new DefaultTerminationId(TerminationType.STEP_COUNT_LIMIT, phaseRootId, 0, 1));
        assertThat(summary.termination().phaseIndex()).hasValue(1);
        assertThat(summary.termination().parent().phaseIndex()).hasValue(1);
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.LOCAL_SEARCH, 1));
    }

    @Test
    void summaryWithSolverStepCountLimit() {
        // The bridge checks the solver termination from inside the phase.
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(3));

        var summary = solveAndSummarizeUninitialized(solverConfig);
        assertThat(summary.termination())
                .isEqualTo(new DefaultTerminationId(TerminationType.STEP_COUNT_LIMIT, ROOT_TERMINATION_ID, 0, null));
        assertThat(summary.termination().phaseIndex()).isEmpty();
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.LOCAL_SEARCH, 1));
    }

    @Test
    void summaryWithBestScoreLimit() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig()
                        .withSpentLimit(Duration.ofHours(1))
                        .withBestScoreLimit("0"));

        var summary = solveAndSummarizeUninitialized(solverConfig);
        assertThat(summary.termination())
                .isEqualTo(new DefaultTerminationId(TerminationType.BEST_SCORE_LIMIT, ROOT_TERMINATION_ID, 0, null));
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.CONSTRUCTION_HEURISTIC, 0));
    }

    @Test
    void solverLevelAndWaitsForPhaseOnlyTermination() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig()
                        .withTerminationCompositionStyle(TerminationCompositionStyle.AND)
                        .withMoveCountLimit(10L)
                        .withStepCountLimit(100));
        var summary = solveAndSummarizeUninitialized(solverConfig);
        // Every local search step evaluates at least one move.
        assertThat(summary.moveEvaluationCount()).isGreaterThanOrEqualTo(100L);
        assertThat(summary.termination()).isEqualTo(new DefaultTerminationId(TerminationType.AND, null, 0, null));
    }

    @Test
    void solverLevelAndOfPhaseOnlyTerminationsRunsThePhases() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig()
                        .withTerminationCompositionStyle(TerminationCompositionStyle.AND)
                        .withStepCountLimit(10)
                        .withUnimprovedStepCountLimit(5));
        var summary = solveAndSummarizeUninitialized(solverConfig);
        assertThat(summary.moveEvaluationCount()).isGreaterThanOrEqualTo(10L);
        assertThat(summary.termination()).isEqualTo(new DefaultTerminationId(TerminationType.AND, null, 0, null));
    }

    @Test
    void summaryWithAndTermination() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig()
                        .withTerminationCompositionStyle(TerminationCompositionStyle.AND)
                        .withStepCountLimit(3)
                        .withBestScoreLimit("0"));

        var summary = solveAndSummarizeUninitialized(solverConfig);
        assertThat(summary.termination()).isEqualTo(new DefaultTerminationId(TerminationType.AND, null, 0, null));
    }

    @Test
    void summaryWithBestScoreFeasibleSkipsLocalSearch() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataHardSoftScoreSolution.class, TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyHardSoftEasyScoreCalculator.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), new LocalSearchPhaseConfig())
                .withTerminationConfig(new TerminationConfig().withBestScoreFeasible(true));
        var solution = TestdataHardSoftScoreSolution.generateSolution(2, 2);
        solution.getEntityList().forEach(entity -> entity.setValue(null));

        var summary = SolverFactory.<TestdataHardSoftScoreSolution> create(solverConfig).buildSolver()
                .solveAndSummarize(solution);
        assertThat(summary.termination())
                .isEqualTo(new DefaultTerminationId(TerminationType.BEST_SCORE_FEASIBLE, ROOT_TERMINATION_ID, 0, null));
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.CONSTRUCTION_HEURISTIC, 0));
    }

    @Test
    void summaryWhenTerminationFiresAsLastPhaseRunsOutOfWork() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataHardSoftScoreSolution.class, TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyHardSoftEasyScoreCalculator.class)
                .withPhases(new ConstructionHeuristicPhaseConfig())
                .withTerminationConfig(new TerminationConfig().withBestScoreFeasible(true));
        var solution = TestdataHardSoftScoreSolution.generateSolution(2, 2);
        solution.getEntityList().forEach(entity -> entity.setValue(null));

        var summary = SolverFactory.<TestdataHardSoftScoreSolution> create(solverConfig).buildSolver()
                .solveAndSummarize(solution);
        assertThat(summary.termination())
                .isEqualTo(new DefaultTerminationId(TerminationType.BEST_SCORE_FEASIBLE, ROOT_TERMINATION_ID, 0, null));
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.CONSTRUCTION_HEURISTIC, 0));
    }

    @Test
    void summaryIgnoresTerminateEarlyAfterPhasesEnded() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig());
        var solver = (DefaultSolver<TestdataSolution>) SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void solvingEnded(SolverScope<TestdataSolution> solverScope) {
                solver.terminateEarly();
            }
        });

        var summary = solver.solveAndSummarize(TestdataSolution.generateUninitializedSolution(2, 2));
        assertThat(summary.terminatedEarly()).isFalse();
    }

    @Test
    void summaryWhenTerminateEarlyPreventsProblemChangeRestart() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig());
        var solver = (DefaultSolver<TestdataSolution>) SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        // A pending problem change would restart the solver, but terminateEarly() ends the run instead.
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void solvingEnded(SolverScope<TestdataSolution> solverScope) {
                solver.addProblemChange((workingSolution, problemChangeDirector) -> {
                });
                solver.terminateEarly();
            }
        });

        var summary = solver.solveAndSummarize(TestdataSolution.generateUninitializedSolution(2, 2));
        assertThat(summary.terminatedEarly()).isTrue();
        assertThat(summary.termination()).isNull();
    }

    @Test
    void problemChangeFailsOnEntityOnlyInValueRange() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListEntityProvidingStoredValuesSolution.class,
                TestdataListEntityProvidingEntity.class, TestdataListEntityProvidingValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig());
        var solver = (DefaultSolver<TestdataListEntityProvidingStoredValuesSolution>) SolverFactory
                .<TestdataListEntityProvidingStoredValuesSolution> create(solverConfig).buildSolver();
        var added = new AtomicBoolean();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void solvingEnded(SolverScope<TestdataListEntityProvidingStoredValuesSolution> solverScope) {
                if (added.compareAndSet(false, true)) {
                    // The new value is in the value range, but in no entity collection.
                    solver.addProblemChange((workingSolution, problemChangeDirector) -> problemChangeDirector
                            .changeProblemProperty(workingSolution.getEntityList().get(0),
                                    entity -> entity.getValueRange().add(new TestdataListEntityProvidingValue("y"))));
                }
            }
        });
        var x = new TestdataListEntityProvidingValue("x");
        var solution = new TestdataListEntityProvidingStoredValuesSolution();
        solution.setEntityList(List.of(new TestdataListEntityProvidingEntity("e1", new ArrayList<>(List.of(x)))));
        solution.setValueList(List.of(x));
        assertThatIllegalStateException()
                .isThrownBy(() -> solver.solve(solution))
                .withMessageContaining("The value (y) in the value range of the planning variable (valueList)");
    }

    @Test
    void summaryOfIdleDaemonStoppedByTerminateEarly() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withDaemon(true)
                .withPhases(new ConstructionHeuristicPhaseConfig());
        var solver = (DefaultSolver<TestdataSolution>) SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        // The daemon then waits for problem changes, until terminateEarly() ends the run.
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void solvingEnded(SolverScope<TestdataSolution> solverScope) {
                solver.terminateEarly();
            }
        });

        var summary = solver.solveAndSummarize(TestdataSolution.generateUninitializedSolution(2, 2));
        assertThat(summary.terminatedEarly()).isTrue();
        assertThat(summary.termination()).isNull();
    }

    @Test
    void summaryWithEmptyEntityList() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var solution = TestdataSolution.generateSolution(2, 0);

        var summary = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver().solveAndSummarize(solution);
        assertThat(summary.terminatedEarly()).isFalse();
        assertThat(summary.termination()).isNull();
        assertThat(summary.lastPhase()).isNull();
    }

    @Test
    void summaryWithRuinRecreateMoveSelector() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(),
                        new LocalSearchPhaseConfig()
                                .withMoveSelectorConfig(new RuinRecreateMoveSelectorConfig())
                                .withTerminationConfig(new TerminationConfig().withStepCountLimit(3)));

        var summary = solveAndSummarizeUninitialized(solverConfig);
        // The nested Construction Heuristic of ruin and recreate is not a phase of the solver.
        assertThat(summary.lastPhase()).isEqualTo(new DefaultPhaseId(PhaseType.LOCAL_SEARCH, 1));
        assertThat(summary.termination()).isEqualTo(new DefaultTerminationId(TerminationType.STEP_COUNT_LIMIT,
                new DefaultTerminationId(TerminationType.OR, null, 0, 1), 0, 1));
    }

    @Test
    void solveAndSummarizeUninitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(1));
        var solution = TestdataSolution.generateSolution(2, 2);
        solution.getEntityList().forEach(entity -> entity.setValue(null));
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();

        var summary = solver.solveAndSummarize(solution);
        assertThat(summary.solutionInitialized()).isFalse();
    }

    @Test
    void solveAndSummarizeFails() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(new ThrowingCommand()));
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();

        assertThatThrownBy(() -> solver.solveAndSummarize(TestdataSolution.generateSolution(2, 2)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(ThrowingCommand.MESSAGE);
    }

    @Test
    void solveAndSummarizeTwiceDoesNotAccumulate() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var solver = SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();

        var first = solver.solveAndSummarize(TestdataSolution.generateSolution(3, 4));
        var second = solver.solveAndSummarize(TestdataSolution.generateSolution(3, 4));

        assertThat(first.scoreCalculationCount()).isPositive();
        assertThat(second.scoreCalculationCount()).isEqualTo(first.scoreCalculationCount());
        assertThat(second.moveEvaluationCount()).isEqualTo(first.moveEvaluationCount());
    }

    private static final class ThrowingCommand implements PhaseCommand<Object> {

        static final String MESSAGE = "Solving failed on purpose.";

        @Override
        public void changeWorkingSolution(PhaseCommandContext<Object> context) {
            throw new IllegalStateException(MESSAGE);
        }

    }

    @Test
    void solveWithNeighborhoods() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        var solution = TestdataSolution.generateSolution(3, 2);

        solution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(solution).isNotNull();
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValue() == null)).isEmpty();
    }

    @Test
    void solveWithDefaultNeighborhoodProviderListVar() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataListSolution.class)
                .withEntityClasses(TestdataListEntity.class, TestdataListValue.class)
                .withEasyScoreCalculatorClass(TestingListEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        // Both values are on the same entity; the goal of the solver is to move one of them to the other entity.
        var solution = TestdataListSolution.generateUninitializedSolution(2, 2);
        var v1 = solution.getValueList().getFirst();
        var v2 = solution.getValueList().get(1);
        var e1 = solution.getEntityList().getFirst();
        e1.addValue(v1);
        e1.addValue(v2);
        SolutionManager.updateShadowVariables(solution);

        solution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(solution).isNotNull();
    }

    @Test
    void solveWithDefaultNeighborhoodProviderMixedModel() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataMixedSolution.class)
                .withEntityClasses(TestdataMixedEntity.class, TestdataMixedValue.class, TestdataMixedOtherValue.class)
                .withEasyScoreCalculatorClass(TestingMixedEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        var solution = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        // Values are assigned in reverse; the solver needs to swap them.
        var e1 = solution.getEntityList().getFirst();
        var e2 = solution.getEntityList().get(1);
        e1.setBasicValue(solution.getOtherValueList().get(1));
        e2.setBasicValue(solution.getOtherValueList().getFirst());
        // Both values are on the same entity; the goal of the solver is to move one of them to the other entity.
        var v1 = solution.getValueList().getFirst();
        var v2 = solution.getValueList().get(1);
        e1.setValueList(new ArrayList<>(List.of(v1, v2)));
        SolutionManager.updateShadowVariables(solution);

        solution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(solution).isNotNull();
    }

    @Test
    void solveWithNeighborhoodsNotEnabled() {
        var solverConfig = new SolverConfig() // Preview feature not enabled.
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")) // Should get there quickly.
                .withPhases(new LocalSearchPhaseConfig()
                        .withNeighborhoodsConfig(new LocalSearchNeighborhoodsConfig()
                                .withNeighborhoodProviderClass(TestingNeighborhoodProvider.class)));

        var solution = TestdataSolution.generateSolution(3, 2);
        Assertions.assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution))
                .isInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("NEIGHBORHOODS");
    }

    @Test
    void neighborhoodsRejectsVariableNeighborhoodDescent() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0"))
                .withPhases(new LocalSearchPhaseConfig()
                        .withLocalSearchType(LocalSearchType.VARIABLE_NEIGHBORHOOD_DESCENT));

        var solution = TestdataSolution.generateSolution(3, 2);
        Assertions.assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not support the Neighborhoods API");
    }

    @Test
    void variableNeighborhoodDescentStillWorksWithoutNeighborhoods() {
        // Preview feature not enabled: plain VND, using legacy move selectors, must remain unaffected.
        var solverConfig = new SolverConfig()
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0"))
                .withPhases(new LocalSearchPhaseConfig()
                        .withLocalSearchType(LocalSearchType.VARIABLE_NEIGHBORHOOD_DESCENT));

        var solution = TestdataSolution.generateSolution(3, 2);
        var result = PlannerTestUtils.solve(solverConfig, solution);
        Assertions.assertThat(result).isNotNull();
    }

    @Test
    void solveWithNeighborhoodsAndMoveSelectors() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")) // Should get there quickly.
                // Swaps are coming from move selectors, other moves are coming from default Neighborhood provider.
                .withPhases(new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(new SwapMoveSelectorConfig()));

        var solution = TestdataSolution.generateSolution(3, 2);
        var result = PlannerTestUtils.solve(solverConfig, solution);
        Assertions.assertThat(result).isNotNull();
    }

    @Test
    void solveWithDefaultNeighborhoodProvider() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataSolution.class)
                .withEntityClasses(TestdataEntity.class)
                .withEasyScoreCalculatorClass(DummyEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        var solution = TestdataSolution.generateSolution(3, 2);
        var result = PlannerTestUtils.solve(solverConfig, solution);
        Assertions.assertThat(result).isNotNull();
    }

    @Test
    void solveWithDefaultNeighborhoodProviderMultiVar() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataMultiVarSolution.class)
                .withEntityClasses(TestdataMultiVarEntity.class)
                .withEasyScoreCalculatorClass(DummyMultiVarEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        var solution = TestdataMultiVarSolution.generateSolution(2, 3, 3);
        var result = PlannerTestUtils.solve(solverConfig, solution);
        Assertions.assertThat(result).isNotNull();
    }

    @Test
    void solveWithDefaultNeighborhoodProviderMultiEntity() {
        var solverConfig = new SolverConfig()
                .withPreviewFeature(PreviewFeature.NEIGHBORHOODS)
                .withSolutionClass(TestdataMultiEntitySolution.class)
                .withEntityClasses(TestdataLeadEntity.class, TestdataHerdEntity.class)
                .withEasyScoreCalculatorClass(DummyMultiEntityEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig()
                        .withBestScoreLimit("0")); // Should get there quickly.

        // Set each value to be the same, so that the solver has to split them.
        var solution = TestdataMultiEntitySolution.generateUninitializedSolution(2, 2);
        solution.getLeadEntityList().forEach(e -> e.setValue(solution.getValueList().getFirst()));
        solution.getHerdEntityList().forEach(e -> e.setLeadEntity(solution.getLeadEntityList().getFirst()));

        // Zero result means each value has different value.
        var result = PlannerTestUtils.solve(solverConfig, solution);
        Assertions.assertThat(result).isNotNull();
    }

    @Test
    void solveCorruptedEasyPhaseAsserted() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.PHASE_ASSERT)
                .withEasyScoreCalculatorClass(CorruptedEasyScoreCalculator.class);

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2")));

        Assertions.assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution, false))
                .hasMessageContaining("corruption")
                .hasMessageContaining(EnvironmentMode.FULL_ASSERT.name())
                .hasMessageContaining(EnvironmentMode.NO_ASSERT.name());
    }

    @Test
    void solveCorruptedEasyUnasserted() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.NO_ASSERT)
                .withEasyScoreCalculatorClass(CorruptedEasyScoreCalculator.class);

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2")));

        Assertions.assertThatNoException()
                .isThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution, true));
    }

    @Test
    void solveCorruptedEasyUninitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.FULL_ASSERT)
                .withEasyScoreCalculatorClass(CorruptedEasyScoreCalculator.class);

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2")));

        Assertions.assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution, false))
                .hasMessageContaining("Score corruption")
                .hasMessageContaining("workingScore")
                .hasMessageContaining("uncorruptedScore")
                .hasMessageContaining("Score corruption analysis could not be generated");
    }

    @Test
    void solveCorruptedEasyInitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.FULL_ASSERT)
                .withEasyScoreCalculatorClass(CorruptedEasyScoreCalculator.class);

        var solution = new TestdataSolution("s1");
        var value1 = new TestdataValue("v1");
        var value2 = new TestdataValue("v2");
        solution.setValueList(List.of(value1, value2));
        var entity1 = new TestdataEntity("e1");
        entity1.setValue(value1);
        var entity2 = new TestdataEntity("e2");
        entity2.setValue(value2);
        solution.setEntityList(List.of(entity1, entity2));

        Assertions.assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution, false))
                .hasMessageContaining("Score corruption")
                .hasMessageContaining("workingScore")
                .hasMessageContaining("uncorruptedScore")
                .hasMessageContaining("Score corruption analysis could not be generated");
    }

    @Test
    void solveEmptyEntityList() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(new FailCommand()));

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Collections.emptyList());

        solution = PlannerTestUtils.solveAssertingEvents(solverConfig, solution,
                BestScoreChangedEvent.solvingStarted(SimpleScore.ZERO));
        assertThat(solution).isNotNull();
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValue() == null)).isEmpty();
    }

    @NullMarked
    private static final class FailCommand implements PhaseCommand<Object> {

        @Override
        public void changeWorkingSolution(PhaseCommandContext<Object> context) {
            fail("All phases should be skipped because there are no movable entities.");
        }

    }

    @Test
    void solveEmptyEntityListAndEmptyValueList() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(new FailCommand()));

        var solution = new TestdataSolution("s1");
        solution.setValueList(Collections.emptyList());
        solution.setEntityList(Collections.emptyList());

        solution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(solution).isNotNull();
        assertThat(solution.getScore()).isNotNull();
    }

    @Test
    void solvePinnedEntityList() {
        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataPinnedSolution.class, TestdataPinnedEntity.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(new FailCommand()));

        var solution = new TestdataPinnedSolution("s1");
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        solution.setValueList(Arrays.asList(v1, v2));
        solution.setEntityList(Arrays.asList(new TestdataPinnedEntity("e1", v1, true),
                new TestdataPinnedEntity("e2", v2, true)));

        solution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(solution).isNotNull();
        assertThat(solution.getScore()).isEqualTo(SimpleScore.ZERO);
    }

    @Test
    void solveStopsWhenUninitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommandClassList(Collections.singletonList(NoChangeCustomPhaseCommand.class)));

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2"),
                new TestdataEntity("e3"), new TestdataEntity("e4"), new TestdataEntity("e5")));

        solution = PlannerTestUtils.solve(solverConfig, solution, false);
        assertThat(solution).isNotNull();
        assertThat(solution.getScore()).isNotNull();
    }

    @Test
    void solveStopsWhenPartiallyInitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig()
                        // Run only 2 steps, although 5 are needed to initialize all entities
                        .withTerminationConfig(new TerminationConfig().withStepCountLimit(2)));

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2"),
                new TestdataEntity("e3"), new TestdataEntity("e4"), new TestdataEntity("e5")));

        solution = PlannerTestUtils.solve(solverConfig, solution);
        assertThat(solution.getEntityList().stream().filter(e -> e.getValue() == null))
                .isNotEmpty();
    }

    @Test
    @Timeout(60)
    void solveWithProblemChange() throws InterruptedException {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        solverConfig.setDaemon(true); // Avoid terminating the solver too quickly.
        SolverFactory<TestdataSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = solverFactory.buildSolver();
        final var valueCount = 4;
        var solution = TestdataSolution.generateSolution(valueCount, valueCount);

        var bestSolution = new AtomicReference<TestdataSolution>();
        var solutionWithProblemChangeReceived = new CountDownLatch(1);
        solver.addEventListener(bestSolutionChangedEvent -> {
            if (bestSolutionChangedEvent.isEveryProblemChangeProcessed()) {
                var newBestSolution = bestSolutionChangedEvent.getNewBestSolution();
                if (newBestSolution.getValueList().size() == valueCount + 1) {
                    bestSolution.set(newBestSolution);
                    solutionWithProblemChangeReceived.countDown();
                }
            }
        });

        try (var executorService = Executors.newSingleThreadExecutor()) {
            executorService.submit(() -> {
                solver.solve(solution);
            });

            solver.addProblemChange((workingSolution, problemChangeDirector) -> problemChangeDirector
                    .addProblemFact(new TestdataValue("added value"), solution.getValueList()::add));

            solutionWithProblemChangeReceived.await();
            assertThat(bestSolution.get().getValueList()).hasSize(valueCount + 1);
            solver.terminateEarly();
        }
    }

    @Test
    @Timeout(60)
    void problemChangeAfterTheSolveRunsOnAScoreDirectorOfItsOwn() throws InterruptedException {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        // LS (the last phase) overridden to a stricter EnvironmentMode than the global one,
        // so the run ends on a score director which is not the one the first phase ran on.
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        solverConfig.setDaemon(true); // Keep the solver waiting for the problem change instead of returning.
        SolverFactory<TestdataSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataSolution>) solverFactory.buildSolver();

        var firstRunEnded = new CountDownLatch(1);
        var changeProcessed = new CountDownLatch(1);
        var firstPhaseScoreDirectorList = new CopyOnWriteArrayList<InnerScoreDirector<TestdataSolution, SimpleScore>>();
        var restartedFirstPhaseStarted = new CountDownLatch(1);
        var lastPhaseScoreDirector = new AtomicReference<InnerScoreDirector<TestdataSolution, SimpleScore>>();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void phaseStarted(AbstractPhaseScope<TestdataSolution> phaseScope) {
                if (phaseScope.getPhaseIndex() == 0) {
                    firstPhaseScoreDirectorList.add(phaseScope.getScoreDirector());
                    if (firstPhaseScoreDirectorList.size() == 2) {
                        restartedFirstPhaseStarted.countDown();
                    }
                } else {
                    lastPhaseScoreDirector.compareAndSet(null, phaseScope.getScoreDirector());
                }
            }

            @Override
            public void solvingEnded(SolverScope<TestdataSolution> solverScope) {
                try {
                    firstRunEnded.countDown();
                    changeProcessed.await();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }
        });

        final var valueCount = 4;
        var problem = TestdataSolution.generateSolution(valueCount, valueCount);
        var endedRunScoreDirectorWasStillClosed = new AtomicBoolean();
        var workingSolutionDuringChange = new AtomicReference<TestdataSolution>();
        var bestSolutionAfterChange = new AtomicReference<TestdataSolution>();
        solver.addEventListener(bestSolutionChangedEvent -> {
            var newBestSolution = bestSolutionChangedEvent.getNewBestSolution();
            if (bestSolutionChangedEvent.isEveryProblemChangeProcessed()
                    && newBestSolution.getValueList().size() == valueCount + 1) {
                bestSolutionAfterChange.compareAndSet(null, newBestSolution);
            }
        });

        try (var executorService = Executors.newSingleThreadExecutor()) {
            try {
                executorService.submit(() -> solver.solve(problem));
                // A problem change queued while a run is in progress terminates that run early,
                // and no phase would run at all.
                // Waiting for the run to end is the point of this test:
                // by then its score director is closed,
                // so checkProblemChanges has to build one of its own to apply the change to.
                firstRunEnded.await();
                // At this point,
                // the solver has completed the first run
                // and will wait for the problem change to be added,
                // ensuring that checkProblemChanges is executed correctly.
                solver.addProblemChange((workingSolution, problemChangeDirector) -> {
                    // close() clears the working solution, which is the observable proof it stayed closed.
                    endedRunScoreDirectorWasStillClosed.set(lastPhaseScoreDirector.get().getWorkingSolution() == null);
                    workingSolutionDuringChange.set(workingSolution);
                    problemChangeDirector.addProblemFact(new TestdataValue("added value"), problem.getValueList()::add);
                });
                // The first run now finishes completely
                changeProcessed.countDown();
                restartedFirstPhaseStarted.await();
            } finally {
                solver.terminateEarly();
            }
        }

        // The score director the run ended on close
        assertThat(endedRunScoreDirectorWasStillClosed).isTrue();
        assertThat(workingSolutionDuringChange.get()).isNotNull();
        // No change to the solution from the first run
        assertThat(workingSolutionDuringChange.get().getEntityList())
                .as("the best solution of the run which just ended is loaded into the new score director")
                .hasSize(valueCount)
                .allMatch(entity -> entity.getValue() != null);
        // The best solution must include the real-time changes
        assertThat(bestSolutionAfterChange.get().getValueList()).hasSize(valueCount + 1);
        // The restarted solver resumes at the first phase, on a score director of its own.
        assertThat(firstPhaseScoreDirectorList).hasSize(2);
        assertThat(firstPhaseScoreDirectorList.get(1)).isNotSameAs(firstPhaseScoreDirectorList.get(0));
    }

    @Test
    void replacedScoreDirectorIsClosedWhenAPhaseOverridesTheEnvironmentMode() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        // LS (the last phase) overridden to a stricter EnvironmentMode than the global one,
        // so SolverContextManager has to swap in a score director for it.
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        SolverFactory<TestdataSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataSolution>) solverFactory.buildSolver();

        var scoreDirectorPerPhase = new ArrayList<InnerScoreDirector<TestdataSolution, SimpleScore>>();
        var replacedDirectorWasClosedOnSwap = new AtomicBoolean();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<TestdataSolution>() {
            @Override
            public void phaseStarted(AbstractPhaseScope<TestdataSolution> phaseScope) {
                // The swap already happened; solver-level listeners run after SolverContextManager.
                if (!scoreDirectorPerPhase.isEmpty()) {
                    // close() clears the working solution, which is the observable proof of the release.
                    replacedDirectorWasClosedOnSwap.set(scoreDirectorPerPhase.get(0).getWorkingSolution() == null);
                }
                scoreDirectorPerPhase.add(phaseScope.getScoreDirector());
            }
        });
        solver.solve(TestdataSolution.generateSolution(2, 2));

        assertThat(scoreDirectorPerPhase).hasSize(2);
        assertThat(scoreDirectorPerPhase.get(1)).isNotSameAs(scoreDirectorPerPhase.get(0));
        assertThat(replacedDirectorWasClosedOnSwap).isTrue();
    }

    @Test
    void ensureScoreCalculationCountConsistent() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        // LS (the last phase) overridden to a stricter EnvironmentMode than the global one,
        // so SolverContextManager swaps in a fresh score director between the two phases.
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        SolverFactory<TestdataSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataSolution>) solverFactory.buildSolver();
        var problem = TestdataSolution.generateSolution(2, 2);

        var countAfterFirstPhase = new AtomicLong(-1);
        var countAtSecondPhaseStart = new AtomicLong(-1);
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<TestdataSolution>() {
            @Override
            public void phaseStarted(AbstractPhaseScope<TestdataSolution> phaseScope) {
                if (phaseScope.getPhaseIndex() == 1) {
                    countAtSecondPhaseStart.set(phaseScope.getScoreDirector().getCalculationCount());
                }
            }

            @Override
            public void phaseEnded(AbstractPhaseScope<TestdataSolution> phaseScope) {
                if (phaseScope.getPhaseIndex() == 0) {
                    countAfterFirstPhase.set(phaseScope.getScoreDirector().getCalculationCount());
                }
            }
        });
        solver.solve(problem);

        // Terminations count score calculations across the whole solve,
        // so the swapped-in score director must continue the running total rather than restart it at zero.
        // Not an exact match: runPhases() calls setWorkingSolutionFromBestSolution() between the two phases,
        // which scores once more on the outgoing director before the swap copies the total over.
        // SolverContextManagerTest pins the exact hand-over.
        assertThat(countAfterFirstPhase).hasPositiveValue();
        assertThat(countAtSecondPhaseStart.get()).isGreaterThanOrEqualTo(countAfterFirstPhase.get());
    }

    @Test
    void solveRepeatedlyBasicVariable(SoftAssertions softly) {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var phaseConfig = new ConstructionHeuristicPhaseConfig();
        // Run only 2 steps at a time, although 5 are needed to initialize all entities.
        var stepCountLimit = 2;
        phaseConfig.setTerminationConfig(new TerminationConfig().withStepCountLimit(stepCountLimit));
        solverConfig.setPhaseConfigList(Collections.singletonList(phaseConfig));
        SolverFactory<TestdataSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = solverFactory.buildSolver();

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        final var entityCount = 5;
        solution.setEntityList(IntStream.rangeClosed(1, entityCount)
                .mapToObj(id -> new TestdataEntity("e" + id))
                .toList());

        var score = SolutionManager.create(solverFactory).update(solution);
        assertThat(score).isNotNull();

        // Keep restarting the solver until the solution is initialized.
        for (var initScore = -entityCount; initScore < 0; initScore += stepCountLimit) {
            var uninitializedCount = solution.getEntityList().stream().filter(e -> e.getValue() == null)
                    .count();
            softly.assertThat(uninitializedCount).isEqualTo(-initScore);
            solution = solver.solve(solution);
        }

        // Finally, the solution is initialized.
        softly.assertThat(solution.getEntityList().stream().filter(e -> e.getValue() == null)).isEmpty();
    }

    @Test
    void solveRepeatedlyListVariable(SoftAssertions softly) {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataListSolution.class, TestdataListEntity.class, TestdataListValue.class);

        // Run only 7 steps at a time, although the total number of steps needed to complete CH is equal to maximumValueRangeSize.
        final var stepCountLimit = 7;
        var phaseConfig = new ConstructionHeuristicPhaseConfig();
        phaseConfig.setTerminationConfig(new TerminationConfig().withStepCountLimit(stepCountLimit));
        solverConfig.setPhaseConfigList(Collections.singletonList(phaseConfig));
        SolverFactory<TestdataListSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = solverFactory.buildSolver();

        final var valueCount = 24;
        var solution = TestdataListSolution.generateUninitializedSolution(valueCount, 8);

        var score = SolutionManager.create(solverFactory).update(solution);
        assertThat(score).isNotNull();

        // Keep restarting the solver until the solution is initialized.
        for (var initScore = -valueCount; initScore < 0; initScore += stepCountLimit) {
            var initializedCount = solution.getEntityList().stream()
                    .map(TestdataListEntity::getValueList)
                    .mapToInt(List::size)
                    .sum();
            softly.assertThat(initializedCount).isLessThan(valueCount);
            solution = solver.solve(solution);
        }

        // Finally, the solution is initialized.
        var initializedCount = solution.getEntityList().stream()
                .map(TestdataListEntity::getValueList)
                .mapToInt(List::size)
                .sum();
        softly.assertThat(initializedCount).isEqualTo(valueCount);
    }

    @Test
    void solveWithAllowsUnassignedValuesListVariable() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataAllowsUnassignedValuesListSolution.class,
                TestdataAllowsUnassignedValuesListEntity.class, TestdataAllowsUnassignedValuesListValue.class)
                .withEasyScoreCalculatorClass(TestdataAllowsUnassignedValuesListEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig().withBestScoreLimit("0"))
                .withPhases();

        var value1 = new TestdataAllowsUnassignedValuesListValue("v1");
        var value2 = new TestdataAllowsUnassignedValuesListValue("v2");
        var value3 = new TestdataAllowsUnassignedValuesListValue("v3");
        var value4 = new TestdataAllowsUnassignedValuesListValue("v4");
        var entity = new TestdataAllowsUnassignedValuesListEntity("e1", value1, value2);

        var solution = new TestdataAllowsUnassignedValuesListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(Arrays.asList(value1, value2, value3, value4));
        SolutionManager.updateShadowVariables(solution);

        var bestSolution = PlannerTestUtils.solve(solverConfig, solution);
        assertSoftly(softly -> {
            softly.assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(0)); // Nothing is assigned.
            var firstEntity = bestSolution.getEntityList().getFirst();
            softly.assertThat(firstEntity.getValueList()).isEmpty();
        });

    }

    @Test
    void solveWithAllowsUnassignedValuesListVariableAndOnlyDown() {
        var scoreDirectorFactoryConfig = new ScoreDirectorFactoryConfig()
                .withInitializingScoreTrend("ONLY_DOWN")
                .withEasyScoreCalculatorClass(MinimizeUnassignedEntitiesEasyScoreCalculator.class);
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataAllowsUnassignedValuesListSolution.class,
                TestdataAllowsUnassignedValuesListEntity.class, TestdataAllowsUnassignedValuesListValue.class)
                .withScoreDirectorFactory(scoreDirectorFactoryConfig)
                .withPhases(new ConstructionHeuristicPhaseConfig());

        var value1 = new TestdataAllowsUnassignedValuesListValue("v1");
        var value2 = new TestdataAllowsUnassignedValuesListValue("v2");
        var value3 = new TestdataAllowsUnassignedValuesListValue("v3");
        var value4 = new TestdataAllowsUnassignedValuesListValue("v4");
        var entity = new TestdataAllowsUnassignedValuesListEntity("e1", value1, value2);

        var solution = new TestdataAllowsUnassignedValuesListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(Arrays.asList(value1, value2, value3, value4));
        SolutionManager.updateShadowVariables(solution);

        var bestSolution = PlannerTestUtils.solve(solverConfig, solution);
        assertSoftly(softly -> {
            // Everything is assigned, even though ONLY_DOWN caused the CH to pick the first selected move.
            // Checks for a bug where NoChangeMove would be generated first, meaning nothing would get assigned.
            softly.assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(4));
            var firstEntity = bestSolution.getEntityList().getFirst();
            softly.assertThat(firstEntity.getValueList()).hasSize(4);
        });

    }

    /**
     * This test is to verify that the CH step is only picked if all moves of the step have been processed.
     * If the CH is terminated before all moves have been processed,
     * the solution should use the result of the previous fully completed step.
     * 
     * @see <a href="https://github.com/TimefoldAI/timefold-solver/issues/1130">GitHub issue 1130</a>.
     */
    @Test
    void solveWithCHAllowsUnassignedValuesListVariableAndTerminateInStep() {
        // This test relies on the implementation detail (!) 
        // that the move to keep the entity unassigned is the last move.
        // Therefore, when our termination kills the solver after the first move in the first step,
        // the move to keep the entity unassigned won't have happened yet.
        // This means the final best solution will have nothing assigned.
        var scoreDirectorFactoryConfig = new ScoreDirectorFactoryConfig()
                .withEasyScoreCalculatorClass(MaximizeUnusedEntitiesEasyScoreCalculator.class);
        var constructionHeuristicConfig = new ConstructionHeuristicPhaseConfig()
                .withTerminationConfig(new TerminationConfig()
                        .withMoveCountLimit(1L));
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataAllowsUnassignedValuesListSolution.class,
                TestdataAllowsUnassignedValuesListEntity.class, TestdataAllowsUnassignedValuesListValue.class)
                .withScoreDirectorFactory(scoreDirectorFactoryConfig)
                .withPhases(constructionHeuristicConfig);

        var value1 = new TestdataAllowsUnassignedValuesListValue("v1");
        var entity = new TestdataAllowsUnassignedValuesListEntity("e1");

        var solution = new TestdataAllowsUnassignedValuesListSolution();
        solution.setEntityList(List.of(entity));
        solution.setValueList(List.of(value1));
        SolutionManager.updateShadowVariables(solution);

        var bestSolution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(1));
    }

    @Test
    void solveWithPlanningListVariableEntityPinFair() {
        var expectedValueCount = 4;
        var solution = TestdataPinnedListSolution.generateUninitializedSolution(expectedValueCount, 3);
        var pinnedEntity = solution.getEntityList().getFirst();
        var pinnedList = pinnedEntity.getValueList();
        var pinnedValue = solution.getValueList().getFirst();
        pinnedList.add(pinnedValue);
        pinnedEntity.setPinned(true);

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataPinnedListSolution.class, TestdataPinnedListEntity.class,
                        TestdataPinnedListValue.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withEasyScoreCalculatorClass(MinimizeUnusedEntitiesEasyScoreCalculator.class);
        var solverFactory = SolverFactory.<TestdataPinnedListSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();
        solution = solver.solve(updateSolution(solverFactory, solution));

        assertThat(solution).isNotNull();
        assertThat(solution.getScore()).isEqualTo(SimpleScore.ZERO); // No unused entities.
        assertThat(solution.getEntityList().getFirst().getValueList())
                .containsExactly(solution.getValueList().getFirst());
        var actualValueCount = solution.getEntityList().stream()
                .mapToInt(e -> e.getValueList().size())
                .sum();
        assertThat(actualValueCount).isEqualTo(expectedValueCount);
    }

    private static <Solution_> Solution_ updateSolution(SolverFactory<Solution_> solverFactory, Solution_ solution) {
        SolutionManager<Solution_, ?> solutionManager = SolutionManager.create(solverFactory);
        solutionManager.update(solution);
        return solution;
    }

    @Test
    void solveWithPlanningListVariableEntityPinUnfair() {
        var expectedValueCount = 4;
        var solution = TestdataPinnedListSolution.generateUninitializedSolution(expectedValueCount, 3);
        var pinnedEntity = solution.getEntityList().getFirst();
        var pinnedList = pinnedEntity.getValueList();
        var pinnedValue = solution.getValueList().getFirst();
        pinnedList.add(pinnedValue);
        pinnedEntity.setPinned(true);

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataPinnedListSolution.class, TestdataPinnedListEntity.class,
                        TestdataPinnedListValue.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withEasyScoreCalculatorClass(MaximizeUnusedEntitiesEasyScoreCalculator.class);
        var solverFactory = SolverFactory.<TestdataPinnedListSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();
        solution = solver.solve(updateSolution(solverFactory, solution));

        assertThat(solution).isNotNull();
        // 1 unused entity; out of 3 total, one is pinned and the other gets all the values.
        assertThat(solution.getScore()).isEqualTo(SimpleScore.of(1));
        assertThat(solution.getEntityList().getFirst().getValueList())
                .containsExactly(solution.getValueList().getFirst());
        var actualValueCount = solution.getEntityList().stream()
                .mapToInt(e -> e.getValueList().size())
                .sum();
        assertThat(actualValueCount).isEqualTo(expectedValueCount);
    }

    @Test
    void solveWithPlanningListVariablePinIndexFair() {
        var expectedValueCount = 4;
        var solution = TestdataPinnedWithIndexListSolution.generateUninitializedSolution(expectedValueCount, 3);
        // Pin the first list entirely.
        var pinnedEntity = solution.getEntityList().getFirst();
        var pinnedList = pinnedEntity.getValueList();
        var pinnedValue = solution.getValueList().getFirst();
        pinnedList.add(pinnedValue);
        pinnedEntity.setPinned(true);
        // In the second list, pin only the first value.
        var partiallyPinnedEntity = solution.getEntityList().get(1);
        var partiallyPinnedList = partiallyPinnedEntity.getValueList();
        var partiallyPinnedValue1 = solution.getValueList().get(1);
        var partiallyPinnedValue2 = solution.getValueList().get(2);
        partiallyPinnedList.add(partiallyPinnedValue1);
        partiallyPinnedList.add(partiallyPinnedValue2);
        partiallyPinnedEntity.setPinIndex(1); // The first value is pinned.
        partiallyPinnedEntity.setPinned(false); // The list isn't pinned overall.

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataPinnedWithIndexListSolution.class, TestdataPinnedWithIndexListEntity.class,
                        TestdataPinnedWithIndexListValue.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withEasyScoreCalculatorClass(MinimizeUnusedEntitiesEasyScoreCalculator.class);
        var solverFactory = SolverFactory.<TestdataPinnedWithIndexListSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();
        solution = solver.solve(updateSolution(solverFactory, solution));

        assertThat(solution).isNotNull();
        assertThat(solution.getScore()).isEqualTo(SimpleScore.ZERO); // No unused entities.
        assertThat(solution.getEntityList().getFirst().getValueList()).containsExactly(solution.getValueList().getFirst());
        assertThat(solution.getEntityList().get(1).getValueList())
                .first()
                .isEqualTo(solution.getValueList().get(1));
        var actualValueCount = solution.getEntityList().stream()
                .mapToInt(e -> e.getValueList().size())
                .sum();
        assertThat(actualValueCount).isEqualTo(expectedValueCount);
    }

    @Test
    void solveWithPlanningListVariablePinIndexUnfair() {
        var expectedValueCount = 4;
        var solution = TestdataPinnedWithIndexListSolution.generateUninitializedSolution(expectedValueCount, 3);
        // Pin the first list entirely.
        var pinnedEntity = solution.getEntityList().getFirst();
        var pinnedList = pinnedEntity.getValueList();
        var pinnedValue = solution.getValueList().getFirst();
        pinnedList.add(pinnedValue);
        pinnedEntity.setPinned(true);
        // In the second list, pin only the first value.
        var partiallyPinnedEntity = solution.getEntityList().get(1);
        var partiallyPinnedList = partiallyPinnedEntity.getValueList();
        var partiallyPinnedValue1 = solution.getValueList().get(1);
        var partiallyPinnedValue2 = solution.getValueList().get(2);
        partiallyPinnedList.add(partiallyPinnedValue1);
        partiallyPinnedList.add(partiallyPinnedValue2);
        partiallyPinnedEntity.setPinIndex(1); // The first value is pinned.
        partiallyPinnedEntity.setPinned(false); // The list isn't pinned overall.

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataPinnedWithIndexListSolution.class, TestdataPinnedWithIndexListEntity.class,
                        TestdataPinnedWithIndexListValue.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withEasyScoreCalculatorClass(MaximizeUnusedEntitiesEasyScoreCalculator.class);
        var solverFactory = SolverFactory.<TestdataPinnedWithIndexListSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();
        solution = solver.solve(updateSolution(solverFactory, solution));

        assertThat(solution).isNotNull();
        // 1 unused entity; out of 3 total, one is pinned and the other gets all the values.
        assertThat(solution.getScore()).isEqualTo(SimpleScore.of(1));
        assertThat(solution.getEntityList().getFirst().getValueList()).containsExactly(solution.getValueList().getFirst());
        assertThat(solution.getEntityList().get(1).getValueList())
                .containsExactlyInAnyOrder(solution.getValueList().get(1),
                        solution.getValueList().get(2),
                        solution.getValueList().get(3));
        assertThat(solution.getEntityList().get(2).getValueList())
                .isEmpty();
    }

    @Test
    void solveCustomConfigListVariable() {
        var valueSelectorConfig = new ValueSelectorConfig("valueList")
                .withId("valueList");
        var mimicReplayingValueSelectorConfig = new ValueSelectorConfig()
                .withMimicSelectorRef("valueList")
                .withVariableName("valueList");
        var valuePlacerConfig = new QueuedValuePlacerConfig()
                .withValueSelectorConfig(valueSelectorConfig)
                .withMoveSelectorConfig(new ListChangeMoveSelectorConfig()
                        .withValueSelectorConfig(mimicReplayingValueSelectorConfig));

        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataListSolution.class, TestdataListEntity.class, TestdataListValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig()
                        .withEntityPlacerConfig(valuePlacerConfig),
                        new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig().withStepCountLimit(16)))
                .withEasyScoreCalculatorClass(TestdataListVarEasyScoreCalculator.class);

        var problem = TestdataListSolution.generateUninitializedSolution(2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValueList().isEmpty()))
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("generateMovesForSingleVar")
    void solveSingleVarMoveConfig(MoveSelectorConfig<?> moveSelectionConfig) {
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = TestdataSolution.generateUninitializedSolution(2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .doesNotThrowAnyException();
    }

    private static List<MoveSelectorConfig<?>> generateMovesForSingleVar() {
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig());
        // Pillar change - basic
        allMoveSelectionConfigList.add(new PillarChangeMoveSelectorConfig());
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig());
        // R&R - basic
        allMoveSelectionConfigList.add(new RuinRecreateMoveSelectorConfig());
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForListVar")
    void solveListVarMoveConfig(MoveSelectorConfig<?> moveSelectionConfig) {
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataListSolution.class, TestdataListEntity.class, TestdataListValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = TestdataListSolution.generateUninitializedSolution(2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .doesNotThrowAnyException();
    }

    private static List<MoveSelectorConfig<?>> generateMovesForListVar() {
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ListChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new ListSwapMoveSelectorConfig());
        // Pillar change - basic
        allMoveSelectionConfigList.add(new SubListChangeMoveSelectorConfig());
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new SubListSwapMoveSelectorConfig());
        // R&R - basic
        allMoveSelectionConfigList.add(new ListRuinRecreateMoveSelectorConfig());
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForMultiVar")
    void solveMultiVarMoveConfig(MoveSelectorConfig<?> moveSelectionConfig) {
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMultiVarSolution.class, TestdataMultiVarEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT);

        var problem = TestdataMultiVarSolution.generateUninitializedSolution(2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .doesNotThrowAnyException();
    }

    private static List<MoveSelectorConfig<?>> generateMovesForMultiVar() {
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig());
        // Pillar change - basic
        var pillarChangeMoveSelectorConfig = new PillarChangeMoveSelectorConfig();
        var pillarChangeEntitySelectorConfig =
                new EntitySelectorConfig().withEntityClass(TestdataMultiVarEntity.class);
        var pillarChangeValueSelectorConfig = new ValueSelectorConfig().withVariableName("primaryValue");
        pillarChangeMoveSelectorConfig
                .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig))
                .withValueSelectorConfig(pillarChangeValueSelectorConfig);
        allMoveSelectionConfigList.add(pillarChangeMoveSelectorConfig);
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig().withPillarSelectorConfig(
                new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig)));
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @Test
    void solveMultiEntity() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMultiEntitySolution.class, TestdataLeadEntity.class, TestdataHerdEntity.class)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));

        var problem = TestdataMultiEntitySolution.generateUninitializedSolution(3, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution).isNotNull();
    }

    @ParameterizedTest
    @MethodSource("generateMovesForMultiEntity")
    void solveMultiEntityMoveConfig(MoveSelectorConfig<?> moveSelectionConfig) {
        // Construction Heuristic
        var leadConstructionHeuristicConfig = new ConstructionHeuristicPhaseConfig()
                .withEntityPlacerConfig(new QueuedEntityPlacerConfig()
                        .withEntitySelectorConfig(new EntitySelectorConfig()
                                .withId(TestdataLeadEntity.class.getName())
                                .withEntityClass(TestdataLeadEntity.class)));
        var herdConstructionHeuristicConfig = new ConstructionHeuristicPhaseConfig()
                .withEntityPlacerConfig(new QueuedEntityPlacerConfig()
                        .withEntitySelectorConfig(new EntitySelectorConfig()
                                .withId(TestdataHerdEntity.class.getName())
                                .withEntityClass(TestdataHerdEntity.class)));
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMultiEntitySolution.class, TestdataLeadEntity.class, TestdataHerdEntity.class)
                .withPhases(leadConstructionHeuristicConfig, herdConstructionHeuristicConfig, localSearchConfig)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig().withBestScoreLimit("0"));

        var problem = TestdataMultiEntitySolution.generateUninitializedSolution(2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution).isNotNull();
    }

    private static List<MoveSelectorConfig<?>> generateMovesForMultiEntity() {
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig());
        // Pillar change - basic
        var pillarChangeMoveSelectorConfig = new PillarChangeMoveSelectorConfig();
        var pillarChangeEntitySelectorConfig =
                new EntitySelectorConfig().withEntityClass(TestdataLeadEntity.class);
        var pillarChangeValueSelectorConfig = new ValueSelectorConfig().withVariableName("value");
        pillarChangeMoveSelectorConfig
                .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig))
                .withValueSelectorConfig(pillarChangeValueSelectorConfig);
        allMoveSelectionConfigList.add(pillarChangeMoveSelectorConfig);
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig().withPillarSelectorConfig(
                new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig)));
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @Test
    void solveMixedModel() {
        // Same size for both list and basic variables
        executeSolveMixedModel(2, 2, 2);
        // Bigger list planning values size
        executeSolveMixedModel(2, 3, 2);
        executeSolveMixedModel(2, 2, 3);
        // Bigger basic planning values size
        executeSolveMixedModel(3, 2, 2);
    }

    @Test
    void solveMultiEntityMixedModel() {
        // Same size for both list and basic variables
        executeSolveMultiEntityMixedModel(2, 2, 2);
        // Bigger list planning values size
        executeSolveMultiEntityMixedModel(2, 3, 2);
        executeSolveMultiEntityMixedModel(2, 2, 3);
        // Bigger basic planning values size
        executeSolveMultiEntityMixedModel(3, 2, 2);
    }

    private void executeSolveMixedModel(int entitySize, int valueSize, int otherValueSize) {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16))
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(entitySize, valueSize, otherValueSize);
        var solution = PlannerTestUtils.solve(solverConfig, problem);

        // Check the solution
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null))
                .isEmpty();

        var expectedSize = Math.max(entitySize - valueSize, 0L);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValueList().isEmpty())
                .count()).isEqualTo(expectedSize);

        // Check cascading shadow variable
        assertThat(solution.getValueList().stream().allMatch(v -> v.getCascadingShadowVariableValue().equals(v.getIndex() + 1)))
                .isTrue();

        // Check declarative shadow variable from basic variable - genuine entity
        assertThat(solution.getEntityList().stream()
                .allMatch(v -> v.getDeclarativeShadowVariableValue().equals(v.getBasicValue().getStrength())))
                .isTrue();

        // Check declarative shadow variable from basic variable - shadow entity
        assertThat(solution.getOtherValueList().stream()
                .allMatch(v -> v.getDeclarativeShadowVariableValue().equals(v.getEntityList().size() + 2)))
                .isTrue();

        // Check declarative shadow variable from list variable - shadow entity
        assertThat(
                solution.getValueList().stream().allMatch(v -> v.getDeclarativeShadowVariableValue().equals(v.getIndex() + 2)))
                .isTrue();
    }

    void executeSolveMultiEntityMixedModel(int entitySize, int valueSize, int otherValueSize) {
        // Solver Config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedMultiEntitySolution.class, TestdataMixedMultiEntityFirstEntity.class,
                TestdataMixedMultiEntitySecondEntity.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L))
                .withEasyScoreCalculatorClass(TestdataMixedEntityEasyScoreCalculator.class);

        var problem = TestdataMixedMultiEntitySolution.generateUninitializedSolution(entitySize, valueSize, otherValueSize);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        var expectedSize = Math.max(entitySize - valueSize, 0L);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValueList().isEmpty())
                .count()).isEqualTo(expectedSize);
        assertThat(solution.getOtherEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null))
                .isEmpty();
        for (var entity : solution.getOtherEntityList()) {
            // The strength comparator will cause the basic variables to differ during the CH phase,
            // and LS will find no improvement
            assertThat(entity.getBasicValue()).isNotSameAs(entity.getSecondBasicValue());
        }
    }

    @Test
    void solveMixedModelCustomMove() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))),
                        new LocalSearchPhaseConfig()
                                .withMoveSelectorConfig(new MoveIteratorFactoryConfig()
                                        .withMoveIteratorFactoryClass(MixedCustomMoveIteratorFactory.class))
                                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16)))
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);

        // Check the solution
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null || e.getValueList().isEmpty()))
                .isEmpty();
    }

    @Test
    void solveMixedModelCustomPhase() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))),
                        new CustomPhaseConfig()
                                .withCustomPhaseCommands(new MixedCustomPhaseCommand())
                                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16)))
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);

        // Check the solution
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null || e.getValueList().isEmpty()))
                .isEmpty();
    }

    private static List<Pair<EntitySorterManner, ValueSorterManner>> getSortMannerList() {
        var sortMannerList = new ArrayList<Pair<EntitySorterManner, ValueSorterManner>>();
        for (var valueSortManner : ValueSorterManner.values()) {
            sortMannerList.add(new Pair<>(EntitySorterManner.DESCENDING, valueSortManner));
            sortMannerList.add(new Pair<>(EntitySorterManner.DESCENDING_IF_AVAILABLE, valueSortManner));
        }
        return sortMannerList;
    }

    @ParameterizedTest
    @MethodSource("getSortMannerList")
    void solveMixedModelWithSortManner(Pair<EntitySorterManner, ValueSorterManner> sorterManner) {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))),
                        new LocalSearchPhaseConfig()
                                .withMoveSelectorConfig(
                                        new ChangeMoveSelectorConfig()
                                                .withEntitySelectorConfig(new EntitySelectorConfig()
                                                        .withCacheType(SelectionCacheType.PHASE)
                                                        .withSelectionOrder(SelectionOrder.SORTED)
                                                        .withSorterManner(sorterManner.key()))
                                                .withValueSelectorConfig(
                                                        new ValueSelectorConfig()
                                                                .withVariableName("basicValue")
                                                                .withCacheType(SelectionCacheType.PHASE)
                                                                .withSelectionOrder(SelectionOrder.SORTED)
                                                                .withSorterManner(sorterManner.value())))
                                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16)))
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null || e.getValueList().isEmpty()))
                .isEmpty();
    }

    @Test
    void solveMixedModelWithMultipleProviders() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedMultipleProviderSolution.class, TestdataMixedMultipleProviderEntity.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16))
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = TestdataMixedMultipleProviderSolution.generateUninitializedSolution(3, 3, 3);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution).isNotNull();
    }

    @Test
    void solveWithMultipleSorterManners() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataComparatorSortableSolution.class, TestdataComparatorSortableEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("value"))),
                        new LocalSearchPhaseConfig()
                                .withMoveSelectorConfig(
                                        new UnionMoveSelectorConfig()
                                                .withMoveSelectors(
                                                        // Two moves, one asc and another desc
                                                        new ChangeMoveSelectorConfig()
                                                                .withEntitySelectorConfig(new EntitySelectorConfig())
                                                                .withValueSelectorConfig(
                                                                        new ValueSelectorConfig()
                                                                                .withVariableName("value")
                                                                                .withCacheType(SelectionCacheType.PHASE)
                                                                                .withSelectionOrder(SelectionOrder.SORTED)
                                                                                .withSorterManner(
                                                                                        ValueSorterManner.ASCENDING)),
                                                        new ChangeMoveSelectorConfig()
                                                                .withEntitySelectorConfig(new EntitySelectorConfig())
                                                                .withValueSelectorConfig(
                                                                        new ValueSelectorConfig()
                                                                                .withVariableName("value")
                                                                                .withCacheType(SelectionCacheType.PHASE)
                                                                                .withSelectionOrder(SelectionOrder.SORTED)
                                                                                .withSorterManner(
                                                                                        ValueSorterManner.DESCENDING))))
                                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(10L)))
                .withEasyScoreCalculatorClass(OneValuePerEntityComparatorEasyScoreCalculator.class);

        var problem = TestdataComparatorSortableSolution.generateSolution(5, 5, true);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution).isNotNull();
    }

    @Test
    void solvePinnedMixedModel() {
        // We don't enable the LS because we want to ensure the pinned entity remains unchanged
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))))
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(3, 2, 2);
        // Pin the first entity; its basic variables do not allow unassigned values, so they must be assigned
        var pinnedEntity = problem.getEntityList().getFirst();
        pinnedEntity.setPinned(true);
        pinnedEntity.setPinnedIndex(0);
        pinnedEntity.setBasicValue(problem.getOtherValueList().get(1));
        pinnedEntity.setSecondBasicValue(problem.getOtherValueList().get(1));
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        // The first entity should remain unchanged
        var solvedPinnedEntity = solution.getEntityList().getFirst();
        assertThat(solvedPinnedEntity.getBasicValue().getCode()).isEqualTo("Generated Other Value 1");
        assertThat(solvedPinnedEntity.getSecondBasicValue().getCode()).isEqualTo("Generated Other Value 1");
        assertThat(solvedPinnedEntity.getValueList()).isEmpty();
    }

    @Test
    void solveUnassignedMixedModel() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataUnassignedMixedSolution.class, TestdataUnassignedMixedEntity.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16))
                .withEasyScoreCalculatorClass(TestdataUnassignedMixedEasyScoreCalculator.class);

        var problem = TestdataUnassignedMixedSolution.generateUninitializedSolution(2, 2, 2);
        // Block values and make the basic and list variables unassigned
        problem.getValueList().getFirst().setBlocked(true);
        problem.getValueList().get(1).setBlocked(true);
        problem.getOtherValueList().getFirst().setBlocked(true);
        problem.getOtherValueList().get(1).setBlocked(true);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null))
                .hasSize(2);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getSecondBasicValue() != null))
                .hasSize(2);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValueList().isEmpty()))
                .hasSize(2);
    }

    @Test
    void solvePinnedAndUnassignedMixedModel() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataUnassignedMixedSolution.class, TestdataUnassignedMixedEntity.class)
                .withPhaseList(Collections.emptyList())
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(16))
                .withEasyScoreCalculatorClass(TestdataUnassignedMixedEasyScoreCalculator.class);

        // Pin the entire first entity
        var problem = TestdataUnassignedMixedSolution.generateUninitializedSolution(2, 2, 2);
        problem.getEntityList().getFirst().setPinned(true);
        problem.getEntityList().getFirst().setBasicValue(problem.getOtherValueList().getFirst());
        problem.getEntityList().getFirst().setSecondBasicValue(problem.getOtherValueList().getFirst());
        problem.getEntityList().getFirst().setValueList(List.of(problem.getValueList().getFirst()));
        // Block values and make the basic and list variables unassigned
        problem.getValueList().getFirst().setBlocked(true);
        problem.getValueList().get(1).setBlocked(true);
        problem.getOtherValueList().getFirst().setBlocked(true);
        problem.getOtherValueList().get(1).setBlocked(true);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        // The first entity should remain unchanged
        assertThat(solution.getEntityList().getFirst().getBasicValue()).isNotNull();
        assertThat(solution.getEntityList().getFirst().getSecondBasicValue()).isNotNull();
        assertThat(solution.getEntityList().getFirst().getValueList()).hasSize(1);
        assertThat(solution.getEntityList().get(1).getBasicValue()).isNull();
        assertThat(solution.getEntityList().get(1).getSecondBasicValue()).isNotNull();
        assertThat(solution.getEntityList().get(1).getValueList()).isEmpty();

        // Pin partially the first entity list
        problem = TestdataUnassignedMixedSolution.generateUninitializedSolution(2, 4, 2);
        problem.getEntityList().getFirst().setPinnedIndex(2);
        problem.getEntityList().getFirst().setValueList(problem.getValueList().subList(1, 3));
        // Block values and make the basic variable unassigned
        problem.getOtherValueList().getFirst().setBlocked(true);
        problem.getOtherValueList().get(1).setBlocked(true);
        solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getEntityList().getFirst().getBasicValue()).isNull();
        assertThat(solution.getEntityList().getFirst().getSecondBasicValue()).isNotNull();
        // The pinning index fixed the values 1 and 2. The only remaining option is values are 0 and 3.
        // The score is bigger when the list size is 3
        assertThat(solution.getEntityList().getFirst().getValueList()).hasSize(3);
        assertThat(solution.getEntityList().getFirst().getValueList())
                .hasSameElementsAs(
                        List.of(problem.getValueList().get(1), problem.getValueList().get(2),
                                problem.getValueList().getFirst()));
        assertThat(solution.getEntityList().get(1).getBasicValue()).isNull();
        assertThat(solution.getEntityList().get(1).getSecondBasicValue()).isNotNull();
        assertThat(solution.getEntityList().get(1).getValueList()).hasSize(1);
        assertThat(solution.getEntityList().get(1).getValueList()).hasSameElementsAs(List.of(problem.getValueList().get(3)));
    }

    @Test
    void solveStaleBuiltinShadows() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataInverseRelationSolution.class, TestdataInverseRelationEntity.class, TestdataInverseRelationValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataInverseRelationConstraintProvider.class);

        var problem = new TestdataInverseRelationSolution();
        var e1 = new TestdataInverseRelationEntity("e1");
        var e2 = new TestdataInverseRelationEntity("e2");

        var v1 = new TestdataInverseRelationValue("v1");
        var v2 = new TestdataInverseRelationValue("v2");

        e1.setValue(v1);
        e2.setValue(v1);

        problem.setEntityList(List.of(e1, e2));
        problem.setValueList(List.of(v1, v2));

        var solution = PlannerTestUtils.solve(solverConfig, problem);

        assertThat(solution.getEntityList())
                .map(entity -> entity.getValue().getCode())
                .containsExactlyInAnyOrder("v1", "v2");

        assertThat(solution.getScore()).isEqualTo(SimpleScore.of(-2));
    }

    @Test
    @Timeout(60)
    void solveStaleDeclarativeShadows() {
        // Timeout is necessary since we use best score feasible as changes to random affect
        // the step count to get to a feasible solution, and if we somehow broke LS so it never
        // find a feasible solution, it would run forever otherwise.
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataConcurrentSolution.class, TestdataConcurrentEntity.class, TestdataConcurrentValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataConcurrentConstraintProvider.class)
                .withPhases(new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig()
                        .withBestScoreFeasible(true)));

        var e1 = new TestdataConcurrentEntity("e1");
        var e2 = new TestdataConcurrentEntity("e2");

        var a1 = new TestdataConcurrentValue("a1");
        var a2 = new TestdataConcurrentValue("a2");
        var b1 = new TestdataConcurrentValue("b1");
        var b2 = new TestdataConcurrentValue("b2");

        a1.setConcurrentValueGroup(List.of(a1, a2));
        a2.setConcurrentValueGroup(List.of(a1, a2));

        b1.setConcurrentValueGroup(List.of(b1, b2));
        b2.setConcurrentValueGroup(List.of(b1, b2));

        e1.setValues(List.of(a1, b1));
        e2.setValues(List.of(b2, a2));

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        var problem = new TestdataConcurrentSolution();

        problem.setEntities(entities);
        problem.setValues(values);

        var solution = PlannerTestUtils.solve(solverConfig, problem);

        assertThat(solution.getEntities().getFirst().getValues()).map(TestdataConcurrentValue::getId).containsExactly("b1",
                "a1");
        assertThat(solution.getEntities().get(1).getValues()).map(TestdataConcurrentValue::getId).containsExactly("b2", "a2");

        assertThat(solution.getScore()).isEqualTo(HardSoftScore.of(0, -240));
    }

    @Test
    void solveWhenIgnoringInconsistentSolutionsUnassignsIfInitialSolutionInconsistent() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataDependencyNoInconsistentFieldSolution.class, TestdataDependencyNoInconsistentFieldEntity.class,
                TestdataDependencyNoInconsistentFieldValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(command -> {
                        }));

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var e2 = new TestdataDependencyNoInconsistentFieldEntity("b");

        var a1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var a2 = new TestdataDependencyNoInconsistentFieldValue("a2");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");

        a2.setDependencies(List.of(a1));
        b2.setDependencies(List.of(b1));

        e1.setValues(List.of(b2, b1));
        e2.setValues(List.of(a1, a2));

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        var problem = new TestdataDependencyNoInconsistentFieldSolution();

        problem.setEntities(entities);
        problem.setValues(values);

        var solution = PlannerTestUtils.solve(solverConfig, problem, false);
        assertThat(solution.getEntities().getFirst().getValues()).isEmpty();
        assertThat(solution.getEntities().getLast().getValues()).hasSize(2);

        var sE2 = solution.getEntities().getLast();

        var sA1 = solution.getValues().get(0);
        var sA2 = solution.getValues().get(1);
        var sB1 = solution.getValues().get(2);
        var sB2 = solution.getValues().get(3);

        assertThat(sA1.getEntity()).isEqualTo(sE2);
        assertThat(sA1.getPreviousValue()).isNull();

        assertThat(sA2.getEntity()).isEqualTo(sE2);
        assertThat(sA2.getPreviousValue()).isEqualTo(sA1);

        assertThat(sB1.getEntity()).isNull();
        assertThat(sB1.getPreviousValue()).isNull();

        assertThat(sB2.getEntity()).isNull();
        assertThat(sB2.getPreviousValue()).isNull();
    }

    @Test
    void solveWhenIgnoringInconsistentSolutionsThrowsIfInconsistentEntityPinned() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataDependencyNoInconsistentFieldSolution.class, TestdataDependencyNoInconsistentFieldEntity.class,
                TestdataDependencyNoInconsistentFieldValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class);

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var e2 = new TestdataDependencyNoInconsistentFieldEntity("b");

        var a1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var a2 = new TestdataDependencyNoInconsistentFieldValue("a2");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");

        a2.setDependencies(List.of(a1));
        b2.setDependencies(List.of(b1));

        e1.setValues(List.of(b2, b1));
        e2.setValues(List.of(a2, a1));

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        e1.setPinnedToIndex(1);

        var problem = new TestdataDependencyNoInconsistentFieldSolution();

        problem.setEntities(entities);
        problem.setValues(values);

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("Entity", "b2", "while involved in a dependency loop");
    }

    @Test
    void solveCustomPhaseReturnsStructurallyFlawed() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataDependencyNoInconsistentFieldSolution.class, TestdataDependencyNoInconsistentFieldEntity.class,
                TestdataDependencyNoInconsistentFieldValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class)
                .withPhases(new CustomPhaseConfig()
                        .withCustomPhaseCommands(command -> {
                            var solution = (TestdataDependencyNoInconsistentFieldSolution) command.getWorkingSolution();
                            var sE1 = solution.getEntities().getFirst();
                            var sB1 = solution.getValues().get(2);
                            var sB2 = solution.getValues().get(3);
                            var metaModel = command.getSolutionMetaModel()
                                    .genuineEntity(TestdataDependencyNoInconsistentFieldEntity.class)
                                    .listVariable("values", TestdataDependencyNoInconsistentFieldValue.class);
                            command.execute(Moves.compose(
                                    Moves.assign(metaModel, sB2, sE1, 0),
                                    Moves.assign(metaModel, sB1, sE1, 1)));
                        }));

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var e2 = new TestdataDependencyNoInconsistentFieldEntity("b");

        var a1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var a2 = new TestdataDependencyNoInconsistentFieldValue("a2");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");

        a2.setDependencies(List.of(a1));
        b2.setDependencies(List.of(b1));

        e1.setValues(List.of(b2, b1));
        e2.setValues(List.of(a1, a2));

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        var problem = new TestdataDependencyNoInconsistentFieldSolution();

        problem.setEntities(entities);
        problem.setValues(values);

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContainingAll("The move ", "caused the solution to become structurally flawed.");
    }

    @Test
    void solveIgnoreInconsistent() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataDependencyNoInconsistentFieldSolution.class, TestdataDependencyNoInconsistentFieldEntity.class,
                TestdataDependencyNoInconsistentFieldValue.class)
                .withEasyScoreCalculatorClass(null)
                .withConstraintProviderClass(TestdataDependencyNoInconsistentFieldConstraintProvider.class);

        var e1 = new TestdataDependencyNoInconsistentFieldEntity("a");
        var e2 = new TestdataDependencyNoInconsistentFieldEntity("b");

        var a1 = new TestdataDependencyNoInconsistentFieldValue("a1");
        var a2 = new TestdataDependencyNoInconsistentFieldValue("a2");
        var b1 = new TestdataDependencyNoInconsistentFieldValue("b1");
        var b2 = new TestdataDependencyNoInconsistentFieldValue("b2");

        a2.setDependencies(List.of(a1));
        b2.setDependencies(List.of(b1));

        var entities = List.of(e1, e2);
        var values = List.of(a1, a2, b1, b2);

        var problem = new TestdataDependencyNoInconsistentFieldSolution();

        problem.setEntities(entities);
        problem.setValues(values);

        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getScore()).isEqualTo(HardSoftScore.of(0L, -360L));
        var solutionValues = solution.getValues();
        var solutionA1 = solutionValues.get(0);
        var solutionA2 = solutionValues.get(1);
        var solutionB1 = solutionValues.get(2);
        var solutionB2 = solutionValues.get(3);

        assertThat(solutionA2.getStartTime()).isAfterOrEqualTo(solutionA1.getEndTime());
        assertThat(solutionB2.getStartTime()).isAfterOrEqualTo(solutionB1.getEndTime());
    }

    private static List<MoveSelectorConfig<?>> generateMovesForMixedModel() {
        // Local Search
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig());
        // Pillar change - basic
        var pillarChangeMoveSelectorConfig = new PillarChangeMoveSelectorConfig();
        var pillarChangeEntitySelectorConfig =
                new EntitySelectorConfig().withEntityClass(TestdataMixedEntity.class);
        var pillarChangeValueSelectorConfig = new ValueSelectorConfig().withVariableName("basicValue");
        pillarChangeMoveSelectorConfig
                .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig))
                .withValueSelectorConfig(pillarChangeValueSelectorConfig);
        allMoveSelectionConfigList.add(pillarChangeMoveSelectorConfig);
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig().withPillarSelectorConfig(
                new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig)));
        // R&R - basic
        allMoveSelectionConfigList.add(new RuinRecreateMoveSelectorConfig().withVariableName("basicValue"));
        // Change - list
        allMoveSelectionConfigList.add(new ListChangeMoveSelectorConfig());
        // Swap - list
        allMoveSelectionConfigList.add(new ListSwapMoveSelectorConfig());
        // Sublist change - list
        allMoveSelectionConfigList.add(new SubListChangeMoveSelectorConfig());
        // Sublist swap - list
        allMoveSelectionConfigList.add(new SubListSwapMoveSelectorConfig().withSubListSelectorConfig(
                new SubListSelectorConfig().withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))));
        // KOpt - list
        allMoveSelectionConfigList.add(new KOptListMoveSelectorConfig());
        // R&R - list
        allMoveSelectionConfigList.add(new ListRuinRecreateMoveSelectorConfig());
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForMixedModel")
    void solveMoveConfigMixedModel(MoveSelectorConfig<?> moveSelectionConfig) {
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig()),
                        new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                                .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList"))),
                        localSearchConfig)
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);

        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null || e.getValueList().isEmpty()))
                .isEmpty();
    }

    private static List<MoveSelectorConfig<?>> generateMovesForMultiEntityMixedModel() {
        // Local Search
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig());
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig());
        // Pillar change - basic
        var pillarChangeMoveSelectorConfig = new PillarChangeMoveSelectorConfig();
        var pillarChangeEntitySelectorConfig =
                new EntitySelectorConfig().withEntityClass(TestdataMixedMultiEntitySecondEntity.class);
        var pillarChangeValueSelectorConfig = new ValueSelectorConfig().withVariableName("basicValue");
        pillarChangeMoveSelectorConfig
                .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig))
                .withValueSelectorConfig(pillarChangeValueSelectorConfig);
        allMoveSelectionConfigList.add(pillarChangeMoveSelectorConfig);
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig().withPillarSelectorConfig(
                new PillarSelectorConfig().withEntitySelectorConfig(pillarChangeEntitySelectorConfig)));
        // R&R - basic
        allMoveSelectionConfigList.add(new RuinRecreateMoveSelectorConfig()
                .withEntitySelectorConfig(
                        new EntitySelectorConfig().withEntityClass(TestdataMixedMultiEntitySecondEntity.class))
                .withVariableName("basicValue"));
        // Change - list
        allMoveSelectionConfigList.add(new ListChangeMoveSelectorConfig());
        // Swap - list
        allMoveSelectionConfigList.add(new ListSwapMoveSelectorConfig());
        // Sublist change - list
        allMoveSelectionConfigList.add(new SubListChangeMoveSelectorConfig());
        // Sublist swap - list
        allMoveSelectionConfigList.add(new SubListSwapMoveSelectorConfig());
        // KOpt - list
        allMoveSelectionConfigList.add(new KOptListMoveSelectorConfig());
        // R&R - list
        allMoveSelectionConfigList.add(new ListRuinRecreateMoveSelectorConfig());
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForMultiEntityMixedModel")
    void solveMultiEntityMoveConfigMixedModel(MoveSelectorConfig<?> moveSelectionConfig) {
        // Construction Heuristic
        var constructionHeuristicValuePlacer =
                new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedValuePlacerConfig()
                        .withEntityClass(TestdataMixedMultiEntityFirstEntity.class)
                        .withValueSelectorConfig(new ValueSelectorConfig().withVariableName("valueList")));
        var constructionHeuristicEntityPlacer =
                new ConstructionHeuristicPhaseConfig().withEntityPlacerConfig(new QueuedEntityPlacerConfig());
        // Local search
        var localSearchConfig =
                new LocalSearchPhaseConfig()
                        .withMoveSelectorConfig(moveSelectionConfig)
                        .withTerminationConfig(new TerminationConfig().withMoveCountLimit(40L));
        // Solver Config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedMultiEntitySolution.class, TestdataMixedMultiEntityFirstEntity.class,
                TestdataMixedMultiEntitySecondEntity.class)
                .withPhases(constructionHeuristicValuePlacer, constructionHeuristicEntityPlacer, localSearchConfig)
                .withEasyScoreCalculatorClass(TestdataMixedEntityEasyScoreCalculator.class);

        var problem = TestdataMixedMultiEntitySolution.generateUninitializedSolution(3, 2, 2);
        var solution = PlannerTestUtils.solve(solverConfig, problem);
        // Three planning entities and two planning values. One entity will remain unscheduled.
        assertThat(solution.getEntityList().stream()
                .filter(e -> e.getValueList().isEmpty())
                .count()).isEqualTo(1);
        assertThat(solution.getOtherEntityList().stream()
                .filter(e -> e.getBasicValue() == null || e.getSecondBasicValue() == null))
                .isEmpty();
        for (var entity : solution.getOtherEntityList()) {
            // The strength comparator will cause the basic variables to differ during the CH phase,
            // and LS will find no improvement
            assertThat(entity.getBasicValue()).isNotSameAs(entity.getSecondBasicValue());
        }
    }

    private static List<MoveSelectorConfig<?>> generateMovesForBasicVar() {
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Shared entity selector config
        var entitySelectorConfig = new EntitySelectorConfig()
                .withEntityClass(TestdataAllowsUnassignedEntityProvidingEntity.class);
        // Change - basic
        allMoveSelectionConfigList.add(new ChangeMoveSelectorConfig().withEntitySelectorConfig(entitySelectorConfig));
        // Swap - basic
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig().withEntitySelectorConfig(entitySelectorConfig));
        // Swap - basic - original sort order
        allMoveSelectionConfigList.add(new SwapMoveSelectorConfig()
                .withSelectionOrder(SelectionOrder.ORIGINAL)
                .withEntitySelectorConfig(entitySelectorConfig));
        // Pillar change - basic
        var pillarChangeMoveSelectorConfig = new PillarChangeMoveSelectorConfig();
        var pillarChangeValueSelectorConfig = new ValueSelectorConfig().withVariableName("value");
        pillarChangeMoveSelectorConfig
                .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(entitySelectorConfig))
                .withValueSelectorConfig(pillarChangeValueSelectorConfig);
        allMoveSelectionConfigList.add(pillarChangeMoveSelectorConfig);
        // Pilar swap - basic
        allMoveSelectionConfigList.add(new PillarSwapMoveSelectorConfig().withPillarSelectorConfig(
                new PillarSelectorConfig().withEntitySelectorConfig(entitySelectorConfig)));
        // R&R - basic
        allMoveSelectionConfigList.add(new RuinRecreateMoveSelectorConfig().withEntitySelectorConfig(entitySelectorConfig));
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForBasicVar")
    void solveBasicVarEntityRangeModelSingleLocalSearch(MoveSelectorConfig<?> moveSelectionConfig) {
        solveBasicVarEntityRangeModel(moveSelectionConfig, false);
    }

    @ParameterizedTest
    @MethodSource("generateMovesForBasicVar")
    void solveBasicVarEntityRangeModelMultipleLocalSearch(MoveSelectorConfig<?> moveSelectionConfig) {
        solveBasicVarEntityRangeModel(moveSelectionConfig, true);
    }

    private void solveBasicVarEntityRangeModel(MoveSelectorConfig<?> moveSelectionConfig, boolean multipleLocalSearch) {
        // Local search
        var localSearchConfig = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectionConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));

        // Local search 2
        var localSearchConfig2 = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectionConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataAllowsUnassignedEntityProvidingSolution.class,
                        TestdataAllowsUnassignedEntityProvidingEntity.class)
                .withEasyScoreCalculatorClass(TestdataAllowsUnassignedEntityProvidingScoreCalculator.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig);

        if (multipleLocalSearch) {
            solverConfig.withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig, localSearchConfig2);
        }

        var value1 = new TestdataValue("v1");
        var value2 = new TestdataValue("v2");
        var value3 = new TestdataValue("v3");
        var value4 = new TestdataValue("v4");
        var value5 = new TestdataValue("v5");
        var entity1 = new TestdataAllowsUnassignedEntityProvidingEntity("e1", List.of(value1, value2, value3));
        var entity2 = new TestdataAllowsUnassignedEntityProvidingEntity("e2", List.of(value1, value2, value5));
        var entity3 = new TestdataAllowsUnassignedEntityProvidingEntity("e3", List.of(value4, value5));

        var solution = new TestdataAllowsUnassignedEntityProvidingSolution();
        solution.setEntityList(List.of(entity1, entity2, entity3));

        var bestSolution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(bestSolution).isNotNull();

        var bestEntity1 = bestSolution.getEntityList().getFirst();
        assertThat(bestEntity1.getValue()).isNotIn(value4, value5);
        var bestEntity2 = bestSolution.getEntityList().get(1);
        assertThat(bestEntity2.getValue()).isNotIn(value3, value4);
        var bestEntity3 = bestSolution.getEntityList().get(2);
        assertThat(bestEntity3.getValue()).isNotIn(value1, value2, value3);
    }

    @Test
    void solveMultiEntityEntityRangeModelWithDefaultMoves() {
        solveMultiEntityEntityRangeModel(null);
    }

    @Test
    void solveMultiEntityEntityRangeModelWithSwapOnEntityRangeVariable() {
        solveMultiEntityEntityRangeModel(new SwapMoveSelectorConfig()
                .withEntitySelectorConfig(
                        new EntitySelectorConfig().withEntityClass(TestdataMultiEntityEntityProvidingEntity.class))
                .withVariableNameIncludes("value"));
    }

    @Test
    void solveMultiEntityEntityRangeModelWithSwapOnSolutionRangeVariable() {
        solveMultiEntityEntityRangeModel(new SwapMoveSelectorConfig()
                .withEntitySelectorConfig(
                        new EntitySelectorConfig().withEntityClass(TestdataMultiEntitySolutionRangeEntity.class))
                .withVariableNameIncludes("solutionValue"));
    }

    private void solveMultiEntityEntityRangeModel(MoveSelectorConfig<?> moveSelectorConfig) {
        // A null move selector config means the default moves are used
        var localSearchConfig = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectorConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataMultiEntityEntityProvidingSolution.class,
                        TestdataMultiEntityEntityProvidingEntity.class, TestdataMultiEntitySolutionRangeEntity.class)
                .withEasyScoreCalculatorClass(TestdataMultiEntityEntityProvidingScoreCalculator.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                // The default CH cannot deduce the entity class when multiple entities define basic variables,
                // so the problem starts initialized and only the local search phase runs
                .withPhases(localSearchConfig);

        var bestSolution = PlannerTestUtils.solve(solverConfig, generateMultiEntityEntityRangeProblem(), true);
        // Each test reaches the best score only with its own swap
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(3));
        assertThat(bestSolution.getEntityProvidingEntityList())
                .allSatisfy(entity -> assertThat(entity.getValueRange()).contains(entity.getValue()));
    }

    private static TestdataMultiEntityEntityProvidingSolution generateMultiEntityEntityRangeProblem() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        // The pairs (a, x), (b, y) and (c, z) score 1 when their values match, so the problem starts with a score of 1.
        // Swapping a and b, or x and y, scores 3.
        // Swapping a and c is not possible, because v3 is outside the range of a and v1 is outside the range of c.
        var a = new TestdataMultiEntityEntityProvidingEntity("a", List.of(v1, v2), v1);
        var b = new TestdataMultiEntityEntityProvidingEntity("b", List.of(v1, v2), v2);
        var c = new TestdataMultiEntityEntityProvidingEntity("c", List.of(v3), v3);
        var x = new TestdataMultiEntitySolutionRangeEntity("x", v2);
        var y = new TestdataMultiEntitySolutionRangeEntity("y", v1);
        var z = new TestdataMultiEntitySolutionRangeEntity("z", v3);
        var problem = new TestdataMultiEntityEntityProvidingSolution("s1");
        problem.setValueList(List.of(v1, v2, v3));
        problem.setEntityProvidingEntityList(List.of(a, b, c));
        problem.setSolutionRangeEntityList(List.of(x, y, z));
        return problem;
    }

    @Test
    void solveMultiVarEntityRangeModelWithDefaultMoves() {
        // The change moves can assign each solutionValue to the entity value, which scores 3
        var bestSolution = solveMultiVarEntityRangeModel(null, generateMultiVarEntityRangeProblem());
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(3));
        assertThat(bestSolution.getEntityList())
                .allSatisfy(entity -> {
                    assertThat(entity.getValueRange()).contains(entity.getValue());
                    if (entity.getSecondValue() != null) {
                        assertThat(entity.getSecondValueRange()).contains(entity.getSecondValue());
                    }
                });
    }

    @Test
    void solveMultiVarEntityRangeModelWithSwapOnSolutionRangeVariable() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        // The entity value ranges are disjoint,
        // so the entity value range filtering would never select e1 and e2 for the same swap.
        // Only the solution-range variable is swapped, so the filtering must be disabled to reach the optimal solution.
        var e1 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e1", List.of(v1), v1, List.of(v1), v1, v2);
        var e2 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e2", List.of(v2), v2, List.of(v2), v2, v1);
        var problem = new TestdataAllowsUnassignedMultiVarEntityProvidingSolution("s1", List.of(v1, v2));
        problem.setEntityList(List.of(e1, e2));

        var bestSolution = solveMultiVarEntityRangeModel(
                new SwapMoveSelectorConfig().withVariableNameIncludes("solutionValue"), problem);
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(2));
        assertThat(bestSolution.getEntityList())
                .map(TestdataAllowsUnassignedMultiVarEntityProvidingEntity::getSolutionValue)
                .containsExactly(v1, v2);
    }

    @Test
    void solveMultiVarEntityRangeModelWithSwapOnEntityRangeVariable() {
        // Within the entity value ranges, the best is swapping e1 and e2, which scores 1
        var bestSolution = solveMultiVarEntityRangeModel(new SwapMoveSelectorConfig().withVariableNameIncludes("value"),
                generateMultiVarEntityRangeProblem());
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(1));
        assertThat(bestSolution.getEntityList())
                .allSatisfy(entity -> assertThat(entity.getValueRange()).contains(entity.getValue()));
    }

    private static TestdataAllowsUnassignedMultiVarEntityProvidingSolution generateMultiVarEntityRangeProblem() {
        var v1 = new TestdataValue("v1");
        var v2 = new TestdataValue("v2");
        var v3 = new TestdataValue("v3");
        var secondValueList = List.of(v1, v2, v3);
        // Rotating the values to e1(v3), e2(v1) and e3(v2) scores 3, but v3 is outside the ranges of e1 and e2
        var e1 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e1", List.of(v1, v2), v1, secondValueList, v1,
                v3);
        var e2 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e2", List.of(v1, v2), v2, secondValueList, v1,
                v1);
        var e3 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e3", List.of(v3), v3, secondValueList, v1,
                v2);
        var problem = new TestdataAllowsUnassignedMultiVarEntityProvidingSolution("s1", List.of(v1, v2, v3));
        problem.setEntityList(List.of(e1, e2, e3));
        return problem;
    }

    private static TestdataAllowsUnassignedMultiVarEntityProvidingSolution solveMultiVarEntityRangeModel(
            MoveSelectorConfig<?> moveSelectorConfig, TestdataAllowsUnassignedMultiVarEntityProvidingSolution problem) {
        // A null move selector config means the default moves are used
        var localSearchConfig = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectorConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));
        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataAllowsUnassignedMultiVarEntityProvidingSolution.class,
                        TestdataAllowsUnassignedMultiVarEntityProvidingEntity.class)
                .withEasyScoreCalculatorClass(TestdataAllowsUnassignedMultiVarEntityProvidingScoreCalculator.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                // The problem starts initialized, so only the local search phase runs
                .withPhases(localSearchConfig);
        return PlannerTestUtils.solve(solverConfig, problem, true);
    }

    private static List<MoveSelectorConfig<?>> generateMovesForListVarEntityRangeModel() {
        // Local Search
        var allMoveSelectionConfigList = new ArrayList<MoveSelectorConfig<?>>();
        // Shared value selector config
        var valueSelectorConfig = new ValueSelectorConfig()
                .withVariableName("valueList");
        // Change - list
        allMoveSelectionConfigList.add(new ListChangeMoveSelectorConfig().withValueSelectorConfig(valueSelectorConfig));
        // Change - list - original sort order
        allMoveSelectionConfigList.add(
                new ListChangeMoveSelectorConfig().withValueSelectorConfig(valueSelectorConfig)
                        .withSelectionOrder(SelectionOrder.ORIGINAL)
                        .withDestinationSelectorConfig(new DestinationSelectorConfig()
                                .withEntitySelectorConfig(
                                        new EntitySelectorConfig().withSelectionOrder(SelectionOrder.ORIGINAL))
                                .withValueSelectorConfig(
                                        new ValueSelectorConfig().withSelectionOrder(SelectionOrder.ORIGINAL))));
        // Swap - list
        allMoveSelectionConfigList.add(new ListSwapMoveSelectorConfig().withValueSelectorConfig(valueSelectorConfig));
        // Swap - list - original sort order
        allMoveSelectionConfigList.add(new ListSwapMoveSelectorConfig().withSelectionOrder(SelectionOrder.ORIGINAL)
                .withValueSelectorConfig(valueSelectorConfig.copyConfig().withSelectionOrder(SelectionOrder.ORIGINAL)));
        // Sublist change - list
        allMoveSelectionConfigList.add(new SubListChangeMoveSelectorConfig()
                .withSubListSelectorConfig(new SubListSelectorConfig().withValueSelectorConfig(valueSelectorConfig)));
        // Sublist swap - list
        allMoveSelectionConfigList.add(new SubListSwapMoveSelectorConfig()
                .withSubListSelectorConfig(new SubListSelectorConfig().withValueSelectorConfig(valueSelectorConfig)));
        // KOpt - list
        allMoveSelectionConfigList.add(new KOptListMoveSelectorConfig().withValueSelectorConfig(valueSelectorConfig));
        // R&R - list
        allMoveSelectionConfigList.add(new ListRuinRecreateMoveSelectorConfig());
        // Union of all moves
        allMoveSelectionConfigList.add(new UnionMoveSelectorConfig(List.copyOf(allMoveSelectionConfigList)));
        return allMoveSelectionConfigList;
    }

    @ParameterizedTest
    @MethodSource("generateMovesForListVarEntityRangeModel")
    void solveListVarEntityRangeModelSingleLocalSearch(MoveSelectorConfig<?> moveSelectionConfig) {
        solveListVarEntityRangeModel(moveSelectionConfig, false);
    }

    @ParameterizedTest
    @MethodSource("generateMovesForListVarEntityRangeModel")
    void solveListVarEntityRangeModelMultipleLocalSearch(MoveSelectorConfig<?> moveSelectionConfig) {
        solveListVarEntityRangeModel(moveSelectionConfig, true);
    }

    private void solveListVarEntityRangeModel(MoveSelectorConfig<?> moveSelectionConfig, boolean multipleLocalSearch) {
        // Local search
        var localSearchConfig = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectionConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));

        // Local search 2
        var localSearchConfig2 = new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectionConfig)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(1000L));

        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataListUnassignedEntityProvidingSolution.class,
                        TestdataListUnassignedEntityProvidingEntity.class)
                .withEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT)
                .withEasyScoreCalculatorClass(TestdataListUnassignedEntityProvidingScoreCalculator.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig);

        if (multipleLocalSearch) {
            solverConfig.withPhases(new ConstructionHeuristicPhaseConfig(), localSearchConfig, localSearchConfig2);
        }

        var value1 = new TestdataValue("v1");
        var value2 = new TestdataValue("v2");
        var value3 = new TestdataValue("v3");
        var value4 = new TestdataValue("v4");
        var value5 = new TestdataValue("v5");
        var entity1 = new TestdataListUnassignedEntityProvidingEntity("e1", List.of(value1, value2));
        var entity2 = new TestdataListUnassignedEntityProvidingEntity("e2", List.of(value2, value3));
        var entity3 = new TestdataListUnassignedEntityProvidingEntity("e3", List.of(value4, value5));

        var solution = new TestdataListUnassignedEntityProvidingSolution();
        solution.setEntityList(List.of(entity1, entity2, entity3));

        var bestSolution = PlannerTestUtils.solve(solverConfig, solution, true);
        assertThat(bestSolution).isNotNull();

        var bestEntity1 = bestSolution.getEntityList().getFirst();
        assertThat(bestEntity1.getValueList()).hasSizeGreaterThan(0);
        assertThat(bestEntity1.getValueList()).doesNotContain(value3, value4, value5);
        var bestEntity2 = bestSolution.getEntityList().get(1);
        assertThat(bestEntity2.getValueList()).hasSizeGreaterThan(0);
        assertThat(bestEntity2.getValueList()).doesNotContain(value1, value4, value5);
        var bestEntity3 = bestSolution.getEntityList().get(2);
        assertThat(bestEntity3.getValueList()).hasSizeGreaterThan(0);
        assertThat(bestEntity3.getValueList()).doesNotContain(value1, value2, value3);
    }

    @Test
    void solveCustomClassLoader() {
        // Spring DevTools redefine existing classes, with their updated definitions replacing
        // existing instances, and their updated definition are only available from the Thread's Context ClassLoader.
        // This test verify the Context ClassLoader definition is used instead of the one from the parent ClassLoader.
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSeparateClassLoaderDomain.getTestdataSolutionClass(),
                TestdataSeparateClassLoaderDomain.getTestdataEntityClass());
        var originalClassLoader = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(TestdataSeparateClassLoaderDomain.getClassLoader());
            var solution = TestdataSeparateClassLoaderDomain.generateSolution();

            solution = PlannerTestUtils.solveAssertingEvents(solverConfig, solution,
                    BestScoreChangedEvent.constructionHeuristic(SimpleScore.ZERO, 0));
            assertThat(solution).isNotNull();
        } finally {
            Thread.currentThread().setContextClassLoader(originalClassLoader);
        }
    }

    @Test
    void solveListVarEntityRangeModelWithTreeSet() {
        var solverConfig = new SolverConfig()
                .withSolutionClass(TestdataListUnassignedEntityProvidingSortedSetSolution.class)
                .withEntityClasses(TestdataListUnassignedEntityProvidingSortedSetEntity.class)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class)
                .withTerminationConfig(new TerminationConfig().withMoveCountLimit(10L));

        var problem = TestdataListUnassignedEntityProvidingSortedSetSolution.generateSolution();

        problem = PlannerTestUtils.solve(solverConfig, problem, true);
        assertThat(problem).isNotNull();
    }

    @Test
    void failRuinRecreateWithMultiVar() {
        // Solver config
        var localSearchConfig = new LocalSearchPhaseConfig().withMoveSelectorConfig(new RuinRecreateMoveSelectorConfig());
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(localSearchConfig)
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);
        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining("The entity class")
                .hasMessageContaining("TestdataMixedEntity")
                .hasMessageContaining("contains several variables")
                .hasMessageContaining("it cannot be deduced automatically.")
                .hasMessageContaining("Maybe set the property variableName");
    }

    @Test
    void failRuinRecreateWithBadVar() {
        // Solver config
        var moveSelectionConfig = new RuinRecreateMoveSelectorConfig()
                .withVariableName("badVariable");
        var localSearchConfig = new LocalSearchPhaseConfig().withMoveSelectorConfig(moveSelectionConfig);
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedSolution.class, TestdataMixedEntity.class, TestdataMixedValue.class,
                TestdataMixedOtherValue.class)
                .withPhases(localSearchConfig)
                .withEasyScoreCalculatorClass(TestdataMixedEasyScoreCalculator.class);
        var problem = TestdataMixedSolution.generateUninitializedSolution(2, 2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining("The entity class")
                .hasMessageContaining("TestdataMixedEntity")
                .hasMessageContaining("has no variable named badVariable");
    }

    @Test
    void failRuinRecreateWithMultiEntityMultiVar() {
        // Solver config
        var localSearchConfig = new LocalSearchPhaseConfig().withMoveSelectorConfig(new RuinRecreateMoveSelectorConfig());
        var solverConfig = PlannerTestUtils
                .buildSolverConfig(TestdataMixedMultiEntitySolution.class, TestdataMixedMultiEntityFirstEntity.class,
                        TestdataMixedMultiEntitySecondEntity.class)
                .withPhases(localSearchConfig)
                .withEasyScoreCalculatorClass(TestdataMixedEntityEasyScoreCalculator.class);
        var problem = TestdataMixedMultiEntitySolution.generateUninitializedSolution(2, 2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining("has no entityClass configured and because there are multiple in the entityClassSet")
                .hasMessageContaining("it cannot be deduced automatically");
    }

    @Test
    void failBasicVariableInvalidValueRange() {
        // Solver config
        var solverConfig =
                PlannerTestUtils.buildSolverConfig(TestdataEntityProvidingSolution.class, TestdataEntityProvidingEntity.class)
                        .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = new TestdataEntityProvidingSolution();
        var v1 = new TestdataValue("1");
        var v2 = new TestdataValue("2");
        var v3 = new TestdataValue("3");
        // The entity has an assigned value v3 that is not included in the entity value ranges
        var e1 = new TestdataEntityProvidingEntity("e1", List.of(v1, v2), v3);
        var e2 = new TestdataEntityProvidingEntity("e2", List.of(v1, v2), v1);
        problem.setEntityList(new ArrayList<>(Arrays.asList(e1, e2)));

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (3) from the planning variable (value) has been assigned to the entity (e1), but it is outside of the related value range [1-2]");
    }

    @Test
    void failMultipleBasicVariableInvalidValueRange() {
        // Solver config
        var solverConfig =
                PlannerTestUtils
                        .buildSolverConfig(TestdataAllowsUnassignedMultiVarEntityProvidingSolution.class,
                                TestdataAllowsUnassignedMultiVarEntityProvidingEntity.class)
                        .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = new TestdataAllowsUnassignedMultiVarEntityProvidingSolution();
        var v1 = new TestdataValue("1");
        var v2 = new TestdataValue("2");
        var v3 = new TestdataValue("3");

        problem.setSolutionValueRange(List.of(v1));
        // The entity has been assigned a value v3 for the second value range,
        // which is not included in the entity's value ranges
        var e1 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e1", List.of(v1, v2, v3), v3, List.of(v1, v2), v3,
                v3);
        var e2 = new TestdataAllowsUnassignedMultiVarEntityProvidingEntity("e2", List.of(v1, v2, v3), v1, List.of(v1, v2, v3),
                v1, v1);
        problem.setEntityList(new ArrayList<>(Arrays.asList(e1, e2)));

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (3) from the planning variable (secondValue) has been assigned to the entity (e1), but it is outside of the related value range [null]∪[1-2]");
    }

    @Test
    void failListVariableInvalidValueRange() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataListEntityProvidingSolution.class, TestdataListEntityProvidingEntity.class,
                TestdataListEntityProvidingValue.class)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = new TestdataListEntityProvidingSolution();
        var v1 = new TestdataListEntityProvidingValue("1");
        var v2 = new TestdataListEntityProvidingValue("2");
        var v3 = new TestdataListEntityProvidingValue("3");
        // The entity has an assigned value v3 that is not included in the entity value ranges
        var e1 = new TestdataListEntityProvidingEntity("e1", List.of(v1, v2), List.of(v3));
        var e2 = new TestdataListEntityProvidingEntity("e2", List.of(v1, v2), List.of(v1));
        problem.setEntityList(new ArrayList<>(Arrays.asList(e1, e2)));

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (3) from the planning variable (valueList) has been assigned to the entity (e1), but it is outside of the related value range [1-2]");
    }

    @Test
    void failMixedModelInvalidValueRange() {
        // Solver config
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataMixedMultiEntitySolution.class, TestdataMixedMultiEntityFirstEntity.class,
                TestdataMixedMultiEntitySecondEntity.class)
                .withEasyScoreCalculatorClass(DummySimpleScoreEasyScoreCalculator.class);

        var problem = new TestdataMixedMultiEntitySolution();
        var v1a = new TestdataValue("1");
        var v2a = new TestdataValue("2");
        var v3a = new TestdataValue("3");
        var v1b = new TestdataMixedMultiEntitySecondValue("1", 1);
        var v2b = new TestdataMixedMultiEntitySecondValue("2", 1);
        var v3b = new TestdataMixedMultiEntitySecondValue("3", 1);

        // 1 - Invalid basic variable
        var e1a = new TestdataMixedMultiEntityFirstEntity("e1", 1);
        var e1b = new TestdataMixedMultiEntitySecondEntity("e1");
        e1b.setBasicValue(v1b);
        var e2b = new TestdataMixedMultiEntitySecondEntity("e2");
        // Invalid assigned value
        problem.setEntityList(List.of(e1a));
        problem.setOtherEntityList(List.of(e1b, e2b));
        problem.setValueList(List.of(v1a, v2a, v3a));
        problem.setOtherValueList(List.of(v2b, v3b));

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (1) from the planning variable (basicValue) has been assigned to the entity (e1), but it is outside of the related value range [2-3]");
        e1b.setBasicValue(null);

        // 2 - Invalid list variable
        // Invalid assigned value
        e1a.getValueList().add(v1a);
        problem.setEntityList(List.of(e1a));
        problem.setOtherEntityList(List.of(e1b, e2b));
        problem.setValueList(List.of(v2a, v3a));
        problem.setOtherValueList(List.of(v2b, v3b));

        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (1) from the planning variable (valueList) has been assigned to the entity (e1), but it is outside of the related value range [2-3]");
    }

    @Test
    void failLocalSearchValueRangeAssertion() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListSolution.class, TestdataListEntity.class,
                TestdataListValue.class);
        solverConfig.setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        var localSearchPhaseConfig = new LocalSearchPhaseConfig();
        localSearchPhaseConfig.setMoveSelectorConfig(
                new MoveIteratorFactoryConfig().withMoveIteratorFactoryClass(InvalidMoveListFactory.class));
        solverConfig.setPhaseConfigList(List.of(new ConstructionHeuristicPhaseConfig(), localSearchPhaseConfig));

        var problem = TestdataListSolution.generateUninitializedSolution(2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (bad value) from the planning variable (valueList) has been assigned to the entity (Generated Entity 0), but it is outside of the related value range [Generated Value 0-Generated Value 1]");
    }

    @Test
    void solvingErrorClosesScoreDirectorWhenSolvingStartedFails() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var solver = (DefaultSolver<TestdataSolution>) SolverFactory.<TestdataSolution> create(solverConfig).buildSolver();
        // The score director the solver was built with; solving fails before any phase adopts a context for it.
        var scoreDirector = solver.getSolverScope().getScoreDirector();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<TestdataSolution>() {
            @Override
            public void solvingStarted(SolverScope<TestdataSolution> solverScope) {
                throw new IllegalStateException("Boom from a listener");
            }
        });

        // The caller must see the real failure, not a follow-up failure from the solver's own cleanup.
        assertThatCode(() -> solver.solve(TestdataSolution.generateSolution(2, 2)))
                .hasMessageContaining("Boom from a listener");

        // Otherwise a long-lived SolverManager accumulates one unclosed score director per failed job.
        assertThat(scoreDirector.getWorkingSolution()).isNull();
    }

    @Test
    void solvingErrorNotifiesListenersBeforeClosingTheScoreDirector() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListSolution.class, TestdataListEntity.class,
                TestdataListValue.class);
        var localSearchPhaseConfig = new LocalSearchPhaseConfig();
        localSearchPhaseConfig.setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        // Force invalid move factory
        localSearchPhaseConfig.setMoveSelectorConfig(
                new MoveIteratorFactoryConfig().withMoveIteratorFactoryClass(InvalidMoveListFactory.class));
        solverConfig.setPhaseConfigList(List.of(new ConstructionHeuristicPhaseConfig(), localSearchPhaseConfig));

        SolverFactory<TestdataListSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataListSolution>) solverFactory.buildSolver();
        var workingSolutionSeenByListener = new AtomicReference<Object>();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<TestdataListSolution>() {
            @Override
            public void solvingError(SolverScope<TestdataListSolution> solverScope, Exception exception) {
                workingSolutionSeenByListener.set(solverScope.getScoreDirector().getWorkingSolution());
            }
        });

        assertThatCode(() -> solver.solve(TestdataListSolution.generateUninitializedSolution(2, 2)))
                .hasMessageContaining("The value (bad value) from the planning variable (valueList)");

        // Closing clears the working solution, so releasing before notifying would hand listeners a gutted
        // score director exactly when they are trying to diagnose the failure.
        assertThat(workingSolutionSeenByListener.get()).isNotNull();
    }

    @Test
    void solvingErrorClosesScoreDirectorWhenPhaseFails() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListSolution.class, TestdataListEntity.class,
                TestdataListValue.class);
        var localSearchPhaseConfig = new LocalSearchPhaseConfig();
        localSearchPhaseConfig.setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        // Force invalid move factory
        localSearchPhaseConfig.setMoveSelectorConfig(
                new MoveIteratorFactoryConfig().withMoveIteratorFactoryClass(InvalidMoveListFactory.class));
        solverConfig.setPhaseConfigList(List.of(new ConstructionHeuristicPhaseConfig(), localSearchPhaseConfig));

        SolverFactory<TestdataListSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataListSolution>) solverFactory.buildSolver();
        var problem = TestdataListSolution.generateUninitializedSolution(2, 2);

        // Expected to be the director created for the LS phase
        var swappedScoreDirector = new AtomicReference<>();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void phaseStarted(AbstractPhaseScope<TestdataListSolution> phaseScope) {
                if (phaseScope.getPhaseIndex() == 1) {
                    swappedScoreDirector.set(phaseScope.getScoreDirector());
                }
            }
        });

        assertThatCode(() -> solver.solve(problem))
                .hasMessageContaining("The value (bad value) from the planning variable (valueList)");

        // The orphaned non-default director must have been closed
        assertThat(swappedScoreDirector.get()).isNotNull();
        var closedWorkingSolution = ((InnerScoreDirector<?, ?>) swappedScoreDirector.get()).getWorkingSolution();
        assertThat(closedWorkingSolution).isNull();
    }

    @Test
    void failCustomPhaseValueRangeAssertion() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListSolution.class, TestdataListEntity.class,
                TestdataListValue.class);
        solverConfig.setEnvironmentMode(EnvironmentMode.STEP_ASSERT);
        var customPhaseConfig = new CustomPhaseConfig()
                .withCustomPhaseCommands(new InvalidCustomPhaseCommand());
        solverConfig.setPhaseConfigList(List.of(new ConstructionHeuristicPhaseConfig(), customPhaseConfig));

        var problem = TestdataListSolution.generateUninitializedSolution(2, 2);
        assertThatCode(() -> PlannerTestUtils.solve(solverConfig, problem))
                .hasMessageContaining(
                        "The value (bad value) from the planning variable (valueList) has been assigned to the entity (Generated Entity 0), but it is outside of the related value range [Generated Value 0-Generated Value 1]");
    }

    public static final class MinimizeUnusedEntitiesEasyScoreCalculator
            implements EasyScoreCalculator<Object, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull Object solution) {
            return new MaximizeUnusedEntitiesEasyScoreCalculator().calculateScore(solution).negate();
        }
    }

    public static final class MinimizeUnassignedEntitiesEasyScoreCalculator
            implements EasyScoreCalculator<TestdataAllowsUnassignedValuesListSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataAllowsUnassignedValuesListSolution solution) {
            var i = 0;
            for (var entity : solution.getEntityList()) {
                i += entity.getValueList().size();
            }
            return SimpleScore.of(i);
        }
    }

    public static final class MaximizeUnusedEntitiesEasyScoreCalculator
            implements EasyScoreCalculator<Object, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull Object solution) {
            switch (solution) {
                case TestdataPinnedListSolution testdataPinnedListSolution -> {
                    var unusedEntities = 0;
                    for (var entity : testdataPinnedListSolution.getEntityList()) {
                        if (entity.getValueList().isEmpty()) {
                            unusedEntities++;
                        }
                    }
                    return SimpleScore.of(unusedEntities);
                }
                case TestdataPinnedWithIndexListSolution testdataPinnedWithIndexListSolution -> {
                    var unusedEntities = 0;
                    for (var entity : testdataPinnedWithIndexListSolution.getEntityList()) {
                        if (entity.getValueList().isEmpty()) {
                            unusedEntities++;
                        }
                    }
                    return SimpleScore.of(unusedEntities);
                }
                case TestdataAllowsUnassignedValuesListSolution testdataAllowsUnassignedValuesListSolution -> {
                    var unusedEntities = 0;
                    for (var entity : testdataAllowsUnassignedValuesListSolution.getEntityList()) {
                        if (entity.getValueList().isEmpty()) {
                            unusedEntities++;
                        }
                    }
                    return SimpleScore.of(unusedEntities);
                }
                default -> throw new UnsupportedOperationException();
            }
        }
    }

    public static class CorruptedEasyScoreCalculator implements EasyScoreCalculator<TestdataSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataSolution testdataSolution) {
            var random = new Random();
            return SimpleScore.of(random.nextInt(1000));
        }
    }

    @NullMarked
    public static final class TestingNeighborhoodProvider implements NeighborhoodProvider<TestdataSolution> {

        @Override
        public Neighborhood defineNeighborhood(NeighborhoodBuilder<TestdataSolution> builder) {
            throw new UnsupportedOperationException(); // The test will not get here.
        }

    }

    public static final class DummyEasyScoreCalculator implements EasyScoreCalculator<TestdataSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataSolution solution) {
            var valueList = solution.getValueList();
            var firstValue = valueList.getFirst();
            var valueSet = new HashSet<TestdataValue>(valueList.size());
            solution.getEntityList().forEach(e -> {
                if (e.getValue() == firstValue) {
                    valueSet.add(e.getValue());
                }
            });
            return SimpleScore.of(-valueSet.size());
        }

    }

    public static final class DummyMultiVarEasyScoreCalculator
            implements EasyScoreCalculator<TestdataMultiVarSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataMultiVarSolution solution) {
            var primaryValue = solution.getValueList().getFirst();
            var secondaryValue = solution.getValueList().get(1);
            var otherValue = solution.getOtherValueList().getFirst();
            var valueSet = new HashSet<Pair<Object, Integer>>();
            solution.getMultiVarEntityList().forEach(e -> {
                if (e.getPrimaryValue() == primaryValue) {
                    valueSet.add(new Pair<>(e.getPrimaryValue(), 1));
                }
                if (e.getSecondaryValue() == secondaryValue) {
                    valueSet.add(new Pair<>(e.getSecondaryValue(), 2));
                }
                if (e.getTertiaryValueAllowedUnassigned() == otherValue) {
                    valueSet.add(new Pair<>(e.getTertiaryValueAllowedUnassigned(), 2));
                }
            });
            return SimpleScore.of(-valueSet.size());
        }

    }

    public static final class DummyMultiEntityEasyScoreCalculator
            implements EasyScoreCalculator<TestdataMultiEntitySolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataMultiEntitySolution solution) {
            var primaryValue = solution.getValueList().getFirst();
            var secondaryValue = solution.getLeadEntityList().getFirst();
            var valueSet = new HashSet<>();
            solution.getLeadEntityList().forEach(e -> {
                if (e.getValue() == primaryValue) {
                    valueSet.add(e.getValue());
                }
            });
            solution.getHerdEntityList().forEach(e -> {
                if (e.getLeadEntity() == secondaryValue) {
                    valueSet.add(e.getLeadEntity());
                }
            });
            return SimpleScore.of(-valueSet.size());
        }

    }

    /**
     * Penalizes the number of values in the list, exponentially.
     * Only penalizes is length of the list is greater than 1.
     */
    public static final class TestingListEasyScoreCalculator implements EasyScoreCalculator<TestdataListSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataListSolution testdataSolution) {
            var sum = new LongAdder();
            testdataSolution.getEntityList().forEach(e -> {
                var size = e.getValueList().size();
                if (size > 1) {
                    var penalty = Math.pow(size - 1, 2);
                    sum.add((long) penalty);
                }
            });
            return SimpleScore.of(-sum.intValue());
        }

    }

    public static final class TestingMixedEasyScoreCalculator
            implements EasyScoreCalculator<TestdataMixedSolution, SimpleScore> {

        @Override
        public @NonNull SimpleScore calculateScore(@NonNull TestdataMixedSolution testdataSolution) {
            var firstValue = testdataSolution.getOtherValueList().getFirst();
            var secondValue = testdataSolution.getOtherValueList().get(1);
            var sum = new LongAdder();
            testdataSolution.getEntityList().forEach(e -> {
                var size = e.getValueList().size();
                if (size > 1) {
                    var penalty = Math.pow(size - 1, 2);
                    sum.add((long) penalty);
                }
                if (e.getBasicValue() == firstValue) {
                    sum.add(1L);
                }
                if (e.getSecondBasicValue() == secondValue) {
                    sum.add(1L);
                }
            });
            return SimpleScore.of(-sum.intValue());
        }

    }

    public static final class InvalidCustomPhaseCommand implements PhaseCommand<TestdataListSolution> {

        @Override
        public void changeWorkingSolution(PhaseCommandContext<TestdataListSolution> context) {
            var variableMetaModel = context.getSolutionMetaModel()
                    .genuineEntity(TestdataListEntity.class)
                    .listVariable("valueList", TestdataListValue.class);
            var entity = context.getWorkingSolution().getEntityList().getFirst();
            var move = Moves.assign(variableMetaModel, new TestdataListValue("bad value"), entity, 0);
            context.executeAndCalculateScore(move);
        }
    }

    public static final class InvalidMoveListFactory
            implements MoveIteratorFactory<TestdataListSolution, InvalidSelectorBasedMove> {
        @Override
        public long getSize(ScoreDirector<TestdataListSolution> scoreDirector) {
            return 1;
        }

        @Override
        public Iterator<InvalidSelectorBasedMove>
                createOriginalMoveIterator(ScoreDirector<TestdataListSolution> scoreDirector) {
            return List.of(new InvalidSelectorBasedMove()).iterator();
        }

        @Override
        public Iterator<InvalidSelectorBasedMove> createRandomMoveIterator(
                ScoreDirector<TestdataListSolution> scoreDirector,
                RandomGenerator workingRandom) {
            return createOriginalMoveIterator(scoreDirector);
        }
    }

    public static final class InvalidSelectorBasedMove extends AbstractSelectorBasedMove<TestdataListSolution> {

        @Override
        protected void execute(VariableDescriptorAwareScoreDirector<TestdataListSolution> scoreDirector) {
            var entity = scoreDirector.getWorkingSolution().getEntityList().getFirst();
            var appendIndex = entity.getValueList().size();
            scoreDirector.beforeListVariableChanged(entity, "valueList", appendIndex, appendIndex);
            entity.getValueList().add(new TestdataListValue("bad value"));
            scoreDirector.afterListVariableChanged(entity, "valueList", appendIndex, appendIndex + 1);
        }
    }

    @Test
    void solveIncrementalInitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.FULL_ASSERT)
                .withScoreDirectorFactory(new ScoreDirectorFactoryConfig()
                        .withIncrementalScoreCalculatorClass(TestdataIncrementalScoreCalculator.class));
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();

        var solution = new TestdataSolution("s1");
        var value1 = new TestdataValue("v1");
        var value2 = new TestdataValue("v2");
        solution.setValueList(List.of(value1, value2));
        var entity1 = new TestdataEntity("e1");
        entity1.setValue(value1);
        var entity2 = new TestdataEntity("e2");
        entity2.setValue(value2);
        solution.setEntityList(List.of(entity1, entity2));

        var bestSolution = solver.solve(solution);
        assertThat(bestSolution).isNotNull();
        assertThat(bestSolution.getScore()).isEqualTo(SimpleScore.of(2));
    }

    @Test
    void solveCorruptedIncrementalUninitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.FULL_ASSERT)
                .withScoreDirectorFactory(new ScoreDirectorFactoryConfig()
                        .withIncrementalScoreCalculatorClass(CorruptedIncrementalScoreCalculator.class));

        var solution = new TestdataSolution("s1");
        solution.setValueList(Arrays.asList(new TestdataValue("v1"), new TestdataValue("v2")));
        solution.setEntityList(Arrays.asList(new TestdataEntity("e1"), new TestdataEntity("e2")));

        assertThatThrownBy(() -> PlannerTestUtils.solve(solverConfig, solution, false))
                .hasMessageContaining("Score corruption")
                .hasMessageContaining("workingScore")
                .hasMessageContaining("uncorruptedScore")
                .hasMessageContaining("Score corruption analysis:");
    }

    @Test
    void solveCorruptedIncrementalInitialized() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withEnvironmentMode(EnvironmentMode.FULL_ASSERT)
                .withScoreDirectorFactory(new ScoreDirectorFactoryConfig()
                        .withIncrementalScoreCalculatorClass(CorruptedIncrementalScoreCalculator.class));
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        var solver = solverFactory.buildSolver();

        var solution = new TestdataSolution("s1");
        var value1 = new TestdataValue("v1");
        var value2 = new TestdataValue("v2");
        solution.setValueList(List.of(value1, value2));
        var entity1 = new TestdataEntity("e1");
        entity1.setValue(value1);
        var entity2 = new TestdataEntity("e2");
        entity2.setValue(value2);
        solution.setEntityList(List.of(entity1, entity2));

        assertThatThrownBy(() -> solver.solve(solution))
                .hasMessageContaining("Score corruption")
                .hasMessageContaining("workingScore")
                .hasMessageContaining("uncorruptedScore")
                .hasMessageContaining("Score corruption analysis:");
    }

    @Test
    void assertDefaultEnvironmentMode() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        DefaultSolver<TestdataSolution> solver = (DefaultSolver<TestdataSolution>) solverFactory.buildSolver();
        assertThat(solver.getPhaseList().stream().map(Phase::getEnvironmentMode).toList())
                .containsOnly(EnvironmentMode.PHASE_ASSERT);
    }

    @Test
    void assertUpdatedDefaultEnvironmentMode() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        solverConfig.setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        DefaultSolver<TestdataSolution> solver = (DefaultSolver<TestdataSolution>) solverFactory.buildSolver();
        assertThat(solver.getPhaseList().stream().map(Phase::getEnvironmentMode).toList())
                .containsOnly(EnvironmentMode.FULL_ASSERT);
    }

    @Test
    void assertPhaseEnvironmentMode() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        solverConfig.setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        // LS with TRACKED_FULL_ASSERT
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT);
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        DefaultSolver<TestdataSolution> solver = (DefaultSolver<TestdataSolution>) solverFactory.buildSolver();
        assertThat(solver.getPhaseList().stream().map(Phase::getEnvironmentMode).toList())
                .containsExactly(EnvironmentMode.FULL_ASSERT, EnvironmentMode.TRACKED_FULL_ASSERT);
    }

    @Test
    void assertDefaultPhaseEnvironmentMode() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        // LS with FULL_ASSERT
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.FULL_ASSERT);
        var solverFactory = SolverFactory.<TestdataSolution> create(solverConfig);
        DefaultSolver<TestdataSolution> solver = (DefaultSolver<TestdataSolution>) solverFactory.buildSolver();
        assertThat(solver.getPhaseList().stream().map(Phase::getEnvironmentMode).toList())
                .containsExactly(EnvironmentMode.PHASE_ASSERT, EnvironmentMode.FULL_ASSERT);
    }

    @Test
    void solveWithPhaseEnvironmentModeOverride() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class);
        // LS phase overridden to TRACKED_FULL_ASSERT
        solverConfig.getPhaseConfigList().get(1).setEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT);
        var problem = TestdataSolution.generateSolution(2, 2);
        var bestSolution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(bestSolution).isNotNull();
    }

    @Test
    void solveListVariableWithPhaseEnvironmentModeOverride() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(
                TestdataListSolution.class, TestdataListEntity.class, TestdataListValue.class);
        // LS phase overridden to TRACKED_FULL_ASSERT
        var localSearchPhaseConfig = solverConfig.getPhaseConfigList().get(1);
        localSearchPhaseConfig.setEnvironmentMode(EnvironmentMode.TRACKED_FULL_ASSERT);
        localSearchPhaseConfig.setTerminationConfig(new TerminationConfig().withStepCountLimit(50));
        var problem = TestdataListSolution.generateUninitializedSolution(20, 5);
        var bestSolution = PlannerTestUtils.solve(solverConfig, problem);
        assertThat(bestSolution).isNotNull();
    }

    @Test
    void ensureListVariableStateIsReusedAcrossPhases() {
        var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListSolution.class, TestdataListEntity.class,
                TestdataListValue.class);
        var phaseConfigList = new ArrayList<>(solverConfig.getPhaseConfigList());
        phaseConfigList.add(new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig().withStepCountLimit(10)));
        solverConfig.setPhaseConfigList(phaseConfigList);

        SolverFactory<TestdataListSolution> solverFactory = SolverFactory.create(solverConfig);
        var solver = (AbstractSolver<TestdataListSolution>) solverFactory.buildSolver();
        var problem = TestdataListSolution.generateUninitializedSolution(10, 4);

        var listVariableDescriptor = solver.getScoreDirectorFactory().getSolutionDescriptor()
                .findEntityDescriptorOrFail(TestdataListEntity.class)
                .getListVariableDescriptor();

        // Capture the state the score director hands out at the end of each phase (CH, LS1, LS2 in order).
        var statesAfterEachPhase = new ArrayList<ListVariableState<TestdataListSolution, Object, Object>>();
        solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
            @Override
            public void phaseEnded(AbstractPhaseScope<TestdataListSolution> phaseScope) {
                statesAfterEachPhase.add(phaseScope.getScoreDirector().getListVariableState(listVariableDescriptor));
            }
        });
        solver.solve(problem);
        // Three phases: CH, LS1 and LS2
        assertThat(statesAfterEachPhase).hasSize(3);
        /*
         * The score director owns a single state for its entire lifetime.
         * A phase borrows it in phaseStarted() and drops its reference in phaseEnded()
         * no phase may acquire a state of its own.
         */
        var firstState = statesAfterEachPhase.get(0);
        assertThat(statesAfterEachPhase).allSatisfy(state -> assertThat(state).isSameAs(firstState));
    }

    @Test
    void firstInitializedSolutionDoesNotChangeWorkingSolution() {
        var solverConfig = new SolverConfig()
                .withSolutionClass(TestdataInverseRelationSolution.class)
                .withEntityClasses(TestdataInverseRelationEntity.class, TestdataInverseRelationValue.class)
                .withConstraintProviderClass(TestdataInverseRelationConstraintProvider.class)
                // We want to ensure the solution is asserted at the end of the phase
                .withEnvironmentMode(EnvironmentMode.PHASE_ASSERT)
                .withPhases(new ConstructionHeuristicPhaseConfig(),
                        new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig().withStepCountLimit(10)));
        var solverFactory = SolverFactory.<TestdataInverseRelationSolution> create(solverConfig);
        var solver = (DefaultSolver<TestdataInverseRelationSolution>) solverFactory.buildSolver();
        var changeProcessed = new CountDownLatch(1);
        try (var currentConsumerSupport = new ConsumerSupport<TestdataInverseRelationSolution, Object>(1L, null, null,
                event -> makeSolutionInvalid(event.solution(), changeProcessed), null, (problemId, throwable) -> {
                }, new BestSolutionHolder<>())) {
            // We add a phase event for the first initialized solution
            // to ensure that the same solution instance is not passed as the score director
            solver.addPhaseLifecycleListener(
                    new FirstInitializedSolutionPhaseLifecycleListener<>(solver, 1L, currentConsumerSupport));
            // Now we add a phase listener to ensure the solution has been updated by the first solution listener
            solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
                @Override
                public void phaseEnded(AbstractPhaseScope<TestdataInverseRelationSolution> phaseScope) {
                    try {
                        changeProcessed.await();
                    } catch (InterruptedException e) {
                        throw new AssertionError("Interrupted while waiting for event consumption.", e);
                    }
                }
            });
            var solution = solver.solve(TestdataInverseRelationSolution.generateSolution(2, 2));
            assertThat(solution.getEntityList()).isNotNull();
            assertThat(solution.getValueList()).isNotNull();

        }
    }

    @Test
    void solverStartedDoesNotChangeWorkingSolution() {
        var solverConfig = new SolverConfig()
                .withSolutionClass(TestdataInverseRelationSolution.class)
                .withEntityClasses(TestdataInverseRelationEntity.class, TestdataInverseRelationValue.class)
                .withConstraintProviderClass(TestdataInverseRelationConstraintProvider.class)
                // We want to ensure the solution is asserted at the end of the phase
                .withEnvironmentMode(EnvironmentMode.PHASE_ASSERT)
                .withPhases(new ConstructionHeuristicPhaseConfig(),
                        new LocalSearchPhaseConfig().withTerminationConfig(new TerminationConfig().withStepCountLimit(10)));
        var solverFactory = SolverFactory.<TestdataInverseRelationSolution> create(solverConfig);
        var solver = (DefaultSolver<TestdataInverseRelationSolution>) solverFactory.buildSolver();
        var changeProcessed = new CountDownLatch(1);
        try (var currentConsumerSupport = new ConsumerSupport<TestdataInverseRelationSolution, Object>(1L, null, null, null,
                event -> makeSolutionInvalid(event.solution(), changeProcessed), (problemId, throwable) -> {
                }, new BestSolutionHolder<>())) {
            // We add a phase event for the solver process start
            // to ensure that the same solution instance is not passed as the score director
            solver.addPhaseLifecycleListener(
                    new StartSolverJobPhaseLifecycleListener<>(currentConsumerSupport));
            // Now we add a phase listener to ensure the solution has been updated by the first solution listener
            solver.addPhaseLifecycleListener(new PhaseLifecycleListenerAdapter<>() {
                @Override
                public void phaseEnded(AbstractPhaseScope<TestdataInverseRelationSolution> phaseScope) {
                    try {
                        changeProcessed.await();
                    } catch (InterruptedException e) {
                        throw new AssertionError("Interrupted while waiting for event consumption.", e);
                    }
                }
            });
            var solution = solver.solve(TestdataInverseRelationSolution.generateSolution(2, 2));
            assertThat(solution.getEntityList()).isNotNull();
            assertThat(solution.getValueList()).isNotNull();
        }
    }

    private static void makeSolutionInvalid(TestdataInverseRelationSolution solution, CountDownLatch changeProcessed) {
        // The solution instance must not be the same as the one from the score director
        // or the assertion logic will fail with IllegalStateException
        solution.setEntityList(null);
        solution.setValueList(null);
        changeProcessed.countDown();
    }

    @NullMarked
    public static class CorruptedIncrementalScoreCalculator
            implements AnalyzableIncrementalScoreCalculator<TestdataSolution, SimpleScore> {

        private @Nullable ConstraintMatchRegistry<SimpleScore> constraintMatchRegistry;

        @Override
        public void resetWorkingSolution(TestdataSolution workingSolution) {
            Objects.requireNonNull(constraintMatchRegistry)
                    .registerConstraintMatch(ConstraintRef.of("b"), SimpleScore.of(1));
        }

        @Override
        public void beforeVariableChanged(Object entity, String variableName) {
            // Ignore
        }

        @Override
        public void afterVariableChanged(Object entity, String variableName) {
            // Ignore
        }

        @Override
        public SimpleScore calculateScore() {
            var random = new Random();
            return SimpleScore.of(random.nextInt(1000));
        }

        @Override
        public void enableConstraintMatch(ConstraintMatchRegistry<SimpleScore> constraintMatchRegistry) {
            this.constraintMatchRegistry = constraintMatchRegistry;
        }
    }

    @NullMarked
    public static class TestdataIncrementalScoreCalculator
            implements IncrementalScoreCalculator<TestdataSolution, SimpleScore> {

        private int initializedEntityCount;

        @Override
        public void resetWorkingSolution(TestdataSolution workingSolution) {
            initializedEntityCount = 0;
            for (var entity : workingSolution.getEntityList()) {
                if (entity.getValue() != null) {
                    initializedEntityCount++;
                }
            }
        }

        @Override
        public void beforeVariableChanged(Object entity, String variableName) {
            if (((TestdataEntity) entity).getValue() != null) {
                initializedEntityCount--;
            }
        }

        @Override
        public void afterVariableChanged(Object entity, String variableName) {
            if (((TestdataEntity) entity).getValue() != null) {
                initializedEntityCount++;
            }
        }

        @Override
        public SimpleScore calculateScore() {
            return SimpleScore.of(initializedEntityCount);
        }
    }

}
