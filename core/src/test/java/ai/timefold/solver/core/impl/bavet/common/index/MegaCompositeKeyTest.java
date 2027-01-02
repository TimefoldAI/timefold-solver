package ai.timefold.solver.core.impl.bavet.common.index;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MegaCompositeKeyTest {

    @Test
    void comparesPartsWithEquals() {
        var array = new int[] { 1 };
        assertThat(new MegaCompositeKey(array, "a", "b"))
                .isEqualTo(new MegaCompositeKey(array, "a", "b"))
                .hasSameHashCodeAs(new MegaCompositeKey(array, "a", "b"));
        // Arrays use identity in equals(), so a copy with the same contents is another key.
        assertThat(new MegaCompositeKey(array, "a", "b")).isNotEqualTo(new MegaCompositeKey(new int[] { 1 }, "a", "b"));
    }

}
