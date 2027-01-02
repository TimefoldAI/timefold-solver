package ai.timefold.solver.core.impl.heuristic.selector.value.decorator;

import static org.assertj.core.api.Assertions.assertThat;

import ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType;
import ai.timefold.solver.core.impl.heuristic.selector.SelectorTestUtils;
import ai.timefold.solver.core.testdomain.TestdataEntity;
import ai.timefold.solver.core.testdomain.TestdataValue;

import org.junit.jupiter.api.Test;

class ProbabilityValueSelectorTest {

    @Test
    void isNeverEnding() {
        var childValueSelector = SelectorTestUtils.mockIterableValueSelector(TestdataEntity.class, "value",
                new TestdataValue("v1"), new TestdataValue("v2"));
        var selector = new ProbabilityValueSelector<>(childValueSelector, SelectionCacheType.PHASE,
                (scoreDirector, value) -> 1.0);
        assertThat(selector.isNeverEnding()).isTrue();
    }

}
