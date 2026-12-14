package ai.timefold.solver.core.impl.heuristic.selector.move;

import ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder;
import ai.timefold.solver.core.config.heuristic.selector.common.decorator.SelectionSorterOrder;
import ai.timefold.solver.core.config.heuristic.selector.move.MoveSelectorConfig;
import ai.timefold.solver.core.config.util.ConfigUtils;
import ai.timefold.solver.core.impl.heuristic.HeuristicConfigPolicy;
import ai.timefold.solver.core.impl.heuristic.selector.AbstractSelectorFactory;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorFactorySelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorSelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionFilter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionProbabilityWeightFactory;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.CachingMoveSelector;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.FilteringMoveSelector;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.ProbabilityMoveSelector;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.SelectedCountLimitMoveSelector;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.ShufflingMoveSelector;
import ai.timefold.solver.core.impl.heuristic.selector.move.decorator.SortingMoveSelector;
import ai.timefold.solver.core.preview.api.move.Move;

public abstract class AbstractMoveSelectorFactory<Solution_, MoveSelectorConfig_ extends MoveSelectorConfig<MoveSelectorConfig_>>
        extends AbstractSelectorFactory<Solution_, MoveSelectorConfig_> implements MoveSelectorFactory<Solution_> {

    public AbstractMoveSelectorFactory(MoveSelectorConfig_ moveSelectorConfig) {
        super(moveSelectorConfig);
    }

    /**
     * Builds a base {@link MoveSelector} without any advanced capabilities (filtering, sorting, ...).
     *
     * @param configPolicy never null
     * @param minimumCacheType never null, If caching is used (different from {@link SelectionCacheType#JUST_IN_TIME}),
     *        then it should be at least this {@link SelectionCacheType} because an ancestor already uses such caching
     *        and less would be pointless.
     * @param randomSelection true is equivalent to {@link SelectionOrder#RANDOM},
     *        false is equivalent to {@link SelectionOrder#ORIGINAL}
     * @return never null
     */
    protected abstract MoveSelector<Solution_> buildBaseMoveSelector(HeuristicConfigPolicy<Solution_> configPolicy,
            SelectionCacheType minimumCacheType, boolean randomSelection);

    /**
     * {@inheritDoc}
     */
    @Override
    public MoveSelector<Solution_> buildMoveSelector(HeuristicConfigPolicy<Solution_> configPolicy,
            SelectionCacheType minimumCacheType, SelectionOrder inheritedSelectionOrder, boolean skipNonDoableMoves) {
        MoveSelectorConfig<?> unfoldedMoveSelectorConfig = buildUnfoldedMoveSelectorConfig(configPolicy);
        if (unfoldedMoveSelectorConfig != null) {
            return buildMoveSelector(configPolicy, unfoldedMoveSelectorConfig, minimumCacheType, inheritedSelectionOrder,
                    skipNonDoableMoves);
        }

        SelectionCacheType resolvedCacheType = SelectionCacheType.resolve(config.getCacheType(), minimumCacheType);
        SelectionOrder resolvedSelectionOrder = SelectionOrder.resolve(config.getSelectionOrder(), inheritedSelectionOrder);

        validateCacheTypeVersusSelectionOrder(resolvedCacheType, resolvedSelectionOrder, false);
        validateSorting(resolvedSelectionOrder);
        validateProbability(resolvedSelectionOrder);
        validateSelectedLimit(minimumCacheType);

        boolean randomMoveSelection = determineBaseRandomSelection(resolvedCacheType, resolvedSelectionOrder);
        SelectionCacheType selectionCacheType = SelectionCacheType.max(minimumCacheType, resolvedCacheType);
        var enclosingCacheScope = configPolicy.enterCacheScope(resolvedCacheType.compareTo(minimumCacheType) > 0);
        MoveSelector<Solution_> moveSelector = buildBaseMoveSelector(configPolicy, selectionCacheType, randomMoveSelection);
        validateResolvedCacheType(resolvedCacheType, moveSelector);

        moveSelector = applyFiltering(moveSelector, skipNonDoableMoves);
        moveSelector = applySorting(resolvedCacheType, resolvedSelectionOrder, moveSelector);
        moveSelector = applyProbability(resolvedCacheType, resolvedSelectionOrder, moveSelector);
        moveSelector = applyShuffling(resolvedCacheType, resolvedSelectionOrder, moveSelector);
        moveSelector = applyCaching(resolvedCacheType, resolvedSelectionOrder, moveSelector);
        moveSelector = applySelectedLimit(moveSelector);
        configPolicy.restoreCacheScope(enclosingCacheScope);
        return moveSelector;
    }

    protected MoveSelector<Solution_> buildMoveSelector(HeuristicConfigPolicy<Solution_> configPolicy,
            MoveSelectorConfig<?> moveSelectorConfig, SelectionCacheType minimumCacheType,
            SelectionOrder inheritedSelectionOrder, boolean skipNonDoableMoves) {
        return MoveSelectorFactory.<Solution_> create(moveSelectorConfig).buildMoveSelector(configPolicy, minimumCacheType,
                inheritedSelectionOrder, skipNonDoableMoves);
    }

    /**
     * To provide unfolded MoveSelectorConfig, override this method in a subclass.
     *
     * @param configPolicy never null
     * @return null if no unfolding is needed
     */
    protected MoveSelectorConfig<?> buildUnfoldedMoveSelectorConfig(HeuristicConfigPolicy<Solution_> configPolicy) {
        return null;
    }

    protected static <T> T checkUnfolded(String configPropertyName, T configProperty) {
        if (configProperty == null) {
            throw new IllegalStateException("The %s (%s) should haven been initialized during unfolding."
                    .formatted(configPropertyName, configProperty));
        }
        return configProperty;
    }

    private void validateResolvedCacheType(SelectionCacheType resolvedCacheType, MoveSelector<Solution_> moveSelector) {
        if (!moveSelector.supportsPhaseAndSolverCaching() && resolvedCacheType.compareTo(SelectionCacheType.PHASE) >= 0) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (" + config + ") has a resolvedCacheType (" + resolvedCacheType
                            + ") that is not supported.\n" + "Maybe don't use a <cacheType> on this type of moveSelector.");
        }
    }

    protected boolean determineBaseRandomSelection(SelectionCacheType resolvedCacheType,
            SelectionOrder resolvedSelectionOrder) {
        return switch (resolvedSelectionOrder) {
            case ORIGINAL, SORTED, SHUFFLED, PROBABILISTIC ->
                // baseValueSelector and lower should be ORIGINAL if they are going to get cached completely
                false;
            case RANDOM ->
                // Predict if caching will occur
                resolvedCacheType.isNotCached() || isBaseInherentlyCached() && config.getFilterClass() == null;
            default ->
                throw new IllegalStateException("The selectionOrder (" + resolvedSelectionOrder + ") is not implemented.");
        };
    }

    protected boolean isBaseInherentlyCached() {
        return false;
    }

    private MoveSelector<Solution_> applyFiltering(MoveSelector<Solution_> moveSelector, boolean skipNonDoableMoves) {
        /*
         * Do not filter out pointless moves in Construction Heuristics and Exhaustive Search,
         * because the original value of the entity is irrelevant.
         * If the original value is null and the variable allows unassigned values,
         * the change move to null must be done too.
         */
        SelectionFilter<Solution_, Move<Solution_>> baseFilter = skipNonDoableMoves ? DoableMoveSelectionFilter.INSTANCE : null;
        var filterClass = config.getFilterClass();
        if (filterClass != null) {
            SelectionFilter<Solution_, Move<Solution_>> selectionFilter =
                    ConfigUtils.newInstance(config, "filterClass", filterClass);
            SelectionFilter<Solution_, Move<Solution_>> finalFilter =
                    baseFilter == null ? selectionFilter : SelectionFilter.compose(baseFilter, selectionFilter);
            return FilteringMoveSelector.of(moveSelector, finalFilter);
        } else if (baseFilter != null) {
            return FilteringMoveSelector.of(moveSelector, baseFilter);
        } else {
            return moveSelector;
        }
    }

    protected void validateSorting(SelectionOrder resolvedSelectionOrder) {
        var comparatorClass = config.getComparatorClass();
        var comparatorFactoryClass = config.getComparatorFactoryClass();
        if ((comparatorClass != null || comparatorFactoryClass != null || config.getSorterOrder() != null
                || config.getSorterClass() != null) && resolvedSelectionOrder != SelectionOrder.SORTED) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) with comparatorClass (%s) and comparatorFactoryClass (%s) and sorterOrder (%s) and sorterClass (%s) has a resolvedSelectionOrder (%s) that is not %s."
                            .formatted(config, comparatorClass, comparatorFactoryClass, config.getSorterOrder(),
                                    config.getSorterClass(), resolvedSelectionOrder, SelectionOrder.SORTED));
        }
        if (comparatorClass != null && comparatorFactoryClass != null) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) has both a comparatorClass (%s) and a comparatorFactoryClass (%s)."
                            .formatted(config, comparatorClass, comparatorFactoryClass));
        }
        if (comparatorClass != null && config.getSorterClass() != null) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) has both a comparatorClass (%s) and a sorterClass (%s).".formatted(config,
                            comparatorClass, config.getSorterClass()));
        }
        if (comparatorFactoryClass != null && config.getSorterClass() != null) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) has both a comparatorFactoryClass (%s) and a sorterClass (%s)."
                            .formatted(config, comparatorFactoryClass, config.getSorterClass()));
        }
        if (config.getSorterClass() != null && config.getSorterOrder() != null) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) with sorterClass (%s) has a non-null sorterOrder (%s).".formatted(config,
                            config.getSorterClass(), config.getSorterOrder()));
        }
    }

    protected MoveSelector<Solution_> applySorting(SelectionCacheType resolvedCacheType, SelectionOrder resolvedSelectionOrder,
            MoveSelector<Solution_> moveSelector) {
        if (resolvedSelectionOrder == SelectionOrder.SORTED) {
            SelectionSorter<Solution_, Move<Solution_>> sorter;
            var comparatorClass = config.getComparatorClass();
            var comparatorFactoryClass = config.getComparatorFactoryClass();
            var sorterClass = config.getSorterClass();
            if (comparatorClass != null) {
                var sorterComparator = ConfigUtils.newInstance(config, "comparatorClass", comparatorClass);
                sorter = new ComparatorSelectionSorter<>(sorterComparator,
                        SelectionSorterOrder.resolve(config.getSorterOrder()));
            } else if (comparatorFactoryClass != null) {
                var comparatorFactory = ConfigUtils.newInstance(config, "comparatorFactoryClass", comparatorFactoryClass);
                sorter = new ComparatorFactorySelectionSorter<>(comparatorFactory,
                        SelectionSorterOrder.resolve(config.getSorterOrder()));
            } else if (sorterClass != null) {
                sorter = ConfigUtils.newInstance(config, "sorterClass", sorterClass);
            } else {
                throw new IllegalArgumentException(
                        "The moveSelectorConfig (%s) with resolvedSelectionOrder (%s) needs a comparatorClass (%s) or a comparatorFactoryClass (%s) or a sorterClass (%s)."
                                .formatted(config, resolvedSelectionOrder, comparatorClass, comparatorFactoryClass,
                                        sorterClass));
            }
            moveSelector = new SortingMoveSelector<>(moveSelector, resolvedCacheType, sorter);
        }
        return moveSelector;
    }

    private void validateProbability(SelectionOrder resolvedSelectionOrder) {
        var probabilityWeightFactoryClass = config.getProbabilityWeightFactoryClass();
        if (probabilityWeightFactoryClass != null && resolvedSelectionOrder != SelectionOrder.PROBABILISTIC) {
            throw new IllegalArgumentException(
                    "The moveSelectorConfig (%s) with probabilityWeightFactoryClass (%s) has a resolvedSelectionOrder (%s) that is not %s."
                            .formatted(config, probabilityWeightFactoryClass, resolvedSelectionOrder,
                                    SelectionOrder.PROBABILISTIC));
        }
    }

    private MoveSelector<Solution_> applyProbability(SelectionCacheType resolvedCacheType,
            SelectionOrder resolvedSelectionOrder, MoveSelector<Solution_> moveSelector) {
        if (resolvedSelectionOrder == SelectionOrder.PROBABILISTIC) {
            var probabilityWeightFactoryClass = config.getProbabilityWeightFactoryClass();
            if (probabilityWeightFactoryClass == null) {
                throw new IllegalArgumentException(
                        "The moveSelectorConfig (%s) with resolvedSelectionOrder (%s) needs a probabilityWeightFactoryClass (%s)."
                                .formatted(config, resolvedSelectionOrder, probabilityWeightFactoryClass));
            }
            SelectionProbabilityWeightFactory<Solution_, Move<Solution_>> probabilityWeightFactory =
                    ConfigUtils.newInstance(config, "probabilityWeightFactoryClass", probabilityWeightFactoryClass);
            moveSelector = new ProbabilityMoveSelector<>(moveSelector, resolvedCacheType, probabilityWeightFactory);
        }
        return moveSelector;
    }

    private MoveSelector<Solution_> applyShuffling(SelectionCacheType resolvedCacheType, SelectionOrder resolvedSelectionOrder,
            MoveSelector<Solution_> moveSelector) {
        if (resolvedSelectionOrder == SelectionOrder.SHUFFLED) {
            moveSelector = new ShufflingMoveSelector<>(moveSelector, resolvedCacheType);
        }
        return moveSelector;
    }

    private MoveSelector<Solution_> applyCaching(SelectionCacheType resolvedCacheType, SelectionOrder resolvedSelectionOrder,
            MoveSelector<Solution_> moveSelector) {
        if (resolvedCacheType.isCached() && resolvedCacheType.compareTo(moveSelector.getCacheType()) > 0) {
            moveSelector = new CachingMoveSelector<>(moveSelector, resolvedCacheType,
                    resolvedSelectionOrder.toRandomSelectionBoolean());
        }
        return moveSelector;
    }

    private void validateSelectedLimit(SelectionCacheType minimumCacheType) {
        if (config.getSelectedCountLimit() != null && minimumCacheType.compareTo(SelectionCacheType.JUST_IN_TIME) > 0) {
            throw new IllegalArgumentException("The moveSelectorConfig (" + config + ") with selectedCountLimit ("
                    + config.getSelectedCountLimit() + ") has a minimumCacheType (" + minimumCacheType
                    + ") that is higher than " + SelectionCacheType.JUST_IN_TIME + ".");
        }
    }

    private MoveSelector<Solution_> applySelectedLimit(MoveSelector<Solution_> moveSelector) {
        if (config.getSelectedCountLimit() != null) {
            moveSelector = new SelectedCountLimitMoveSelector<>(moveSelector, config.getSelectedCountLimit());
        }
        return moveSelector;
    }
}
