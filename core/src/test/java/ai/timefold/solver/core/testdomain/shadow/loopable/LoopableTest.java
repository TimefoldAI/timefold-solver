package ai.timefold.solver.core.testdomain.shadow.loopable;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowVariablesInconsistent;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;

import org.junit.jupiter.api.Test;

/**
 * Three voyages, each with two seats of 60 minutes in a fixed order:
 *
 * <pre>
 * A: S (0-60), R (60-120)
 * B: R (0-60), S (60-120)
 * C: S (0-60), R (60-120)
 * </pre>
 *
 * A voyage starts at 0, or later so that the worker of each seat arrives in time. A seat starts at a fixed offset from
 * its voyage start. A worker arrives when its previous seat ends (no travel time).
 * <p>
 * Both plans make a cycle in the shadow variables. In the OK plan the times are valid: the solver reports a loop, but
 * the plan has no loop in time. In the NOK plan the times are not valid: the solver must report the loop.
 */
public class LoopableTest {
    /**
     * Ann: AS, BS. Beth: BR, AR. Valid: A = 0, B = 0. Ann leaves A at 60 and B's S seat starts at 60. Beth leaves B at
     * 60 and A's R seat starts at 60.
     * <p>
     * The shadow variables still read each other: A.start -> AR.arrival -> B.start -> BS.arrival -> A.start.
     * Solver 2.8.0 marks this plan as inconsistent.
     */
    @Test
    void ok() {
        var s = new Schedule();
        s.ann.tasks.addAll(List.of(s.as, s.bs));
        s.beth.tasks.addAll(List.of(s.br, s.ar));
        update(s);
        assertThat(s.allConsistent()).as("shadow variables consistent").isTrue();
        assertThat(s.a.start).isEqualTo(0L);
        assertThat(s.b.start).isEqualTo(0L);
    }

    /**
     * Ann: AS, CS. Carl: CR, AR. Not valid: C waits for Ann, who leaves A at A.start + 60. Carl then leaves C at
     * C.start + 120 >= A.start + 180. But A's R seat starts at A.start + 60. Each later start of A makes C later, and
     * C makes A later again. No start of A is valid.
     * <p>
     * The cycle in the shadow variables is the same kind as in {@link #ok()}:
     * A.start -> AR.arrival -> C.start -> CS.arrival -> A.start. Here the solver must detect it.
     */
    @Test
    void nok() {
        var s = new Schedule();
        s.ann.tasks.addAll(List.of(s.as, s.cs));
        s.carl.tasks.addAll(List.of(s.cr, s.ar));
        update(s);
        assertThat(s.allConsistent()).as("shadow variables consistent").isFalse();
    }

    private static void update(Schedule schedule) {
        var config = new SolverConfig()
                .withSolutionClass(Schedule.class)
                .withEntityClasses(Voyage.class, Task.class, Worker.class)
                .withConstraintProviderClass(Constraints.class);
        SolutionManager.<Schedule, SimpleScore> create(SolverFactory.create(config)).update(schedule);
    }

    @PlanningEntity
    public static class Voyage {
        public String id;
        public List<Task> tasks = new ArrayList<>();

        /** Start: 0, or later so that the worker of each task arrives when the task starts. */
        @ShadowVariable(supplierName = "startSupplier",
                loopable = true)
        public Long start;

        @ShadowVariablesInconsistent
        public Boolean inconsistent;

        public Voyage() {
        }

        Voyage(String id) {
            this.id = id;
        }

        @ShadowSources("tasks[].arrival")
        public Long startSupplier() {
            long start = 0;
            for (Task task : tasks) {
                if (task.arrival != null) {
                    start = Math.max(start, task.arrival - task.offset);
                }
            }
            return start;
        }
    }

    @PlanningEntity
    public static class Task {
        public String id;
        public Voyage voyage;
        public long offset;
        public long duration;

        @InverseRelationShadowVariable(sourceVariableName = "tasks")
        public Worker worker;

        @PreviousElementShadowVariable(sourceVariableName = "tasks")
        public Task previous;

        /** Arrival of the worker: the end of its previous task (no travel time). */
        @ShadowVariable(supplierName = "arrivalSupplier",
                loopable = true)
        public Long arrival;

        @ShadowVariablesInconsistent
        public Boolean inconsistent;

        public Task() {
        }

        Task(Voyage voyage, String seat, long offset) {
            this.id = voyage.id + seat;
            this.voyage = voyage;
            this.offset = offset;
            this.duration = 60;
            voyage.tasks.add(this);
        }

        @ShadowSources({ "worker", "previous", "previous.voyage.start" })
        public Long arrivalSupplier() {
            if (worker == null) {
                return null;
            }
            if (previous == null) {
                return 0L;
            }
            return previous.voyage.start == null ? null : previous.voyage.start + previous.offset + previous.duration;
        }

        @Override
        public String toString() {
            return id;
        }
    }

    @PlanningEntity
    public static class Worker {
        public String id;

        @PlanningListVariable(allowsUnassignedValues = true)
        public List<Task> tasks = new ArrayList<>();

        public Worker() {
        }

        Worker(String id) {
            this.id = id;
        }
    }

    @PlanningSolution
    public static class Schedule {
        public Voyage a = new Voyage("A");
        public Voyage b = new Voyage("B");
        public Voyage c = new Voyage("C");
        public Task as = new Task(a, "S", 0);
        public Task ar = new Task(a, "R", 60);
        public Task br = new Task(b, "R", 0);
        public Task bs = new Task(b, "S", 60);
        public Task cs = new Task(c, "S", 0);
        public Task cr = new Task(c, "R", 60);
        public Worker ann = new Worker("Ann");
        public Worker beth = new Worker("Beth");
        public Worker carl = new Worker("Carl");

        @PlanningEntityCollectionProperty
        public List<Voyage> voyages = List.of(a, b, c);

        @PlanningEntityCollectionProperty
        @ValueRangeProvider
        public List<Task> tasks = List.of(as, ar, br, bs, cs, cr);

        @PlanningEntityCollectionProperty
        public List<Worker> workers = List.of(ann, beth, carl);

        @PlanningScore
        public SimpleScore score;

        boolean allConsistent() {
            return voyages.stream().noneMatch(v -> Boolean.TRUE.equals(v.inconsistent))
                    && tasks.stream().noneMatch(t -> Boolean.TRUE.equals(t.inconsistent));
        }
    }

    public static class Constraints implements ConstraintProvider {
        @Override
        public Constraint[] defineConstraints(ConstraintFactory f) {
            return new Constraint[] {
                    f.forEachUnfiltered(Task.class)
                            .filter(t -> Boolean.TRUE.equals(t.inconsistent))
                            .penalize(SimpleScore.ONE)
                            .asConstraint("noLoops")
            };
        }
    }
}
