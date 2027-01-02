package ai.timefold.solver.core.impl.domain.valuerange;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.sort.ValueRangeSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.iterator.CachedListRandomIterator;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public final class ListValueRange<T> extends AbstractValueRange<T> {

    private final List<T> list;
    private @Nullable Set<T> lookupSet;

    /**
     * Combines the values of the child value ranges, in their order and without duplicates.
     * Null values are ignored; a {@link NullAllowingValueRange} wrapper adds them if necessary.
     */
    public static <T> ListValueRange<T> compose(List<? extends AbstractValueRange<T>> childValueRangeList) {
        var maximumSize = 0L;
        for (var childValueRange : childValueRangeList) {
            // We choose to select the larger size instead of summing all sizes, as they may not be distinct.
            // This approach opts for the cost of resizing instead of allocating larger chunks of memory.
            var size = childValueRange.getSize();
            if (size > maximumSize) {
                maximumSize = size;
            }
        }
        // To eliminate duplicates, we immediately expand the child value ranges.
        var valueList = new ArrayList<T>((int) maximumSize);
        var valueSet = HashSet.<T> newHashSet((int) maximumSize);
        for (var childValueRange : childValueRangeList) {
            // If the child value range includes nulls, we will ignore them.
            // They will be added later by the wrapper, if necessary.
            if (childValueRange instanceof NullAllowingValueRange<T> nullAllowingValueRange) {
                childValueRange = nullAllowingValueRange.getChildValueRange();
            }
            childValueRange.createOriginalIterator().forEachRemaining(value -> {
                if (valueSet.add(value)) {
                    valueList.add(value);
                }
            });
        }
        return new ListValueRange<>(valueList, valueSet);
    }

    public ListValueRange(List<T> list) {
        this.list = list;
    }

    /**
     * @param lookupSet the same values as the list, already built by the caller; null to build it when needed
     */
    ListValueRange(List<T> list, @Nullable Set<T> lookupSet) {
        this.list = list;
        this.lookupSet = lookupSet;
    }

    @Override
    public long getSize() {
        return list.size();
    }

    @Override
    public T get(long index) {
        if (index > Integer.MAX_VALUE) {
            throw new IndexOutOfBoundsException("The index (" + index + ") must fit in an int.");
        }
        return list.get((int) index);
    }

    @Override
    public boolean contains(@Nullable T value) {
        if (lookupSet == null) {
            lookupSet = new HashSet<>(list);
        }
        return lookupSet.contains(value);
    }

    @Override
    public ValueRange<T> sort(ValueRangeSorter<T> sorter) {
        return sortedCopy(list, lookupSet, sorter);
    }

    /**
     * Sorts a copy, so the source collection stays unchanged even if it is immutable.
     * A stable list sort keeps values with equal sort keys, which a comparator-based sorted set would drop.
     *
     * @param lookupSet the same values, reused for {@link #contains(Object)}; null to build it when needed
     */
    static <T> ListValueRange<T> sortedCopy(Collection<T> values, @Nullable Set<T> lookupSet,
            ValueRangeSorter<T> sorter) {
        var sortedList = new ArrayList<>(values);
        sorter.sort(sortedList);
        return new ListValueRange<>(sortedList, lookupSet);
    }

    @Override
    public Iterator<T> createOriginalIterator() {
        return list.iterator();
    }

    @Override
    public Iterator<T> createRandomIterator(RandomGenerator workingRandom) {
        return new CachedListRandomIterator<>(list, workingRandom);
    }

    @Override
    public boolean equals(Object o) {
        // We do not use Objects.equals(...) due to https://bugs.openjdk.org/browse/JDK-8015417.
        if (this == o) {
            return true;
        }
        return o instanceof ListValueRange<?> that &&
                list.size() == that.list.size() && // Do this before comparing full lists.
                list.equals(that.list);
    }

    @Override
    public int hashCode() {
        return list.hashCode();
    }

    @Override
    public String toString() {
        // Formatting: interval (mathematics) ISO 31-11
        return list.isEmpty() ? "[]" : "[" + list.getFirst() + "-" + list.getLast() + "]";
    }

}
