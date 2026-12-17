package ai.timefold.solver.core.impl.domain.valuerange;

import static ai.timefold.solver.core.testutil.PlannerAssert.assertAllElementsOfIterator;
import static ai.timefold.solver.core.testutil.PlannerAssert.assertElementsOfIterator;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.TreeSet;
import java.util.stream.Collectors;

import ai.timefold.solver.core.config.heuristic.selector.common.decorator.SelectionSorterOrder;
import ai.timefold.solver.core.impl.domain.valuerange.sort.SelectionSorterAdapter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorFactorySelectionSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.ComparatorSelectionSorter;
import ai.timefold.solver.core.testutil.TestRandom;

import org.junit.jupiter.api.Test;

class SetValueRangeTest {

    @Test
    void getSize() {
        assertThat(createRange(0, 2, 5, 10).getSize()).isEqualTo(4L);
        assertThat(createRange(100, 120, 5, 7, 8).getSize()).isEqualTo(5L);
        assertThat(createRange(-15, 25, 0).getSize()).isEqualTo(3L);
        assertThat(createRange("b", "z", "a").getSize()).isEqualTo(3L);
        assertThat(new SetValueRange<>(Collections.emptySet()).getSize()).isZero();
    }

    @Test
    void get() {
        assertThat(createRange(0, 2, 5, 10).get(2L).intValue()).isEqualTo(5);
        assertThat(createRange(100, -120).get(1L).intValue()).isEqualTo(-120);
        assertThat(createRange("b", "z", "a", "c", "g", "d").get(3L)).isEqualTo("c");
    }

    @Test
    void contains() {
        assertThat(createRange(0, 2, 5, 10).contains(5)).isTrue();
        assertThat(createRange(0, 2, 5, 10).contains(4)).isFalse();
        assertThat(createRange(0, 2, 5, 10).contains(null)).isFalse();
        assertThat(createRange(100, 120, 5, 7, 8).contains(7)).isTrue();
        assertThat(createRange(100, 120, 5, 7, 8).contains(9)).isFalse();
        assertThat(createRange(-15, 25, 0).contains(-15)).isTrue();
        assertThat(createRange(-15, 25, 0).contains(-14)).isFalse();
        assertThat(createRange("b", "z", "a").contains("a")).isTrue();
        assertThat(createRange("b", "z", "a").contains("n")).isFalse();
    }

    @Test
    void createOriginalIterator() {
        assertAllElementsOfIterator(createRange(0, 2, 5, 10).createOriginalIterator(), 0, 2, 5, 10);
        assertAllElementsOfIterator(createRange(100, 120, 5, 7, 8).createOriginalIterator(), 100, 120,
                5, 7, 8);
        assertAllElementsOfIterator(createRange(-15, 25, 0).createOriginalIterator(), -15, 25, 0);
        assertAllElementsOfIterator(createRange("b", "z", "a").createOriginalIterator(), "b", "z", "a");
        assertAllElementsOfIterator(new SetValueRange<>(Collections.emptySet()).createOriginalIterator());
    }

    @Test
    void createRandomIterator() {
        assertElementsOfIterator(createRange(0, 2, 5, 10).createRandomIterator(new TestRandom(2, 0)), 5,
                0);
        assertElementsOfIterator(
                createRange(100, 120, 5, 7, 8).createRandomIterator(new TestRandom(2, 0)), 5,
                100);
        assertElementsOfIterator(createRange(-15, 25, 0).createRandomIterator(new TestRandom(2, 0)), 0,
                -15);
        assertElementsOfIterator(createRange("b", "z", "a").createRandomIterator(new TestRandom(2, 0)),
                "a", "b");
        assertAllElementsOfIterator(new SetValueRange<>(Collections.emptySet()).createRandomIterator(new Random(0)));
    }

