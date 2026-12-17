package ai.timefold.solver.core.impl.bavet.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

import ai.timefold.solver.core.impl.bavet.common.tuple.BiTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.indictment.IndictmentSource;

import org.junit.jupiter.api.Test;

class TupleRecorderTest {

    private static UniTuple<String> indictedTuple(String value) {
        var tuple = UniTuple.of(value, 0);
        tuple.setIndictmentSource(IndictmentSource.of(value));
        return tuple;
    }

    @Test
    void recordingTheSameTupleTwiceAddsItsSourcesOnce() {
        var inputTuple = BiTuple.of("a", "b", 0);
        inputTuple.setIndictmentSource(IndictmentSource.joining(indictedTuple("a"), indictedTuple("b")));
        var recordedTupleList = new ArrayList<BiTuple<String, String>>();
        var recorder = new TupleRecorder<>(recordedTupleList,
                tuple -> BiTuple.of(tuple.getA(), tuple.getB(), 0), new IdentityHashMap<>());

        recorder.recordTuple(inputTuple);
        recorder.recordTuple(inputTuple); // Once per involved object.

        assertThat(recordedTupleList).hasSize(2);
        var outTuple = recordedTupleList.get(0);
        assertThat(recordedTupleList.get(1)).isSameAs(outTuple);
        var aggregate = (IndictmentSource.AggregateIndictmentSource) outTuple.getIndictmentSource();
        assertThat(aggregate.sourceList()).hasSize(2);
        List<Object> indicted = new ArrayList<>();
        aggregate.visitAllSources(indicted::add);
        assertThat(indicted).containsExactly("a", "b");
    }

    @Test
    void disabledIndictmentsCreateNoSource() {
        var inputTuple = BiTuple.of("a", "b", 0);
        var recordedTupleList = new ArrayList<BiTuple<String, String>>();
        var recorder = new TupleRecorder<>(recordedTupleList,
                tuple -> BiTuple.of(tuple.getA(), tuple.getB(), 0), new IdentityHashMap<>());

        recorder.recordTuple(inputTuple);

        assertThat(recordedTupleList.getFirst().getIndictmentSource()).isSameAs(IndictmentSource.DISABLED);
    }

}
