package ai.timefold.solver.core.impl.solver;

import static ai.timefold.solver.core.impl.score.director.ScoreDirectorFactoryFactory.decideConstraintMatchPolicy;

import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.stream.ConstraintMetaModel;
import ai.timefold.solver.core.api.solver.Solver;
import ai.timefold.solver.core.api.solver.SolverConfigOverride;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.api.solver.SolverManager;
import ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig;
import ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType;
import ai.timefold.solver.core.config.constructionheuristic.placer.QueuedEntityPlacerConfig;
import ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.config.solver.NeighborhoodsConfig;
import ai.timefold.solver.core.config.solver.PreviewFeature;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.monitoring.SolverMetric;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;
import ai.timefold.solver.core.config.util.ConfigUtils;
import ai.timefold.solver.core.impl.AbstractFromConfigFactory;
import ai.timefold.solver.core.impl.constructionheuristic.DefaultConstructionHeuristicPhaseFactory;
import ai.timefold.solver.core.impl.domain.common.DomainAccessType;
import ai.timefold.solver.core.impl.domain.entity.descriptor.EntityDescriptor;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.heuristic.HeuristicConfigPolicy;
import ai.timefold.solver.core.impl.neighborhood.NeighborhoodsConfigUtils;
import ai.timefold.solver.core.impl.phase.Phase;
import ai.timefold.solver.core.impl.phase.PhaseFactory;
import ai.timefold.solver.core.impl.score.director.ScoreDirectorFactory;
import ai.timefold.solver.core.impl.score.director.ScoreDirectorFactoryFactory;
import ai.timefold.solver.core.impl.solver.change.DefaultProblemChangeDirector;
import ai.timefold.solver.core.impl.solver.monitoring.SolverTags;
import ai.timefold.solver.core.impl.solver.random.DefaultRandomSource;
import ai.timefold.solver.core.impl.solver.random.RandomSource;
import ai.timefold.solver.core.impl.solver.recaller.BestSolutionRecaller;
import ai.timefold.solver.core.impl.solver.recaller.BestSolutionRecallerFactory;
import ai.timefold.solver.core.impl.solver.scope.SolverScope;
import ai.timefold.solver.core.impl.solver.termination.BasicPlumbingTermination;
import ai.timefold.solver.core.impl.solver.termination.SolverTermination;
import ai.timefold.solver.core.impl.solver.termination.TerminationFactory;
import ai.timefold.solver.core.impl.solver.termination.UniversalTermination;
import ai.timefold.solver.core.preview.api.neighborhood.NeighborhoodProvider;
import ai.timefold.solver.core.preview.api.neighborhood.selection.MoveSelectionStrategy;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds {@link DefaultSolver} instances out of a {@link SolverConfig},
 * and owns the state which is expensive to build and therefore shared by every solver it builds:
 * the {@link SolutionDescriptor} and a single {@link ScoreDirectorFactory}.
 * <p>
 * The solver config has one environment mode, the global one,
 * and each of its phases may override it with a stricter one.
 * The score director factory is built once, for the global environment mode,
 * and, when a phase runs in different environment mode,
 * it is adapted into one which handles multiple environments.
 * <p>
 * That is also why a global environment mode has to exist at all,
 * even for a config whose phases all override it.
 * Some components depend on the score director factory
 * while being decoupled from the solving life cycle,
 * and therefore have no phase whose environment mode they could adopt;
 * {@link SolverManager} and the integrations
 * ({@code TimefoldSolverBeanFactory} injecting a {@link ConstraintMetaModel}, for instance)
 * are such components.
 * They all get the global environment mode.
 * <p>
 * Phases are free to override the environment mode, including all of them at once —
 * the global environment mode still governs everything outside the phases.
 *
 * @param <Solution_> the solution type, the class with the {@link PlanningSolution} annotation
 * @see SolverFactory
 */
