package ai.timefold.solver.core.impl.heuristic.selector;

import ai.timefold.solver.core.config.heuristic.selector.SelectorConfig;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType;
import ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder;
import ai.timefold.solver.core.impl.AbstractFromConfigFactory;
import ai.timefold.solver.core.impl.heuristic.HeuristicConfigPolicy;

public abstract class AbstractSelectorFactory<Solution_, SelectorConfig_ extends SelectorConfig<SelectorConfig_>>
        extends AbstractFromConfigFactory<Solution_, SelectorConfig_> {

    protected AbstractSelectorFactory(SelectorConfig_ selectorConfig) {
        super(selectorConfig);
    }

    /**
     * A cache fills at the start of a step or phase.
     * A replaying selector under that cache only has a value if its recorder is iterated inside the same cache.
     */
    public static void validateMimicReplayingCache(HeuristicConfigPolicy<?> configPolicy, SelectorConfig<?> config,
            String mimicSelectorRef, Object mimicRecorder, SelectionCacheType minimumCacheType) {
        if (mimicRecorder == null || minimumCacheType.isNotCached()) {
            return;
        }
        var recorderCacheType = configPolicy.getMimicRecorderCacheType(mimicRecorder);
        // shortcut: compares cache levels, not cache instances; a recorder and its replay under two different caches
        // of the same level pass. Track the cache instance if such a configuration needs a fail-fast.
        if (recorderCacheType != null && recorderCacheType != minimumCacheType) {
            throw new IllegalArgumentException("""
                    The selectorConfig (%s) with mimicSelectorRef (%s) is under a cached selector (minimumCacheType %s), \
                    but its recorder is not under the same cache (minimumCacheType %s).
                    A replaying selector only has a value after its recorder selects one, which happens after the cache fills.
                    Maybe set the cacheType on a selector that contains both the recorder and the replaying selector."""
                    .formatted(config, mimicSelectorRef, minimumCacheType, recorderCacheType));
        }
    }

    protected void validateCacheTypeVersusSelectionOrder(SelectionCacheType resolvedCacheType,
            SelectionOrder resolvedSelectionOrder, boolean hasEntityRange) {
        switch (resolvedSelectionOrder) {
            case INHERIT:
                throw new IllegalArgumentException(
                        "The moveSelectorConfig (%s) has a resolvedSelectionOrder (%s) which should have been resolved by now."
                                .formatted(config, resolvedSelectionOrder));
            case ORIGINAL, RANDOM:
                break;
            case SORTED: {
                if (resolvedCacheType.isNotCached()) {
                    throw new IllegalArgumentException(
                            "The moveSelectorConfig (%s) has a resolvedSelectionOrder (%s) which does not support the resolvedCacheType (%s)."
                                    .formatted(config, resolvedSelectionOrder, resolvedCacheType));
                }
                if (hasEntityRange && resolvedCacheType != SelectionCacheType.STEP) {
                    throw new IllegalArgumentException(
                            """
                                    The moveSelectorConfig (%s) has a resolvedSelectionOrder (%s) which does not support the resolvedCacheType (%s).
                                    Maybe set the "cacheType" to STEP."""
                                    .formatted(config, resolvedSelectionOrder, resolvedCacheType));
                }
                break;
            }
            case SHUFFLED, PROBABILISTIC:
                if (resolvedCacheType.isNotCached()) {
                    throw new IllegalArgumentException(
                            "The moveSelectorConfig (%s) has a resolvedSelectionOrder (%s) which does not support the resolvedCacheType (%s)."
                                    .formatted(config, resolvedSelectionOrder, resolvedCacheType));
                }
                break;
            default:
                throw new IllegalStateException(
                        "The resolvedSelectionOrder (%s) is not implemented.".formatted(resolvedSelectionOrder));
        }
    }
}