    @Test
    void sortKeepsValuesWithEqualSortKeys() {
        Comparator<Integer> absoluteComparator = Comparator.comparingInt(Math::abs);
        var comparatorSorter = new SelectionSorterAdapter<>(null,
                new ComparatorSelectionSorter<>(absoluteComparator, SelectionSorterOrder.ASCENDING));
        var comparatorFactorySorter = new SelectionSorterAdapter<>(null,
                new ComparatorFactorySelectionSorter<>(solution -> absoluteComparator, SelectionSorterOrder.ASCENDING));
        assertAllElementsOfIterator(createRange(-1, 1, 0, 2, -2).sort(comparatorSorter).createOriginalIterator(), 0, -1, 1, 2,
                -2);
        assertAllElementsOfIterator(createRange(-1, 1, 0, 2, -2).sort(comparatorFactorySorter).createOriginalIterator(), 0, -1,
                1, 2, -2);
    }

    @Test
    void sortedContainsUsesEquals() {
        // This set finds -1 when it holds 1; a sorted range must not, as it may be shared with equal list ranges.
        var set = new TreeSet<Integer>(Comparator.comparingInt(Math::abs));
        set.addAll(Arrays.asList(1, 2));
        var sorter = new SelectionSorterAdapter<>(null, new ComparatorSelectionSorter<>(
                Comparator.comparingInt(Integer::intValue), SelectionSorterOrder.DESCENDING));
        var valueRange = new SetValueRange<>(set);
        assertThat(valueRange.contains(-1)).isTrue();
        assertThat(valueRange.sort(sorter).contains(-1)).isFalse();
    }

    @Test
    void sortedEnumSetContains() {
        var sorter = new SelectionSorterAdapter<>(null, new ComparatorSelectionSorter<Object, DayOfWeek>(
                Comparator.naturalOrder(), SelectionSorterOrder.DESCENDING));
        var sortedValueRange = new SetValueRange<>(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)).sort(sorter);
        assertAllElementsOfIterator(sortedValueRange.createOriginalIterator(), DayOfWeek.FRIDAY, DayOfWeek.MONDAY);
        assertThat(sortedValueRange.contains(DayOfWeek.FRIDAY)).isTrue();
        assertThat(sortedValueRange.contains(DayOfWeek.SUNDAY)).isFalse();
    }

    @Test
    void sort() {
        var ascComparatorSorter = new SelectionSorterAdapter<>(null, new ComparatorSelectionSorter<>(
                Comparator.comparingInt(Integer::intValue), SelectionSorterOrder.ASCENDING));
        Comparator<Integer> integerComparator = Integer::compareTo;
        var ascComparatorFactorySorter = new SelectionSorterAdapter<>(null,
                new ComparatorFactorySelectionSorter<>(solution -> integerComparator, SelectionSorterOrder.ASCENDING));
        var descComparatorSorter = new SelectionSorterAdapter<>(null, new ComparatorSelectionSorter<>(
                Comparator.comparingInt(Integer::intValue), SelectionSorterOrder.DESCENDING));
        var descComparatorFactorySorter = new SelectionSorterAdapter<>(null,
                new ComparatorFactorySelectionSorter<>(solution -> integerComparator, SelectionSorterOrder.DESCENDING));
        assertAllElementsOfIterator(createRange(-15, 25, 0, 1, -1)
                .sort(ascComparatorSorter).createOriginalIterator(), -15, -1, 0, 1, 25);
        assertAllElementsOfIterator(createRange(-15, 25, 0, 1, -1)
                .sort(ascComparatorFactorySorter).createOriginalIterator(), -15, -1, 0, 1, 25);
        assertAllElementsOfIterator(createRange(-15, 25, 0, 1, -1)
                .sort(descComparatorSorter).createOriginalIterator(), 25, 1, 0, -1, -15);
        assertAllElementsOfIterator(createRange(-15, 25, 0, 1, -1)
                .sort(descComparatorFactorySorter).createOriginalIterator(), 25, 1, 0, -1, -15);
    }

    private static <T> SetValueRange<T> createRange(T... values) {
        var set = Arrays.stream(values)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new SetValueRange<>(set);
    }

}
