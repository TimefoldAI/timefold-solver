package ai.timefold.solver.core.impl.domain.valuerange;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import ai.timefold.solver.core.api.domain.valuerange.ValueRange;
import ai.timefold.solver.core.impl.domain.valuerange.sort.ValueRangeSorter;
import ai.timefold.solver.core.impl.heuristic.selector.common.iterator.CachedListRandomIterator;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public final class SetValueRange<T> extends AbstractValueRange<T> {

    private static final int VALUES_TO_LIST_IN_TO_STRING = 3;
    private static final String VALUE_DELIMITER = ", ";

    private final Set<T> set;
    private @Nullable List<T> indexedList;

    public SetValueRange(Set<T> set) {
        this.set = set;
    }

    @Override
    public long getSize() {
        return set.size();
    }

    @Override
    public T get(long index) {
        if (index > Integer.MAX_VALUE) {
            throw new IndexOutOfBoundsException("The index (" + index + ") must fit in an int.");
        }
        return getIndexedList().get((int) index);
    }

    private List<T> getIndexedList() {
        if (indexedList == null) {
            indexedList = new ArrayList<>(set);
        }
        return indexedList;
    }

    @Override
    public boolean contains(@Nullable T value) {
        return set.contains(value);
    }

    @Override
    public ValueRange<T> sort(ValueRangeSorter<T> sorter) {
        // Only these sets surely look up by equals, as the list range's equality does; other sets get a new lookup set.
        var lookupSet = set instanceof HashSet<T> || set instanceof EnumSet<?> ? set : null;
        return ListValueRange.sortedCopy(set, lookupSet, sorter);
    }

    @Override
    public Iterator<T> createOriginalIterator() {
        return set.iterator();
    }

    @Override
    public Iterator<T> createRandomIterator(RandomGenerator workingRandom) {
        return new CachedListRandomIterator<>(getIndexedList(), workingRandom);
    }

    @Override
    public boolean equals(Object o) {
        // We do not use Objects.equals(...) due to https://bugs.openjdk.org/browse/JDK-8015417.
        if (this == o) {
            return true;
        }
        return o instanceof SetValueRange<?> that &&
                set.size() == that.set.size() && // Do this before comparing full sets.
                set.equals(that.set);
    }

    @Override
    public int hashCode() {
        return set.hashCode();
    }

    @Override
    public String toString() { // Formatting: interval (mathematics) ISO 31-11
        var suffix = set.size() > VALUES_TO_LIST_IN_TO_STRING ? VALUE_DELIMITER + "...}" : "}";
        return set.isEmpty() ? "{}"
                : set.stream()
                        .limit(VALUES_TO_LIST_IN_TO_STRING)
                        .map(Object::toString)
                        .collect(Collectors.joining(VALUE_DELIMITER, "{", suffix));
    }

}
