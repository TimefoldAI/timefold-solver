package ai.timefold.solver.core.impl.bavet.common.joiner;

import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.NullMarked;

@NullMarked
public abstract class AbstractJoiner<Right_> {

    protected final Function<Right_, Object>[] rightMappings;
    protected final JoinerType[] joinerTypes;

    protected AbstractJoiner(Function<Right_, ?> rightMapping, JoinerType joinerType) {
        this(new Function[] { rightMapping }, new JoinerType[] { joinerType });
    }

    protected AbstractJoiner(Function<Right_, ?>[] rightMappings, JoinerType[] joinerTypes) {
        this.rightMappings = (Function<Right_, Object>[]) Objects.requireNonNull(rightMappings);
        this.joinerTypes = Objects.requireNonNull(joinerTypes);
    }

    public final Function<Right_, Object> getRightMapping(int index) {
        return rightMappings[index];
    }

    public final int getJoinerCount() {
        return joinerTypes.length;
    }

    public final JoinerType getJoinerType(int index) {
        return joinerTypes[index];
    }

    /**
     * Whether indexers built from this joiner must support random access into their contents.
     * Only the Neighborhoods API needs it, to draw a random tuple from an indexer bucket;
     * constraint-stream joins only ever iterate, so they take the cheaper linked-list leaf indexer.
     *
     * @return false unless overridden
     */
    public boolean requiresRandomAccess() {
        return false;
    }

}
