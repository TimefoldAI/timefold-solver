package ai.timefold.solver.core.impl.bavet.common.tuple.indictment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.impl.bavet.common.tuple.BiTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;

import org.junit.jupiter.api.Test;

class IndictmentSourceTest {

    private static final long NODE_ID = 7L;

    private static UniTuple<String> indictedTuple(String value) {
        var tuple = UniTuple.of(value, 0);
        tuple.setIndictmentSource(IndictmentSource.of(value));
        return tuple;
    }

    private static List<Object> visitAll(IndictmentSource indictmentSource) {
        var out = new ArrayList<>();
        indictmentSource.visitAllSources(out::add);
        return out;
    }

    @Test
    void newSourcesHaveNoCorroborators() {
        var left = indictedTuple("a");
        var right = indictedTuple("b");
        var joined = BiTuple.of("a", "b", 0);
        joined.setIndictmentSource(IndictmentSource.joining(left, right));

        assertThat(left.getIndictmentSource().corroborators()).isEmpty();
        assertThat(joined.getIndictmentSource().corroborators()).isEmpty();
        assertThat(IndictmentSource.aggregating(left, joined).corroborators()).isEmpty();
    }

    @Test
    void clearAndRemoveDoNotCreateCorroborators() {
        var carry = indictedTuple("a");
        var corroborator = indictedTuple("b");

        IndictmentSource.clearCorroborators(NODE_ID, carry);
        IndictmentSource.removeCorroborator(NODE_ID, carry, corroborator);

        assertThat(carry.getIndictmentSource().corroborators()).isEmpty();
        assertThat(visitAll(carry.getIndictmentSource())).containsExactly("a");
    }

    @Test
    void addThenRemoveCorroborator() {
        var carry = indictedTuple("a");
        var corroborator = indictedTuple("b");

        IndictmentSource.addCorroborator(NODE_ID, carry, corroborator);
        assertThat(visitAll(carry.getIndictmentSource())).containsExactly("b", "a");
        var collected = new ArrayList<>();
        carry.getIndictmentSource().visitSources(new long[] { NODE_ID + 1 }, collected::add);
        assertThat(collected).containsExactly("a");

        IndictmentSource.removeCorroborator(NODE_ID, carry, corroborator);
        assertThat(visitAll(carry.getIndictmentSource())).containsExactly("a");

        IndictmentSource.addCorroborator(NODE_ID, carry, corroborator);
        IndictmentSource.clearCorroborators(NODE_ID, carry);
        assertThat(visitAll(carry.getIndictmentSource())).containsExactly("a");
    }

}
