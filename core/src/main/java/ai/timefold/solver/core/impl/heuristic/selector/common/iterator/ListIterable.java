package ai.timefold.solver.core.impl.heuristic.selector.common.iterator;

import java.util.List;
import java.util.ListIterator;

/**
 * An extension on the {@link Iterable} interface that supports {@link #listIterator()} and {@link #listIterator(int)}.
 * <p>
 * Selectors in original (non-random) selection order support list iterators.
 * Selectors in random selection order, and mimic replaying selectors, may throw an exception instead:
 * the content of a replay changes with each recording, so it has no stable list.
 *
 * @param <T> the element type
 */
public interface ListIterable<T> extends Iterable<T> {

    /**
     * @see List#listIterator()
     * @return never null, see {@link List#listIterator()}.
     */
    ListIterator<T> listIterator();

    /**
     * @see List#listIterator()
     * @param index lower than the size of this {@link ListIterable}, see {@link List#listIterator(int)}.
     * @return never null, see {@link List#listIterator(int)}.
     */
    ListIterator<T> listIterator(int index);

}
