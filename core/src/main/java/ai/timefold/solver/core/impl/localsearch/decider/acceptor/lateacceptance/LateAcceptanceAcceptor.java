package ai.timefold.solver.core.impl.localsearch.decider.acceptor.lateacceptance;

import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.impl.localsearch.decider.acceptor.AbstractAcceptor;
import ai.timefold.solver.core.impl.localsearch.scope.LocalSearchMoveScope;
import ai.timefold.solver.core.impl.localsearch.scope.LocalSearchPhaseScope;
import ai.timefold.solver.core.impl.localsearch.scope.LocalSearchStepScope;
import ai.timefold.solver.core.impl.score.director.InnerScore;

public class LateAcceptanceAcceptor<Solution_> extends AbstractAcceptor<Solution_> {

    protected int lateAcceptanceSize = -1;
    protected boolean hillClimbingEnabled = true;

    private boolean outlierShiftEnabled = false;
    private int outlierShiftCount = 0;

    private LateAcceptanceScoreBuffer scoreBuffer;
    private LevelScoreState<Solution_> bestScoreState;
    @SuppressWarnings("rawtypes")
    private StepGainLimiter stepGainLimiter;
    @SuppressWarnings("rawtypes")
    private InnerScore previousStepScore;

    public void setLateAcceptanceSize(int lateAcceptanceSize) {
        this.lateAcceptanceSize = lateAcceptanceSize;
    }

    public boolean isOutlierShiftEnabled() {
        return outlierShiftEnabled;
    }

    /**
     * @param outlierShiftEnabled true to shift the late scores when one step improves the last score level
     *        by much more than the recent steps did
     */
    public void setOutlierShiftEnabled(boolean outlierShiftEnabled) {
        this.outlierShiftEnabled = outlierShiftEnabled;
    }

    /**
     * @return the number of times the late scores were shifted in the current or last phase
     */
    int getOutlierShiftCount() {
        return outlierShiftCount;
    }

    public void setHillClimbingEnabled(boolean hillClimbingEnabled) {
        this.hillClimbingEnabled = hillClimbingEnabled;
    }

    // ************************************************************************
    // Worker methods
    // ************************************************************************

    @Override
    public void phaseStarted(LocalSearchPhaseScope<Solution_> phaseScope) {
        super.phaseStarted(phaseScope);
        validate();
        var initialScore = phaseScope.getBestScore();
        scoreBuffer = new LateAcceptanceScoreBuffer(lateAcceptanceSize, initialScore);
        var scoreDefinition = phaseScope.getSolverScope().getScoreDefinition();
        bestScoreState = scoreDefinition.getLevelsSize() > 1 ? new DefaultLevelScoreState<>(initialScore, scoreDefinition)
                : new NoOpLevelScoreState<>();
        var experimentEnabled = outlierShiftEnabled || Boolean.getBoolean("timefold.experiment.lateAcceptanceOutlierShift");
        logger.info("EXPERIMENT Late Acceptance outlier shift enabled ({}), lateAcceptanceSize ({}).", experimentEnabled,
                lateAcceptanceSize);
        stepGainLimiter = experimentEnabled ? new StepGainLimiter<>(lateAcceptanceSize) : null;
        previousStepScore = initialScore;
        outlierShiftCount = 0;
    }

    private void validate() {
        if (lateAcceptanceSize <= 0) {
            throw new IllegalArgumentException(
                    "The lateAcceptanceSize (%d) cannot be negative or zero.".formatted(lateAcceptanceSize));
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public boolean isStructurallyValidSolutionAccepted(LocalSearchMoveScope<Solution_> moveScope) {
        var moveScore = (InnerScore) moveScope.getScore();
        var lateScore = scoreBuffer.getCurrent();
        if (moveScore.compareTo(lateScore) >= 0) {
            return true;
        }
        if (hillClimbingEnabled) {
            var lastStepScore = moveScope.getStepScope().getPhaseScope()
                    .getLastCompletedStepScope().getScore();
            return moveScore.compareTo(lastStepScore) >= 0;
        }
        return false;
    }

    @Override
    public void stepStarted(LocalSearchStepScope<Solution_> stepScope) {
        super.stepStarted(stepScope);
        bestScoreState.update(stepScope);
    }

    @Override
    public void stepEnded(LocalSearchStepScope<Solution_> stepScope) {
        super.stepEnded(stepScope);
        if (stepGainLimiter != null) {
            shiftOnOutlierGain(stepScope.getScore());
        }
        scoreBuffer.update(stepScope.getScore());
        if (bestScoreState.isNonDominatedLevelChanged(stepScope)) {
            scoreBuffer.tryReset(stepScope.getPhaseScope().getBestScore());
        }
    }

    /**
     * Runs before the step score enters the buffer, so only the older late scores move.
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void shiftOnOutlierGain(InnerScore stepScore) {
        var excess = (Score) stepGainLimiter.findExcess(previousStepScore, stepScore);
        if (excess != null) {
            scoreBuffer.shift(excess);
            outlierShiftCount++;
            logger.info("EXPERIMENT Late scores shifted by ({}) at step score ({}), shift count ({}).", excess, stepScore,
                    outlierShiftCount);
        }
        previousStepScore = stepScore;
    }

    @Override
    public void phaseEnded(LocalSearchPhaseScope<Solution_> phaseScope) {
        super.phaseEnded(phaseScope);
        if (stepGainLimiter != null) {
            logger.debug("Late Acceptance shifted its late scores ({}) times in this phase.", outlierShiftCount);
        }
        scoreBuffer = null;
        bestScoreState = null;
        stepGainLimiter = null;
        previousStepScore = null;
    }

    protected <Score_ extends Score<Score_>> InnerScore<Score_> getScore(int i) {
        return scoreBuffer.get(i);
    }

}
