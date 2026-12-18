package ai.timefold.solver.core.impl.localsearch.decider.acceptor.lateacceptance;

import static org.assertj.core.api.Assertions.assertThat;

import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.impl.score.director.InnerScore;

import org.junit.jupiter.api.Test;

class StepGainLimiterTest {

    private static InnerScore<SimpleScore> simple(int score) {
        return InnerScore.fullyAssigned(SimpleScore.of(score));
    }

    private static InnerScore<HardSoftScore> hardSoft(int hardScore, int softScore) {
        return InnerScore.fullyAssigned(HardSoftScore.of(hardScore, softScore));
    }

    /**
     * Three gains of 10 fill a window of 3, which sets the limit to 100.
     */
    private static StepGainLimiter<SimpleScore> limiterWithLimitOfHundred() {
        var limiter = new StepGainLimiter<SimpleScore>(3);
        limiter.findExcess(simple(-1000), simple(-990));
        limiter.findExcess(simple(-990), simple(-980));
        limiter.findExcess(simple(-980), simple(-970));
        return limiter;
    }

    @Test
    void noExcessBeforeWindowIsFull() {
        var limiter = new StepGainLimiter<SimpleScore>(3);
        assertThat(limiter.findExcess(simple(-1_000_000), simple(-1000))).isNull();
        assertThat(limiter.findExcess(simple(-1000), simple(-990))).isNull();
    }

    @Test
    void gainAboveLimitReturnsExcess() {
        var limiter = limiterWithLimitOfHundred();
        assertThat(limiter.findExcess(simple(-970), simple(-470))).isEqualTo(SimpleScore.of(400));
    }

    @Test
    void gainAtLimitHasNoExcess() {
        var limiter = limiterWithLimitOfHundred();
        assertThat(limiter.findExcess(simple(-970), simple(-870))).isNull();
    }

    @Test
    void worseningStepHasNoExcess() {
        var limiter = limiterWithLimitOfHundred();
        assertThat(limiter.findExcess(simple(-970), simple(-5000))).isNull();
    }

    @Test
    void outlierIsRecordedAsLimit() {
        var limiter = limiterWithLimitOfHundred();
        limiter.findExcess(simple(-970), simple(-470));
        limiter.findExcess(simple(-470), simple(-460));
        limiter.findExcess(simple(-460), simple(-450));
        // The window holds 100, 10 and 10: the new limit is 1000, not 5000.
        assertThat(limiter.findExcess(simple(-450), simple(1550))).isEqualTo(SimpleScore.of(1000));
    }

    @Test
    void gainOnUpperLevelIsIgnored() {
        var limiter = new StepGainLimiter<HardSoftScore>(3);
        limiter.findExcess(hardSoft(-1, -1000), hardSoft(-1, -990));
        limiter.findExcess(hardSoft(-1, -990), hardSoft(-1, -980));
        limiter.findExcess(hardSoft(-1, -980), hardSoft(-1, -970));
        assertThat(limiter.findExcess(hardSoft(-1, -970), hardSoft(0, -470))).isNull();
        assertThat(limiter.findExcess(hardSoft(0, -470), hardSoft(0, 30))).isEqualTo(HardSoftScore.of(0, 400));
    }

    @Test
    void differentUnassignedCountIsIgnored() {
        var limiter = limiterWithLimitOfHundred();
        var previousStepScore = InnerScore.withUnassignedCount(SimpleScore.of(-970), 1);
        assertThat(limiter.findExcess(previousStepScore, simple(-470))).isNull();
    }

}
