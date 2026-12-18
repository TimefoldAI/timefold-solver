package ai.timefold.solver.core.impl.localsearch.decider.acceptor;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import ai.timefold.solver.core.config.localsearch.decider.acceptor.AcceptorType;
import ai.timefold.solver.core.config.localsearch.decider.acceptor.LocalSearchAcceptorConfig;
import ai.timefold.solver.core.config.localsearch.decider.acceptor.stepcountinghillclimbing.StepCountingHillClimbingType;
import ai.timefold.solver.core.config.solver.EnvironmentMode;
import ai.timefold.solver.core.config.solver.PreviewFeature;
import ai.timefold.solver.core.impl.heuristic.HeuristicConfigPolicy;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.greatdeluge.GreatDelugeAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.hillclimbing.HillClimbingAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.lateacceptance.DiversifiedLateAcceptanceAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.lateacceptance.LateAcceptanceAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.simulatedannealing.SimulatedAnnealingAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.stepcountinghillclimbing.StepCountingHillClimbingAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.AbstractTabuAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.EntityTabuAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.MoveTabuAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.ValueTabuAcceptor;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.size.EntityRatioTabuSizeStrategy;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.tabu.size.FixedTabuSizeStrategy;

public class AcceptorFactory<Solution_> {

    // Based on Tomas Muller's work. TODO Confirm with benchmark across our examples/datasets
    private static final double DEFAULT_WATER_LEVEL_INCREMENT_RATIO = 0.00_000_005;

    public static <Solution_> AcceptorFactory<Solution_> create(LocalSearchAcceptorConfig acceptorConfig) {
        return new AcceptorFactory<>(acceptorConfig);
    }

    private final LocalSearchAcceptorConfig acceptorConfig;

    public AcceptorFactory(LocalSearchAcceptorConfig acceptorConfig) {
        this.acceptorConfig = acceptorConfig;
    }

    public Acceptor<Solution_> buildAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        List<Acceptor<Solution_>> acceptorList = Stream.of(
                buildHillClimbingAcceptor(),
                buildStepCountingHillClimbingAcceptor(),
                buildEntityTabuAcceptor(configPolicy),
                buildValueTabuAcceptor(configPolicy),
                buildMoveTabuAcceptor(configPolicy),
                buildSimulatedAnnealingAcceptor(configPolicy),
                buildLateAcceptanceAcceptor(configPolicy),
                buildDiversifiedLateAcceptanceAcceptor(configPolicy),
                buildGreatDelugeAcceptor(configPolicy))
                .filter(Objects::nonNull)
                .map(a -> (Acceptor<Solution_>) a)
                .toList();

