package ai.timefold.solver.core.impl.score.stream.collector;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class AbstractToCollectionSlotTest {

    @Test
    void resultKeepsInsertionOrder() {
        var state = new AbstractToCollectionSlot.State<String, List<String>>(ArrayList::new);
        var slotList = new ArrayList<TestSlot>();
        for (var i = 0; i < 10; i++) {
            var slot = new TestSlot(state);
            slot.addMapped("e" + i);
            slotList.add(slot);
        }
        slotList.get(2).removeMapped();
        slotList.get(5).removeMapped();
        slotList.get(7).removeMapped();

        assertThat(state.result()).containsExactly("e0", "e1", "e3", "e4", "e6", "e8", "e9");
    }

    private static final class TestSlot extends AbstractToCollectionSlot<String, List<String>> {

        TestSlot(State<String, List<String>> state) {
            super(state);
        }

    }

}
