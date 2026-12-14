package ai.timefold.solver.core.impl.heuristic.selector;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig;
import ai.timefold.solver.core.config.constructionheuristic.placer.QueuedEntityPlacerConfig;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder;
import ai.timefold.solver.core.config.heuristic.selector.entity.EntitySelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.entity.pillar.PillarSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.MoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.composite.CartesianProductMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListChangeMoveSelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListSwapMoveSelectorConfig;
import ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingEntity;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingScoreCalculator;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingSolution;
import ai.timefold.solver.core.testdomain.list.valuerange.TestdataListEntityProvidingValue;
import ai.timefold.solver.core.testutil.PlannerTestUtils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * A mimic replay works under a cache only if its recorder is iterated inside that cache.
 */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class MimicReplayingCacheTest {

    private static LocalSearchPhaseConfig localSearch(MoveSelectorConfig<?> moveSelectorConfig) {
        return new LocalSearchPhaseConfig()
                .withMoveSelectorConfig(moveSelectorConfig)
                .withTerminationConfig(new TerminationConfig().withStepCountLimit(10));
    }

    private static SolverConfig basicConfig(MoveSelectorConfig<?> moveSelectorConfig) {
        return PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                .withPhases(new ConstructionHeuristicPhaseConfig(), localSearch(moveSelectorConfig));
    }

    private static void assertFailsAtBuild(SolverConfig solverConfig) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SolverFactory.create(solverConfig).buildSolver())
                .withMessageContaining("mimicSelectorRef (recorder)");
    }

    private static CartesianProductMoveSelectorConfig recordAndReplay(MoveSelectorConfig<?> replayingMoveSelectorConfig,
            SelectionOrder recorderSelectionOrder) {
        return new CartesianProductMoveSelectorConfig(List.<MoveSelectorConfig> of(
                new ChangeMoveSelectorConfig()
                        .withEntitySelectorConfig(new EntitySelectorConfig().withId("recorder")
                                .withSelectionOrder(recorderSelectionOrder)),
                replayingMoveSelectorConfig));
    }

    private static EntitySelectorConfig replay() {
        return new EntitySelectorConfig().withMimicSelectorRef("recorder");
    }

    @Test
    void recorderAndReplayInsideTheSameCache() {
        var moveSelectorConfig = recordAndReplay(new ChangeMoveSelectorConfig().withEntitySelectorConfig(replay()),
                null)
                .withCacheType(SelectionCacheType.STEP)
                .withSelectionOrder(SelectionOrder.SHUFFLED);
        PlannerTestUtils.solve(basicConfig(moveSelectorConfig), TestdataSolution.generateSolution(3, 3));
    }

    @Test
    void replayUnderCacheWithRecorderOutside() {
        for (var recorderSelectionOrder : new SelectionOrder[] { SelectionOrder.RANDOM, SelectionOrder.ORIGINAL }) {
            var moveSelectorConfig = recordAndReplay(new ChangeMoveSelectorConfig()
                    .withSelectionOrder(SelectionOrder.ORIGINAL)
                    .withCacheType(SelectionCacheType.STEP)
                    .withEntitySelectorConfig(replay()), recorderSelectionOrder);
            assertFailsAtBuild(basicConfig(moveSelectorConfig));
        }
    }

    @Test
    void pillarOnReplay() {
        for (var recorderSelectionOrder : new SelectionOrder[] { SelectionOrder.RANDOM, SelectionOrder.ORIGINAL }) {
            var moveSelectorConfig = recordAndReplay(new PillarChangeMoveSelectorConfig()
                    .withPillarSelectorConfig(new PillarSelectorConfig().withEntitySelectorConfig(replay())),
                    recorderSelectionOrder);
            assertFailsAtBuild(basicConfig(moveSelectorConfig));
        }
    }

    @Test
    void cachedMoveSelectorInPlacerReplayingThePlacer() {
        // PHASE is also the placer's own cache level.
        for (var cacheType : new SelectionCacheType[] { SelectionCacheType.STEP, SelectionCacheType.PHASE }) {
            var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataSolution.class, TestdataEntity.class)
                    .withPhases(new ConstructionHeuristicPhaseConfig()
                            .withEntityPlacerConfig(new QueuedEntityPlacerConfig()
                                    .withEntitySelectorConfig(new EntitySelectorConfig().withId("recorder"))
                                    .withMoveSelectorConfigList(List.<MoveSelectorConfig> of(new ChangeMoveSelectorConfig()
                                            .withCacheType(cacheType)
                                            .withEntitySelectorConfig(replay())))));
            assertFailsAtBuild(solverConfig);
        }
    }

    @Test
    void listVariableEntityValueRangeUnderCache() {
        for (var moveSelectorConfig : List.<MoveSelectorConfig<?>> of(
                new ListChangeMoveSelectorConfig().withCacheType(SelectionCacheType.STEP)
                        .withSelectionOrder(SelectionOrder.SHUFFLED),
                new ListSwapMoveSelectorConfig().withCacheType(SelectionCacheType.STEP)
                        .withSelectionOrder(SelectionOrder.SHUFFLED))) {
            var solverConfig = PlannerTestUtils.buildSolverConfig(TestdataListEntityProvidingSolution.class,
                    TestdataListEntityProvidingEntity.class, TestdataListEntityProvidingValue.class)
                    .withEasyScoreCalculatorClass(TestdataListEntityProvidingScoreCalculator.class)
                    .withPhases(new ConstructionHeuristicPhaseConfig(), localSearch(moveSelectorConfig));
            PlannerTestUtils.solve(solverConfig, TestdataListEntityProvidingSolution.generateSolution());
        }
    }
}
