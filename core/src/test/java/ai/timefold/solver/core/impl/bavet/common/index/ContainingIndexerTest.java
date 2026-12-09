package ai.timefold.solver.core.impl.bavet.common.index;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import ai.timefold.solver.core.api.score.stream.Joiners;
import ai.timefold.solver.core.impl.bavet.bi.joiner.DefaultBiJoiner;
import ai.timefold.solver.core.impl.bavet.common.joiner.JoinerType;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.neighborhood.stream.joiner.DefaultBiNeighborhoodsJoiner;
import ai.timefold.solver.core.impl.util.ScalingSequencedSet;

import org.junit.jupiter.api.Test;

class ContainingIndexerTest extends AbstractIndexerTest {

    private final DefaultBiJoiner<TestWorker, TestJob> joiner =
            (DefaultBiJoiner<TestWorker, TestJob>) Joiners.containing(TestWorker::skills, TestJob::skill)
                    .and(Joiners.equal(TestWorker::department, TestJob::department));

    private final DefaultBiNeighborhoodsJoiner<TestWorker, TestJob> randomAccessSingleJoiner =
            new DefaultBiNeighborhoodsJoiner<>(TestWorker::skills, JoinerType.CONTAINING, TestJob::skill);

    @Test
    void isRemovable() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);

        assertThat(indexer.isRemovable()).isTrue();

        putTuple(indexer, List.of(), "1");

        assertThat(indexer.isRemovable()).isFalse();
    }

    @Test
    void size() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);

        assertSize(indexer, "X", "1").isEqualTo(0);

        putTuple(indexer, List.of("X", "Y"), "1");

        assertSize(indexer, "X", "1").isEqualTo(1);
        assertSize(indexer, "Y", "1").isEqualTo(1);
        assertSize(indexer, "Z", "1").isEqualTo(0);
        assertSize(indexer, "X", "999").isEqualTo(0);

        putTuple(indexer, List.of("X", "Z"), "1");
        putTuple(indexer, List.of("X", "Y"), "2");

        assertSize(indexer, "X", "1").isEqualTo(2);
        assertSize(indexer, "Y", "1").isEqualTo(1);
        assertSize(indexer, "Z", "1").isEqualTo(1);
        assertSize(indexer, "AAA", "1").isEqualTo(0);
        assertSize(indexer, "X", "999").isEqualTo(0);

        putTuple(indexer, List.of(), "1");

        assertSize(indexer, null, "1").isEqualTo(0);
        assertSize(indexer, "X", "1").isEqualTo(2);
    }

    @Test
    void duplicateStoredKeys() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);
        var compositeKey = CompositeKey.ofMany(List.of("X", "X"), "1");
        var ann = UniTuple.of("Ann", 0);
        var annEntry = indexer.put(compositeKey, ann);

        assertSize(indexer, "X", "1").isEqualTo(1);
        assertForEach(indexer, "X", "1").containsExactly(ann);

        indexer.remove(compositeKey, annEntry);
        assertThat(indexer.isRemovable()).isTrue();
        assertSize(indexer, "X", "1").isEqualTo(0);
    }

    @Test
    void duplicateStoredKeysAboveScanThreshold() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);
        var keys = new ArrayList<String>();
        for (var i = 0; i < ScalingSequencedSet.LIST_SIZE_THRESHOLD; i++) {
            keys.add("K" + i);
        }
        keys.add("K0");
        var compositeKey = CompositeKey.ofMany(keys, "1");
        var ann = UniTuple.of("Ann", 0);
        var annEntry = indexer.put(compositeKey, ann);

        assertSize(indexer, "K0", "1").isEqualTo(1);
        assertForEach(indexer, "K0", "1").containsExactly(ann);

        indexer.remove(compositeKey, annEntry);
        assertThat(indexer.isRemovable()).isTrue();
    }

    @Test
    void uniqueRandomIteratorDuplicateStoredKeys() {
        var indexer = new DefaultIndexerFactory<>(randomAccessSingleJoiner).buildIndexer(true);
        var ann = putContainingIndexer(indexer, List.of("X", "X"));

        assertThat(uniqueRandomIterableForQuery(indexer, "X")).containsExactly(ann);
    }

    @Test
    void removeTwice() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);
        var annEntry = indexer.put(CompositeKey.ofMany(List.of("X", "Y"), "1"), UniTuple.of("Ann", 0));

        indexer.remove(CompositeKey.ofMany(List.of("X", "Y"), "1"), annEntry);
        assertThatThrownBy(() -> indexer.remove(CompositeKey.ofMany(List.of("X", "Y"), "1"), annEntry))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void removeLastTupleThenReuseKeys() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);
        var annEntry = indexer.put(CompositeKey.ofMany(List.of("X", "Y"), "1"), UniTuple.of("Ann", 0));

        indexer.remove(CompositeKey.ofMany(List.of("X", "Y"), "1"), annEntry);
        assertSize(indexer, "X", "1").isEqualTo(0);
        assertSize(indexer, "Y", "1").isEqualTo(0);
        assertThat(indexer.isRemovable()).isTrue();

        // The keys are usable again after their downstream indexers were dropped.
        indexer.put(CompositeKey.ofMany(List.of("X", "Y"), "1"), UniTuple.of("Beth", 0));
        assertSize(indexer, "X", "1").isEqualTo(1);
        assertSize(indexer, "Y", "1").isEqualTo(1);
    }

    @Test
    void forEach() {
        var indexer = new DefaultIndexerFactory<>(joiner).buildIndexer(true);

        var annXY1 = putTuple(indexer, List.of("X", "Y"), "1");
        var bethXZ1 = putTuple(indexer, List.of("X", "Z"), "1");
        var carlXY2 = putTuple(indexer, List.of("X", "Y"), "2");
        var ednaYZ1 = putTuple(indexer, List.of("Y", "Z"), "1");
        @SuppressWarnings("unused")
        var zero1 = putTuple(indexer, List.of(), "1");

        assertForEach(indexer, "X", "1").containsExactlyInAnyOrder(annXY1, bethXZ1);
        assertForEach(indexer, "Y", "1").containsExactlyInAnyOrder(annXY1, ednaYZ1);
        assertForEach(indexer, "X", "2").containsExactlyInAnyOrder(carlXY2);
        assertForEach(indexer, "Y", "2").containsExactlyInAnyOrder(carlXY2);
        assertForEach(indexer, "Z", "1").containsExactlyInAnyOrder(bethXZ1, ednaYZ1);
        assertForEach(indexer, "AAA", "1").isEmpty();
        assertForEach(indexer, "X", "999").isEmpty();

        assertForEach(indexer, null, "1").isEmpty();
        assertForEach(indexer, null, "999").isEmpty();
    }

    private final DefaultBiJoiner<TestWorker, TestJob> containedInComboJoiner =
            (DefaultBiJoiner<TestWorker, TestJob>) Joiners.containing(TestWorker::skills, TestJob::skill)
                    .and(Joiners.containedIn(TestWorker::affinity, TestJob::affinities));

    @Test
    void forEach_containedInCombo() {
        var indexer = new DefaultIndexerFactory<>(containedInComboJoiner).buildIndexer(true);

        var annXY1 = putTuple(indexer, List.of("X", "Y"), "1");
        var bethXY2 = putTuple(indexer, List.of("X", "Y"), "2");
        var ednaYZ1 = putTuple(indexer, List.of("Y", "Z"), "1");

        assertForEach(indexer, "X", List.of("1")).containsExactlyInAnyOrder(annXY1);
        assertForEach(indexer, "X", List.of("1", "2")).containsExactlyInAnyOrder(annXY1, bethXY2);
        assertForEach(indexer, "Y", List.of("1", "2")).containsExactlyInAnyOrder(annXY1, bethXY2, ednaYZ1);

        assertForEach(indexer, "X", List.of()).isEmpty();
    }

    @Test
    void uniqueRandomIterator() {
        var indexer = new DefaultIndexerFactory<>(randomAccessSingleJoiner).buildIndexer(true);

        var annXY1 = putContainingIndexer(indexer, List.of("X", "Y"));
        var bethXZ1 = putContainingIndexer(indexer, List.of("X", "Z"));
        var carlXY2 = putContainingIndexer(indexer, List.of("X", "Y"));
        var zero1 = putContainingIndexer(indexer, List.of());

        assertThat(uniqueRandomIterableForQuery(indexer, "X"))
                .containsExactlyInAnyOrder(annXY1, bethXZ1, carlXY2);
        assertThat(uniqueRandomIterableForQuery(indexer, "Y"))
                .containsExactlyInAnyOrder(annXY1, carlXY2);
        assertThat(uniqueRandomIterableForQuery(indexer, "Z"))
                .containsExactlyInAnyOrder(bethXZ1);

        var list1 = uniqueRandomListForQuery(indexer, 0, "X");
        // seed 0 and 1 has the same list, but 2 is different
        var list2 = uniqueRandomListForQuery(indexer, 2, "X");
        assertThat(list1).containsExactlyInAnyOrderElementsOf(list2);
        assertThat(list1).isNotEqualTo(list2);

        assertUniqueRandomDrainMatchesForEach(indexer, "X");
    }

    @Test
    void uniqueRandomIteratorUnmatchedQueryKey() {
        var indexer = new DefaultIndexerFactory<>(randomAccessSingleJoiner).buildIndexer(true);
        putContainingIndexer(indexer, List.of("X", "Y"));

        var noMatchIterator = indexer.uniqueRandomIterator("Q", new Random(0));
        assertThat(noMatchIterator.hasNext()).isFalse();
    }

    @Test
    void randomIteratorNeverEnds() {
        var indexer = new DefaultIndexerFactory<>(randomAccessSingleJoiner).buildIndexer(true);

        putContainingIndexer(indexer, List.of("X", "Y"));
        putContainingIndexer(indexer, List.of("X", "Z"));
        putContainingIndexer(indexer, List.of("X", "Y"));

        assertRepeatingRandomNeverEnds(indexer, "X", 30);

        var deadIterator = indexer.randomIterator("Q", new Random(0));
        assertThat(deadIterator.hasNext()).isFalse();
    }

    record TestWorker(String name, List<String> skills, String department, String affinity) {
    }

    record TestJob(String department, String skill, List<String> affinities) {
    }

}
