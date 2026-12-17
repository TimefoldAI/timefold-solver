package ai.timefold.solver.core.impl.domain.valuerange;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.random.RandomGenerator;

import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.sort.ValueRangeSorter;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public final class CompositeValueRange<T> extends AbstractValueRange<T> {

    private final List<? extends AbstractValueRange<T>> valueRangeList;
    private final ListValueRange<T> values;

    public CompositeValueRange(List<? extends AbstractValueRange<T>> childValueRangeList) {
        var maximumSize = 0L;
        for (AbstractValueRange<T> childValueRange : childValueRangeList) {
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
        this.valueRangeList = childValueRangeList;
        this.values = new ListValueRange<>(valueList, valueSet);
    }

    @Override
    public long getSize() {
        return values.getSize();
    }

    @Override
    public T get(long index) {
        return values.get(index);
    }

    @Override
    public ValueRange<T> sort(ValueRangeSorter<T> sorter) {
        return values.sort(sorter);
    }

    @Override
    public boolean contains(@Nullable T value) {
        return values.contains(value);
    }

    @Override
    public Iterator<T> createOriginalIterator() {
        return values.createOriginalIterator();
    }

    @Override
    public Iterator<T> createRandomIterator(RandomGenerator workingRandom) {
        return values.createRandomIterator(workingRandom);
    }

    @Override
    public boolean equals(Object o) {
        // We do not use Objects.equals(...) due to https://bugs.openjdk.org/browse/JDK-8015417.
        if (this == o) {
            return true;
        }
        return o instanceof CompositeValueRange<?> that &&
                valueRangeList.equals(that.valueRangeList);
    }

    @Override
    public int hashCode() {
        // We do not use Objects.hash(...) because it creates an array each time.
        // We do not use Objects.hashCode() due to https://bugs.openjdk.org/browse/JDK-8015417.
        var hash = 1;
        return 31 * hash + valueRangeList.hashCode();
    }

}
