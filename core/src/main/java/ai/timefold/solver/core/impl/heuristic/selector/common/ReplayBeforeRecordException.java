package ai.timefold.solver.core.impl.heuristic.selector.common;

/**
 * Thrown when a mimic replaying selector is read before its recorder has selected anything in the current step.
 */
public final class ReplayBeforeRecordException extends IllegalStateException {

    public ReplayBeforeRecordException(Object replayingSelector, Object recorder) {
        super("""
                The selector (%s) replays the selector (%s), but that selector has not selected anything yet in this step.
                A replaying selector only has a value after the selector it replays selects one.
                This happens when a selector with a cacheType, a sorter, shuffling, probability or a pillar selector \
                reads the replaying selector at the start of a step or phase, \
                or when the replaying selector comes before the selector it replays.
                Maybe set the cacheType on a selector that contains both, or remove it from the selectors between them."""
                .formatted(replayingSelector, recorder));
    }

}
