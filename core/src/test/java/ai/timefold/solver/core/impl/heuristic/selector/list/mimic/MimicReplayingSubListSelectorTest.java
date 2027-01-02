package ai.timefold.solver.core.impl.heuristic.selector.list.mimic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

class MimicReplayingSubListSelectorTest {

    @Test
    void replayEndsEvenIfRecorderNeverEnds() {
        var recorder = mock(SubListMimicRecorder.class);
        when(recorder.isNeverEnding()).thenReturn(true);
        assertThat(new MimicReplayingSubListSelector<>(recorder).isNeverEnding()).isFalse();
    }

}
