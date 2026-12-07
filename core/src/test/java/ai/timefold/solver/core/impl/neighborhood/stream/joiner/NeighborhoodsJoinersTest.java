package ai.timefold.solver.core.impl.neighborhood.stream.joiner;

import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.util.Arrays;
import java.util.List;
import java.util.SequencedCollection;
import java.util.function.Function;

import ai.timefold.solver.core.preview.api.neighborhood.stream.joiner.NeighborhoodsJoiners;

import org.junit.jupiter.api.Test;

class NeighborhoodsJoinersTest {

    private static final Function<List<String>, SequencedCollection<String>> COLLECTION = list -> list;
    private static final Function<String, String> VALUE = value -> value;

    private static List<String> list(String... values) {
        return Arrays.asList(values);
    }

    @Test
    void containing() {
        var joiner = (DefaultBiNeighborhoodsJoiner<List<String>, String>) NeighborhoodsJoiners.containing(COLLECTION, VALUE);
        assertSoftly(softly -> {
            softly.assertThat(joiner.matches(list("A", "B"), "A")).isTrue();
            softly.assertThat(joiner.matches(list("A"), "A")).isTrue();
            softly.assertThat(joiner.matches(list("X", "Y"), "A")).isFalse();
            softly.assertThat(joiner.matches(list(), "A")).isFalse();
            softly.assertThat(joiner.matches(list("A", "B"), null)).isFalse();
            softly.assertThat(joiner.matches(list(), null)).isFalse();
        });
    }

    @Test
    void containedIn() {
        var joiner = (DefaultBiNeighborhoodsJoiner<String, List<String>>) NeighborhoodsJoiners.containedIn(VALUE, COLLECTION);
        assertSoftly(softly -> {
            softly.assertThat(joiner.matches("A", list("A", "B"))).isTrue();
            softly.assertThat(joiner.matches("A", list("A"))).isTrue();
            softly.assertThat(joiner.matches("A", list("X", "Y"))).isFalse();
            softly.assertThat(joiner.matches("A", list())).isFalse();
            softly.assertThat(joiner.matches(null, list("A", "B"))).isFalse();
            softly.assertThat(joiner.matches(null, list())).isFalse();
        });
    }

    @Test
    void containingAnyOf() {
        var joiner = (DefaultBiNeighborhoodsJoiner<List<String>, List<String>>) NeighborhoodsJoiners
                .containingAnyOf(COLLECTION, COLLECTION);
        assertSoftly(softly -> {
            softly.assertThat(joiner.matches(list("A", "B"), list("A", "B"))).isTrue();
            softly.assertThat(joiner.matches(list("A", "B"), list("A"))).isTrue();
            softly.assertThat(joiner.matches(list("A"), list("A", "B"))).isTrue();
            softly.assertThat(joiner.matches(list("A", "B"), list("X", "Y"))).isFalse();
            softly.assertThat(joiner.matches(list("A", "B"), list())).isFalse();
            softly.assertThat(joiner.matches(list(), list("A", "B"))).isFalse();
            softly.assertThat(joiner.matches(list(), list())).isFalse();
        });
    }

    @Test
    void containingAnyOfSameMapping() {
        var joiner = (DefaultBiNeighborhoodsJoiner<List<String>, List<String>>) NeighborhoodsJoiners
                .containingAnyOf(COLLECTION);
        assertSoftly(softly -> {
            softly.assertThat(joiner.matches(list("A", "B"), list("B", "C"))).isTrue();
            softly.assertThat(joiner.matches(list("A"), list("B"))).isFalse();
        });
    }

}
