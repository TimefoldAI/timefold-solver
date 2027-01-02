package ai.timefold.solver.core.impl.domain.valuerange.sort;

import java.util.List;

import ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionSorter;

import org.jspecify.annotations.NullMarked;

/**
 * Basic contract for sorting a range of elements.
 * 
 * @param <T> the value range type
 */
@NullMarked
public interface ValueRangeSorter<T> {

    /**
     * Performs an in-place sorting operation on the given selection list.
     * 
     * @param selectionList never null, a {@link List} of values that will be sorted.
     */
    void sort(List<T> selectionList);

    /**
     * @return the inner sorter class that will be used to sort the data.
     */
    <S> SelectionSorter<S, T> getInnerSorter();
}
