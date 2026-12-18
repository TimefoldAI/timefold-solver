package ai.timefold.solver.core.impl.bavet.common.index;

import static ai.timefold.solver.core.impl.bavet.common.index.AbstractIndexerTest.toEntries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.stream.IntStream;

import ai.timefold.solver.core.impl.util.ElementAwareArrayList;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.Test;

class DefaultRetiringRandomIteratorTest {

    @Test
    void emptySet() {
        var emptySet = new DefaultRetiringRandomIterator<>(new ElementAwareArrayList<>(), new Random(0));

        SoftAssertions.assertSoftly(softly -> {
            softly.assertThat(emptySet.hasNext())
                    .isFalse();
            softly.assertThatExceptionOfType(NoSuchElementException.class)
                    .isThrownBy(emptySet::next);
            softly.assertThatExceptionOfType(IllegalStateException.class)
                    .isThrownBy(emptySet::retire);
        });
    }

    @Test
    void makingTheIteratorCompactsOnlyPastAQuarterOfGaps() {
        var list = new ElementAwareArrayList<String>();
        var entryList = IntStream.range(0, 8).mapToObj(i -> list.addEntry("e" + i)).toList();
        entryList.get(1).remove(); // 1 gap, 7 elements.

        new DefaultRetiringRandomIterator<>(list, new Random(0));
        assertThat(entryList.get(7)).hasToString("e7@7");

        entryList.get(3).remove(); // 2 gaps, 6 elements.
        new DefaultRetiringRandomIterator<>(list, new Random(0));
        assertThat(entryList.get(7)).hasToString("e7@5");
    }

    @Test
    void compactingTheSourceWhileHeldFails() {
        var list = new ElementAwareArrayList<String>();
        var entryList = IntStream.range(0, 8).mapToObj(i -> list.addEntry("e" + i)).toList();
        entryList.get(1).remove(); // 1 gap, 7 elements: too few gaps for the iterator to compact.

        var iterator = new DefaultRetiringRandomIterator<>(list, new Random(0));
        iterator.next();
        entryList.get(3).remove();
        entryList.get(5).remove(); // 3 gaps, 5 elements: now past a quarter.
        assertThat(list.compactIfGappy()).isTrue();
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(iterator::hasNext)
                .withMessageContaining("changed");
    }

    @Test
    void removingTheLastSourceElementWhileHeldFails() {
        var list = new ElementAwareArrayList<String>();
        var entryList = IntStream.range(0, 4).mapToObj(i -> list.addEntry("e" + i)).toList();
        entryList.get(2).remove();

        var iterator = new DefaultRetiringRandomIterator<>(list, new Random(0));
        iterator.next();
        entryList.get(3).remove(); // Retracts the trailing gap; no compaction.
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(iterator::hasNext)
                .withMessageContaining("changed");
    }

    @Test
    void clearingTheSourceWhileHeldFails() {
        var list = new ElementAwareArrayList<String>();
        IntStream.range(0, 4).forEach(i -> list.addEntry("e" + i));

        var iterator = new DefaultRetiringRandomIterator<>(list, new Random(0));
        iterator.next();
        list.clear();
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(iterator::hasNext)
                .withMessageContaining("changed");
    }

    @Test
    void clearingTheSourceBetweenHasNextAndNextFails() {
        var list = new ElementAwareArrayList<String>();
        IntStream.range(0, 4).forEach(i -> list.addEntry("e" + i));

        var iterator = new DefaultRetiringRandomIterator<>(list, new Random(0));
        assertThat(iterator.hasNext()).isTrue();
        list.clear();
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(iterator::next)
                .withMessageContaining("changed");
    }

    @Test
    void singleElementSetPickAndRetire() {
        var list = List.of("A");
        var set = new DefaultRetiringRandomIterator<>(toEntries(list), new Random(0));

        assertThat(set.hasNext()).isTrue();

        var element = set.next();
        assertThat(element).isEqualTo("A");

        set.retire();
        assertThat(set.hasNext()).isFalse();

        assertThatExceptionOfType(NoSuchElementException.class)
                .isThrownBy(set::next);
    }

    @Test
    void multipleElementSet() {
        var list = List.of("A", "B", "C", "D", "E");
        var set = new DefaultRetiringRandomIterator<>(toEntries(list), new Random(0));

        assertThat(set.hasNext()).isTrue();

        var element = set.next();
        assertThat(element).isIn(list);
    }

    @Test
    void pickDoesNotModifySet() {
        var list = List.of("A", "B", "C");
        var set = new DefaultRetiringRandomIterator<>(toEntries(list), new Random(0));

        var element1 = set.next();
        var element2 = set.next();
        var element3 = set.next();

        assertThat(set.hasNext()).isTrue();
        // Elements may repeat since we never called retire().
        assertThat(element1).isIn(list);
        assertThat(element2).isIn(list);
        assertThat(element3).isIn(list);
    }

    @Test
    void retireAllElements() {
        var list = List.of("A", "B", "C", "D", "E");
        var set = new DefaultRetiringRandomIterator<>(toEntries(list), new Random(0));

        var clearedElements = new HashSet<String>();
        for (int i = 0; i < 5; i++) {
            assertThat(set.hasNext()).isTrue();
            clearedElements.add(set.next());
            set.retire();
        }

        assertThat(set.hasNext()).isFalse();
        assertThat(clearedElements).containsExactlyInAnyOrderElementsOf(list);

        assertThatExceptionOfType(NoSuchElementException.class)
                .isThrownBy(set::next);
    }

    /**
     * Every other test here uses few enough elements
     * that {@code SlotReservationMap}'s cap is {@code slotCount / 2};
     * this one is large enough for its {@code MAX_SPARSE_ENTRY_COUNT}
     * to be the binding cap, so the drain crosses into the dense stage.
     */
    @Test
    void retireAllElementsAcrossUpgradeThreshold() {
        var list = IntStream.range(0, 100).boxed().toList();
        var set = new DefaultRetiringRandomIterator<>(toEntries(list), new Random(0));

        var drainedElements = new HashSet<Integer>();
        for (int i = 0; i < 100; i++) {
            assertThat(set.hasNext()).isTrue();
            drainedElements.add(set.next());
            set.retire();
        }

        assertThat(set.hasNext()).isFalse();
        assertThat(drainedElements).containsExactlyInAnyOrderElementsOf(list);
    }

    /**
     * The shuffle runs over physical slots, so a gapped list makes it draw slots which hold nothing.
     * Those must be rejected and redrawn, never returned and never counted as an element.
     */
    @Test
    void drainSkipsGapsAndReturnsEveryLiveElementOnce() {
        var source = new ElementAwareArrayList<Integer>();
        var entryList = IntStream.range(0, 100)
                .mapToObj(source::addEntry)
                .toList();
        // Remove every fifth element, staying under the compaction threshold of the iterator so the gaps survive.
        for (var i = 0; i < 100; i += 5) {
            entryList.get(i).remove();
        }
        var liveElements = IntStream.range(0, 100).boxed().filter(i -> i % 5 != 0).toList();
        assertThat(source.slotCount()).isGreaterThan(source.size()); // Gaps really are present.

        var set = new DefaultRetiringRandomIterator<>(source, new Random(0));
        var drainedElements = new ArrayList<Integer>();
        while (set.hasNext()) {
            drainedElements.add(set.next());
            set.retire();
        }

        assertThat(drainedElements).containsExactlyInAnyOrderElementsOf(liveElements);
    }

}
