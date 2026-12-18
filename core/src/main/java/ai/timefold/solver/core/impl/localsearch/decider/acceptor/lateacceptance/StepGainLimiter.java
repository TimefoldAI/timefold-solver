package ai.timefold.solver.core.impl.localsearch.decider.acceptor.lateacceptance;

import java.util.Arrays;

import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.impl.score.director.InnerScore;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Finds the steps which improve the last score level by much more than the recent steps did.
 * <p>
 * Late Acceptance accepts every move that is not worse than the late score.
 * After one such step, all late scores are far below the step score,
 * and the next steps can undo many small improvements before the late scores catch up.
 * {@link LateAcceptanceAcceptor} uses the excess of such a step to shift the late scores.
 * <p>
 * The limit is a multiple of a high quantile of the last {@code windowSize} gains.
 * It is recomputed each time the window is refilled, and there is no limit before the window is first full.
 * A gain above the limit enters the window as the limit, so one outlier does not raise the next limit.
 */
@NullMarked
final class StepGainLimiter<Score_ extends Score<Score_>> {

    private static final double LIMIT_QUANTILE = 0.95;
    private static final double LIMIT_MULTIPLIER = 10.0;

    private final Score_[] gainArray;
    private static final int LIMIT_REFRESH_INTERVAL = 20;

    private int gainIndex = 0;
    private long gainCount = 0;
    private @Nullable Score_ limit = null;

    @SuppressWarnings("unchecked")
    StepGainLimiter(int windowSize) {
        this.gainArray = (Score_[]) new Score[windowSize];
    }

    /**
     * @return the part of the gain above the limit; null if the step has no gain on the last level only,
     *         or if the gain is within the limit
     */
    @Nullable
    Score_ findExcess(InnerScore<Score_> previousStepScore, InnerScore<Score_> stepScore) {
        var gain = findLastLevelGain(previousStepScore, stepScore);
        if (gain == null) {
            return null;
        }
        var currentLimit = limit;
        if (currentLimit == null || gain.compareTo(currentLimit) <= 0) {
            record(gain);
            return null;
        }
        record(currentLimit);
        return gain.subtract(currentLimit);
    }

    private @Nullable Score_ findLastLevelGain(InnerScore<Score_> previousStepScore, InnerScore<Score_> stepScore) {
        if (previousStepScore.unassignedCount() != stepScore.unassignedCount()
                || previousStepScore.raw().structuralScore() != stepScore.raw().structuralScore()) {
            return null;
        }
        var gain = stepScore.raw().subtract(previousStepScore.raw());
        var levelNumberArray = gain.toLevelNumbers();
        var lastLevelIndex = levelNumberArray.length - 1;
        for (var i = 0; i < lastLevelIndex; i++) {
            if (levelNumberArray[i].doubleValue() != 0.0) {
                return null;
            }
        }
        return levelNumberArray[lastLevelIndex].doubleValue() > 0.0 ? gain : null;
    }

    private void record(Score_ gain) {
        gainArray[gainIndex] = gain;
        gainIndex = (gainIndex + 1) % gainArray.length;
        gainCount++;
        // The first limit exists after a few gains; it is recomputed at the same interval over the gains seen so far.
        if (gainCount % Math.min(LIMIT_REFRESH_INTERVAL, gainArray.length) == 0) {
            var sortedGainArray = Arrays.copyOf(gainArray, (int) Math.min(gainCount, gainArray.length));
            Arrays.sort(sortedGainArray);
            var quantileIndex = Math.min(sortedGainArray.length - 1, (int) (sortedGainArray.length * LIMIT_QUANTILE));
            limit = sortedGainArray[quantileIndex].multiply(LIMIT_MULTIPLIER);
        }
    }

}