@NullMarked
public final class DefaultSolverFactory<Solution_> implements SolverFactory<Solution_> {

    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultSolverFactory.class);
    private static final long DEFAULT_RANDOM_SEED = 0L;

    private final Clock clock;
    private final SolverConfig solverConfig;
    private final SolutionDescriptor<Solution_> solutionDescriptor;
    private final EnvironmentMode globalEnvironmentMode;
    private final ScoreDirectorFactory<Solution_, ?> scoreDirectorFactory;
    private final DomainAccessType domainAccessType;
    private final @Nullable Class<? extends NeighborhoodProvider<Solution_>> neighborhoodProviderClass;
    private final @Nullable Supplier<MoveSelectionStrategy<Solution_>> moveSelectionStrategyFactory;

    public DefaultSolverFactory(SolverConfig solverConfig) {
        this(solverConfig, DomainAccessType.AUTO);
    }

    public DefaultSolverFactory(SolverConfig solverConfig, DomainAccessType domainAccessType) {
        this.domainAccessType = domainAccessType;
        this.clock = Objects.requireNonNullElse(solverConfig.getClock(), Clock.systemDefaultZone());
        this.solverConfig =
                Objects.requireNonNull(solverConfig, "The solverConfig (%s) cannot be null.".formatted(solverConfig));
        EnvironmentModeUtil.validate(solverConfig);
        this.globalEnvironmentMode = EnvironmentModeUtil.resolve(solverConfig);
        this.solutionDescriptor = buildSolutionDescriptor();
        var neighborhoodsConfig = solverConfig.getNeighborhoodsConfig();
        NeighborhoodsConfigUtils.failWithoutNeighborhoods(neighborhoodsConfig != null, "solver",
                HeuristicConfigPolicy.isPreviewFeatureEnabled(PreviewFeature.NEIGHBORHOODS,
                        solverConfig.getEnablePreviewFeatureSet()));
        if (neighborhoodsConfig == null) {
            this.neighborhoodProviderClass = null;
            this.moveSelectionStrategyFactory = null;
        } else {
            this.neighborhoodProviderClass = neighborhoodsConfig.getNeighborhoodProviderClass();
            Class<? extends MoveSelectionStrategy<Solution_>> strategyClass =
                    neighborhoodsConfig.getMoveSelectionStrategyClass();
            var strategyProperties = neighborhoodsConfig.getMoveSelectionStrategyCustomProperties();
            NeighborhoodsConfigUtils.failPropertiesWithoutClass(strategyClass, strategyProperties, "solver");
            this.moveSelectionStrategyFactory = strategyClass == null ? null
                    : NeighborhoodsConfigUtils.buildStrategyFactory(strategyClass, strategyProperties,
                            NeighborhoodsConfig.class);
        }
        // Built once and shared by every solver this factory builds, as building one is expensive.
        this.scoreDirectorFactory = buildScoreDirectorFactory(globalEnvironmentMode);
    }

    public Clock getClock() {
        return clock;
    }

    public SolutionDescriptor<Solution_> getSolutionDescriptor() {
        return solutionDescriptor;
    }

    /**
     * @return the factory built for the global environment mode
     */
    @SuppressWarnings("unchecked")
    public <Score_ extends Score<Score_>> ScoreDirectorFactory<Solution_, Score_> getScoreDirectorFactory() {
        return (ScoreDirectorFactory<Solution_, Score_>) scoreDirectorFactory;
    }

    @Override
    public Solver<Solution_> buildSolver(SolverConfigOverride configOverride) {
        Objects.requireNonNull(configOverride, "Invalid configOverride (null) given to SolverFactory.");
        var isDaemon = Objects.requireNonNullElse(solverConfig.getDaemon(), false);

        var solverScope = new SolverScope<Solution_>(clock);
        var monitoringConfig = solverConfig.determineMetricConfig();
        solverScope.setMonitoringTags(SolverTags.withoutProblemId(clock).asTags());
        var solverMetricList = Objects.requireNonNull(monitoringConfig.getSolverMetricList());
        if (!solverMetricList.isEmpty()) {
            solverScope.setSolverMetricSet(EnumSet.copyOf(solverMetricList));
        } else {
            solverScope.setSolverMetricSet(EnumSet.noneOf(SolverMetric.class));
        }
        var isStepAssertOrMore = globalEnvironmentMode.isStepAssertOrMore();
        var constraintMatchEnabled = solverScope.isAnyMetricConstraintMatchBased() || isStepAssertOrMore;
        if (constraintMatchEnabled && !isStepAssertOrMore) {
            LOGGER.info(
                    "Enabling constraint matching as required by the enabled metrics ({}). This will impact solver performance.",
                    solverMetricList.stream().filter(SolverMetric::isMetricConstraintMatchBased).toList());
        }
        var scoreDirector = scoreDirectorFactory.createScoreDirectorBuilder(globalEnvironmentMode)
                .withLookUpEnabled(true) // Custom phases and problem changes may rely on lookups.
                .withAssertValueRange(true) // The solver must not start from inconsistent unassigned counts.
                .withConstraintMatchPolicy(decideConstraintMatchPolicy(solverScope, globalEnvironmentMode))
                .build();
        solverScope.setScoreDirector(scoreDirector);
        solverScope.setProblemChangeDirector(new DefaultProblemChangeDirector<>(scoreDirector));
        var moveThreadCount = resolveMoveThreadCount(true);
        var previewFeaturesEnabled = solverConfig.getEnablePreviewFeatureSet();

        var scoreDirectorFactoryConfig = solverConfig.getScoreDirectorFactoryConfig();
        var constraintStreamTieredScoreCalculation = false;
        if (scoreDirectorFactoryConfig != null) {
            var profilingEnabled = scoreDirectorFactoryConfig.getConstraintStreamProfilingEnabled();
            constraintStreamTieredScoreCalculation = Objects.requireNonNullElse(
                    scoreDirectorFactoryConfig.getConstraintStreamTieredScoreCalculation(), false);
            if (moveThreadCount != null && profilingEnabled != null && profilingEnabled) {
                throw new UnsupportedOperationException(
                        "Multithreaded solving is not supported together with constraintStreamProfilingEnabled (%s)."
                                .formatted(profilingEnabled));
            }
        }

        var randomFactory = buildRandomSupplier(globalEnvironmentMode);
        var configPolicy = new HeuristicConfigPolicy.Builder<Solution_>()
                .withPreviewFeatureSet(previewFeaturesEnabled)
                .withEnvironmentMode(globalEnvironmentMode)
                .withMoveThreadCount(moveThreadCount)
                .withMoveThreadBufferSize(solverConfig.getMoveThreadBufferSize())
                .withThreadFactoryClass(solverConfig.getThreadFactoryClass())
                .withNearbyDistanceMeterClass(solverConfig.getNearbyDistanceMeterClass())
                .withNeighborhoodProviderClass(neighborhoodProviderClass)
                .withMoveSelectionStrategyFactory(moveSelectionStrategyFactory)
                .withRandom(randomFactory.get())
                .withInitializingScoreTrend(scoreDirectorFactory.getInitializingScoreTrend())
                .withSolutionDescriptor(solutionDescriptor)
                .withClassInstanceCache(ClassInstanceCache.create())
                .withTieredScoreCalculationEnabled(constraintStreamTieredScoreCalculation)
                .build();
        var basicPlumbingTermination = new BasicPlumbingTermination<Solution_>(isDaemon);
        var termination = buildTermination(basicPlumbingTermination, configPolicy, configOverride);
        var bestSolutionRecaller =
                BestSolutionRecallerFactory.create().<Solution_> buildBestSolutionRecaller(globalEnvironmentMode);
        var phaseList = buildPhaseList(configPolicy, bestSolutionRecaller, termination);

        return new DefaultSolver<>(globalEnvironmentMode, scoreDirectorFactory, randomFactory, bestSolutionRecaller,
                basicPlumbingTermination, (UniversalTermination<Solution_>) termination, phaseList, solverScope,
                moveThreadCount == null ? SolverConfig.MOVE_THREAD_COUNT_NONE : Integer.toString(moveThreadCount));
    }

    public @Nullable Integer resolveMoveThreadCount(boolean enforceMaximum) {
        var maybeCount =
                new MoveThreadCountResolver().resolveMoveThreadCount(solverConfig.getMoveThreadCount(), enforceMaximum);
        if (maybeCount.isPresent()) {
            return maybeCount.getAsInt();
        } else {
            return null;
        }
    }

    private SolverTermination<Solution_> buildTermination(BasicPlumbingTermination<Solution_> basicPlumbingTermination,
            HeuristicConfigPolicy<Solution_> configPolicy, SolverConfigOverride solverConfigOverride) {
        var terminationConfig = Objects.requireNonNullElseGet(solverConfigOverride.getTerminationConfig(),
                () -> Objects.requireNonNullElseGet(solverConfig.getTerminationConfig(), TerminationConfig::new));
        return TerminationFactory.<Solution_> create(Objects.requireNonNull(terminationConfig))
                .buildTermination(configPolicy, basicPlumbingTermination);
    }

    private SolutionDescriptor<Solution_> buildSolutionDescriptor() {
        if (solverConfig.getSolutionClass() == null) {
            throw new IllegalArgumentException(
                    "The solver configuration must have a solutionClass (%s). If you're using the Quarkus extension or Spring Boot starter, it should have been filled in already."
                            .formatted(solverConfig.getSolutionClass()));
        }
        if (ConfigUtils.isEmptyCollection(solverConfig.getEntityClassList())) {
            throw new IllegalArgumentException(
                    "The solver configuration must have at least 1 entityClass (%s). If you're using the Quarkus extension or Spring Boot starter, it should have been filled in already."
                            .formatted(solverConfig.getEntityClassList()));
        }
        return SolutionDescriptor.buildSolutionDescriptor(solverConfig.getEnablePreviewFeatureSet(),
                domainAccessType,
                (Class<Solution_>) solverConfig.getSolutionClass(),
                solverConfig.getGizmoMemberAccessorMap(),
                solverConfig.getGizmoSolutionClonerMap(),
                solverConfig.getEntityClassList());
    }

    private <Score_ extends Score<Score_>> ScoreDirectorFactory<Solution_, Score_>
            buildScoreDirectorFactory(EnvironmentMode environmentMode) {
        var scoreDirectorFactoryFactory = new ScoreDirectorFactoryFactory<Solution_, Score_>(solverConfig);
        return scoreDirectorFactoryFactory.buildScoreDirectorFactory(environmentMode, solutionDescriptor);
    }

    Supplier<RandomSource> buildRandomSupplier(EnvironmentMode environmentMode) {
        var randomSeed = solverConfig.getRandomSeed();
        if (randomSeed == null && environmentMode != EnvironmentMode.NON_REPRODUCIBLE) {
            randomSeed = DEFAULT_RANDOM_SEED;
        } else if (randomSeed == null) {
            randomSeed = RandomGenerator.getDefault().nextLong();
        }
        return DefaultRandomSource.seededSupplier(randomSeed);
    }

    public List<Phase<Solution_>> buildPhaseList(HeuristicConfigPolicy<Solution_> configPolicy,
            BestSolutionRecaller<Solution_> bestSolutionRecaller, SolverTermination<Solution_> termination) {
        var phaseConfigList = solverConfig.getPhaseConfigList();
        if (ConfigUtils.isEmptyCollection(phaseConfigList)) {
            var genuineEntityDescriptorCollection = configPolicy.getSolutionDescriptor().getGenuineEntityDescriptors();
            phaseConfigList = new ArrayList<>(genuineEntityDescriptorCollection.size() + 2);
            for (var entityDescriptor : genuineEntityDescriptorCollection) {
                if (entityDescriptor.hasBothListAndBasicVariables()) {
                    // We add a separate step for each variable type
                    phaseConfigList.add(buildConstructionHeuristicPhaseConfigForBasicVariable(configPolicy, entityDescriptor));
                    phaseConfigList.add(buildConstructionHeuristicPhaseConfigForListVariable(configPolicy, entityDescriptor));
                } else if (entityDescriptor.hasAnyListVariables()) {
                    // There is no need to revalidate the number of list variables,
                    // as it has already been validated in SolutionDescriptor
                    phaseConfigList.add(buildConstructionHeuristicPhaseConfigForListVariable(configPolicy, entityDescriptor));
                } else {
                    phaseConfigList.add(buildConstructionHeuristicPhaseConfigForBasicVariable(configPolicy, entityDescriptor));
                }
            }
            phaseConfigList.add(new LocalSearchPhaseConfig());
        }
        return PhaseFactory.buildPhases(phaseConfigList, configPolicy, bestSolutionRecaller, termination);
    }

    private ConstructionHeuristicPhaseConfig
            buildConstructionHeuristicPhaseConfigForBasicVariable(HeuristicConfigPolicy<Solution_> configPolicy,
                    EntityDescriptor<Solution_> entityDescriptor) {
        var constructionHeuristicPhaseConfig = new ConstructionHeuristicPhaseConfig();
        constructionHeuristicPhaseConfig
                .setEntityPlacerConfig(new QueuedEntityPlacerConfig().withEntitySelectorConfig(AbstractFromConfigFactory
                        .getDefaultEntitySelectorConfigForEntity(configPolicy, entityDescriptor)));
        return constructionHeuristicPhaseConfig;
    }

    private ConstructionHeuristicPhaseConfig
            buildConstructionHeuristicPhaseConfigForListVariable(HeuristicConfigPolicy<Solution_> configPolicy,
                    EntityDescriptor<Solution_> entityDescriptor) {
        var constructionHeuristicPhaseConfig = new ConstructionHeuristicPhaseConfig();
        var listVariableDescriptor = entityDescriptor.getListVariableDescriptor();
        // The phase sorts only the placers it builds; this placer is built here, so it needs the phase's value sorting.
        var phaseConfigPolicy = configPolicy.cloneBuilder()
                .withValueSorterManner(ConstructionHeuristicType.ALLOCATE_ENTITY_FROM_QUEUE.getDefaultValueSorterManner())
                .build();
        constructionHeuristicPhaseConfig
                .setEntityPlacerConfig(DefaultConstructionHeuristicPhaseFactory
                        .buildListVariableQueuedValuePlacerConfig(phaseConfigPolicy, listVariableDescriptor));
        return constructionHeuristicPhaseConfig;
    }

    public void ensurePreviewFeature(PreviewFeature previewFeature) {
        HeuristicConfigPolicy.ensurePreviewFeature(previewFeature, solverConfig.getEnablePreviewFeatureSet());
    }

    // Required for testability as final classes cannot be mocked.
    static class MoveThreadCountResolver {

        protected OptionalInt resolveMoveThreadCount(String moveThreadCount) {
            return resolveMoveThreadCount(moveThreadCount, true);
        }

        protected OptionalInt resolveMoveThreadCount(@Nullable String moveThreadCount, boolean enforceMaximum) {
            var availableProcessorCount = getAvailableProcessors();
            int resolvedMoveThreadCount;
            if (moveThreadCount == null || moveThreadCount.equals(SolverConfig.MOVE_THREAD_COUNT_NONE)) {
                return OptionalInt.empty();
            } else if (moveThreadCount.equals(SolverConfig.MOVE_THREAD_COUNT_AUTO)) {
                // Leave one for the Operating System and 1 for the solver thread, take the rest
                resolvedMoveThreadCount = (availableProcessorCount - 2);
                if (enforceMaximum && resolvedMoveThreadCount > 4) {
                    // A moveThreadCount beyond 4 is currently typically slower
                    resolvedMoveThreadCount = 4;
                }
                if (resolvedMoveThreadCount <= 1) {
                    // Fall back to single threaded solving with no move threads.
                    // To deliberately enforce 1 moveThread, set the moveThreadCount explicitly to 1.
                    return OptionalInt.empty();
                }
            } else {
                resolvedMoveThreadCount = ConfigUtils.resolvePoolSize("moveThreadCount", moveThreadCount,
                        SolverConfig.MOVE_THREAD_COUNT_NONE, SolverConfig.MOVE_THREAD_COUNT_AUTO);
            }
            if (resolvedMoveThreadCount < 1) {
                throw new IllegalArgumentException(
                        "The moveThreadCount (%s) resulted in a resolvedMoveThreadCount (%d) that is lower than 1."
                                .formatted(moveThreadCount, resolvedMoveThreadCount));
            }
            if (resolvedMoveThreadCount > availableProcessorCount) {
                LOGGER.warn(
                        "The resolvedMoveThreadCount ({}) is higher than the availableProcessorCount ({}), which is counter-efficient.",
                        resolvedMoveThreadCount, availableProcessorCount);
                // Still allow it, to reproduce issues of a high-end server machine on a low-end developer machine
            }
            return OptionalInt.of(resolvedMoveThreadCount);
        }

        protected int getAvailableProcessors() {
            return Runtime.getRuntime().availableProcessors();
        }
    }
}