        if (acceptorList.size() == 1) {
            return acceptorList.getFirst();
        } else if (acceptorList.size() > 1) {
            return new CompositeAcceptor<>(acceptorList);
        } else {
            throw new IllegalArgumentException("""
                    The acceptor does not specify any acceptorType (%s) or other acceptor property.
                    For good starting values, see the docs section "Which optimization algorithms should I use?"."""
                    .formatted(acceptorConfig.getAcceptorTypeList()));
        }
    }

    private HillClimbingAcceptor<Solution_> buildHillClimbingAcceptor() {
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.HILL_CLIMBING)) {
            return null;
        }
        return new HillClimbingAcceptor<>();
    }

    private boolean acceptorTypeListsContainsAcceptorType(AcceptorType acceptorType) {
        var acceptorTypeList = acceptorConfig.getAcceptorTypeList();
        return acceptorTypeList != null && acceptorTypeList.contains(acceptorType);
    }

    private StepCountingHillClimbingAcceptor<Solution_> buildStepCountingHillClimbingAcceptor() {
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.STEP_COUNTING_HILL_CLIMBING)
                && acceptorConfig.getStepCountingHillClimbingSize() == null) {
            return null;
        }
        int stepCountingHillClimbingSize_ =
                Objects.requireNonNullElse(acceptorConfig.getStepCountingHillClimbingSize(), 400);
        var stepCountingHillClimbingType_ =
                Objects.requireNonNullElse(acceptorConfig.getStepCountingHillClimbingType(),
                        StepCountingHillClimbingType.STEP);
        return new StepCountingHillClimbingAcceptor<>(stepCountingHillClimbingSize_, stepCountingHillClimbingType_);
    }

    private EntityTabuAcceptor<Solution_> buildEntityTabuAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        var entityTabuSize = acceptorConfig.getEntityTabuSize();
        var entityTabuRatio = acceptorConfig.getEntityTabuRatio();
        var fadingEntityTabuSize = acceptorConfig.getFadingEntityTabuSize();
        var fadingEntityTabuRatio = acceptorConfig.getFadingEntityTabuRatio();
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.ENTITY_TABU) && entityTabuSize == null
                && entityTabuRatio == null && fadingEntityTabuSize == null && fadingEntityTabuRatio == null) {
            return null;
        }
        var acceptor = new EntityTabuAcceptor<Solution_>(configPolicy.getLogIndentation());
        if (entityTabuSize != null) {
            if (entityTabuRatio != null) {
                throw new IllegalArgumentException(
                        "The acceptor cannot have both entityTabuSize (%d) and entityTabuRatio (%f)."
                                .formatted(entityTabuSize, entityTabuRatio));
            }
            acceptor.setTabuSizeStrategy(new FixedTabuSizeStrategy<>(entityTabuSize));
        } else if (entityTabuRatio != null) {
            acceptor.setTabuSizeStrategy(new EntityRatioTabuSizeStrategy<>(entityTabuRatio));
        } else if (fadingEntityTabuSize == null && fadingEntityTabuRatio == null) {
            acceptor.setTabuSizeStrategy(new EntityRatioTabuSizeStrategy<>(0.1));
        }
        if (fadingEntityTabuSize != null) {
            if (fadingEntityTabuRatio != null) {
                throw new IllegalArgumentException(
                        "The acceptor cannot have both fadingEntityTabuSize (%d) and fadingEntityTabuRatio (%f)."
                                .formatted(fadingEntityTabuSize, fadingEntityTabuRatio));
            }
            acceptor.setFadingTabuSizeStrategy(new FixedTabuSizeStrategy<>(fadingEntityTabuSize));
        } else if (fadingEntityTabuRatio != null) {
            acceptor.setFadingTabuSizeStrategy(new EntityRatioTabuSizeStrategy<>(fadingEntityTabuRatio));
        }
        acceptor.enableAssertions(configPolicy.getEnvironmentMode());
        return acceptor;
    }

    private ValueTabuAcceptor<Solution_> buildValueTabuAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        var valueTabuSize = acceptorConfig.getValueTabuSize();
        var fadingValueTabuSize = acceptorConfig.getFadingValueTabuSize();
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.VALUE_TABU) && valueTabuSize == null
                && fadingValueTabuSize == null) {
            return null;
        }
        if (valueTabuSize == null && fadingValueTabuSize == null) {
            throw new IllegalArgumentException(
                    "The acceptorType (%s) requires either valueTabuSize or fadingValueTabuSize to be configured."
                            .formatted(AcceptorType.VALUE_TABU));
        }
        var acceptor = new ValueTabuAcceptor<Solution_>(configPolicy.getLogIndentation());
        configureFixedSizeTabuAcceptor(acceptor, configPolicy.getEnvironmentMode(), valueTabuSize, fadingValueTabuSize);
        return acceptor;
    }

    private static <Solution_> void configureFixedSizeTabuAcceptor(AbstractTabuAcceptor<Solution_> acceptor,
            EnvironmentMode environmentMode, Integer tabuSize, Integer fadingTabuSize) {
        if (tabuSize != null) {
            acceptor.setTabuSizeStrategy(new FixedTabuSizeStrategy<>(tabuSize));
        }
        if (fadingTabuSize != null) {
            acceptor.setFadingTabuSizeStrategy(new FixedTabuSizeStrategy<>(fadingTabuSize));
        }
        acceptor.enableAssertions(environmentMode);
    }

    private MoveTabuAcceptor<Solution_> buildMoveTabuAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        var moveTabuSize = acceptorConfig.getMoveTabuSize();
        var fadingMoveTabuSize = acceptorConfig.getFadingMoveTabuSize();
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.MOVE_TABU) && moveTabuSize == null
                && fadingMoveTabuSize == null) {
            return null;
        }
        if (moveTabuSize == null && fadingMoveTabuSize == null) {
            throw new IllegalArgumentException(
                    "The acceptorType (%s) requires either moveTabuSize or fadingMoveTabuSize to be configured."
                            .formatted(AcceptorType.MOVE_TABU));
        }
        var acceptor = new MoveTabuAcceptor<Solution_>(configPolicy.getLogIndentation());
        configureFixedSizeTabuAcceptor(acceptor, configPolicy.getEnvironmentMode(), moveTabuSize, fadingMoveTabuSize);
        return acceptor;
    }

    private SimulatedAnnealingAcceptor<Solution_>
            buildSimulatedAnnealingAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.SIMULATED_ANNEALING)
                && acceptorConfig.getSimulatedAnnealingStartingTemperature() == null) {
            return null;
        }
        var acceptor = new SimulatedAnnealingAcceptor<Solution_>();
        if (acceptorConfig.getSimulatedAnnealingStartingTemperature() == null) {
            // TODO Support SA without a parameter
            throw new IllegalArgumentException(
                    "The acceptorType (%s) requires non-null acceptorConfig.getSimulatedAnnealingStartingTemperature()."
                            .formatted(AcceptorType.SIMULATED_ANNEALING));
        }
        acceptor.setStartingTemperature(
                configPolicy.getScoreDefinition().parseScore(acceptorConfig.getSimulatedAnnealingStartingTemperature()));
        return acceptor;
    }

    private LateAcceptanceAcceptor<Solution_> buildLateAcceptanceAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        var hasLA = acceptorTypeListsContainsAcceptorType(AcceptorType.LATE_ACCEPTANCE);
        var hasDLAS = acceptorTypeListsContainsAcceptorType(AcceptorType.DIVERSIFIED_LATE_ACCEPTANCE);
        var hasSetting = acceptorConfig.getLateAcceptanceSize() != null;
        if ((!hasLA && !hasSetting) || (hasSetting && !hasLA && hasDLAS)) {
            return null;
        }
        var acceptor = new LateAcceptanceAcceptor<Solution_>();
        acceptor.setLateAcceptanceSize(Objects.requireNonNullElse(acceptorConfig.getLateAcceptanceSize(), 400));
        acceptor.setOutlierShiftEnabled(configPolicy.isPreviewFeatureEnabled(PreviewFeature.LATE_ACCEPTANCE_OUTLIER_SHIFT));
        return acceptor;
    }

    private DiversifiedLateAcceptanceAcceptor<Solution_>
            buildDiversifiedLateAcceptanceAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.DIVERSIFIED_LATE_ACCEPTANCE)) {
            return null;
        }
        configPolicy.ensurePreviewFeature(PreviewFeature.DIVERSIFIED_LATE_ACCEPTANCE);
        var acceptor = new DiversifiedLateAcceptanceAcceptor<Solution_>();
        acceptor.setLateAcceptanceSize(Objects.requireNonNullElse(acceptorConfig.getLateAcceptanceSize(), 5));
        return acceptor;
    }

    private GreatDelugeAcceptor<Solution_> buildGreatDelugeAcceptor(HeuristicConfigPolicy<Solution_> configPolicy) {
        if (!acceptorTypeListsContainsAcceptorType(AcceptorType.GREAT_DELUGE)
                && acceptorConfig.getGreatDelugeWaterLevelIncrementScore() == null
                && acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() == null) {
            return null;
        }
        var acceptor = new GreatDelugeAcceptor<Solution_>();
        if (acceptorConfig.getGreatDelugeWaterLevelIncrementScore() != null) {
            if (acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() != null) {
                throw new IllegalArgumentException("""
                        The acceptor cannot have both acceptorConfig.getGreatDelugeWaterLevelIncrementScore() (%s) \
                        and acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() (%s)."""
                        .formatted(acceptorConfig.getGreatDelugeWaterLevelIncrementScore(),
                                acceptorConfig.getGreatDelugeWaterLevelIncrementRatio()));
            }
            acceptor.setWaterLevelIncrementScore(
                    configPolicy.getScoreDefinition().parseScore(acceptorConfig.getGreatDelugeWaterLevelIncrementScore()));
        } else if (acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() != null) {
            if (acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() <= 0.0) {
                throw new IllegalArgumentException("""
                        The acceptorConfig.getGreatDelugeWaterLevelIncrementRatio() (%s) must be positive \
                        because the water level should increase."""
                        .formatted(acceptorConfig.getGreatDelugeWaterLevelIncrementRatio()));
            }
            acceptor.setWaterLevelIncrementRatio(acceptorConfig.getGreatDelugeWaterLevelIncrementRatio());
        } else {
            acceptor.setWaterLevelIncrementRatio(DEFAULT_WATER_LEVEL_INCREMENT_RATIO);
        }
        return acceptor;
    }
}
