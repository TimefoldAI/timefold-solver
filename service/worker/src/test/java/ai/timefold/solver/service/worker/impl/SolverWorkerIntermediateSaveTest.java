package ai.timefold.solver.service.worker.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import ai.timefold.solver.service.definition.internal.error.ErrorCodes;
import ai.timefold.solver.service.definition.internal.error.ItemNotFoundException;
import ai.timefold.solver.service.definition.internal.error.TimefoldRuntimeException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Intermediate solutions are superseded by later solutions.
 * Thus, transient storage failures can lose an intermediate solution without failing the run.
 */
class SolverWorkerIntermediateSaveTest {

    private static final String ID = "run-1";

    @Test
    void storedSolutionIsReportedAsStored() {
        var saves = new AtomicInteger();

        assertThat(SolverWorker.saveIntermediateSolution(ID, saves::incrementAndGet)).isTrue();
        assertThat(saves).hasValue(1);
    }

    @ParameterizedTest
    @ValueSource(strings = { ErrorCodes.STORAGE_UNABLE_TO_READ, ErrorCodes.STORAGE_UNABLE_TO_WRITE,
            ErrorCodes.STORAGE_UNKNOWN })
    void solutionIsSkippedWhenTheStorageFailsInAWayThatMayPass(String code) {
        assertThat(SolverWorker.saveIntermediateSolution(ID, () -> {
            throw new TimefoldRuntimeException(code, "storage unavailable", true);
        })).isFalse();
    }

    @Test
    void permanentStorageFailureStillFailsTheRun() {
        var failure = new TimefoldRuntimeException(ErrorCodes.STORAGE_UNABLE_TO_WRITE, "cannot be serialized", false);

        assertThatThrownBy(() -> SolverWorker.saveIntermediateSolution(ID, () -> {
            throw failure;
        })).isSameAs(failure);
    }

    @Test
    void dataSetThatIsGoneStillFailsTheRun() {
        var failure = new ItemNotFoundException(ErrorCodes.STORAGE_NO_JOB_FOUND, "deleted");

        assertThatThrownBy(() -> SolverWorker.saveIntermediateSolution(ID, () -> {
            throw failure;
        })).isSameAs(failure);
    }

    /**
     * Only storage failures are skipped; anything else that went wrong while handling the solution is not hidden.
     */
    @Test
    void failureOtherThanTheStorageStillFailsTheRun() {
        var recoverableButNotStorage = new TimefoldRuntimeException(ErrorCodes.INVALID_DATA, "invalid", true);
        assertThatThrownBy(() -> SolverWorker.saveIntermediateSolution(ID, () -> {
            throw recoverableButNotStorage;
        })).isSameAs(recoverableButNotStorage);

        var unexpected = new IllegalStateException("bug");
        assertThatThrownBy(() -> SolverWorker.saveIntermediateSolution(ID, () -> {
            throw unexpected;
        })).isSameAs(unexpected);
    }

    /**
     * A best-solution save and completion of the same run share a lock stripe.
     * Whichever enters second observes the other's write, so completion is never overwritten by SOLVING_ACTIVE.
     */
    @Test
    void completionIsNotOverwrittenWhenASaveRacesIt() throws Exception {
        var locks = SolverWorker.newRunStatusLocks();
        for (var attempt = 0; attempt < 200; attempt++) {
            var status = new AtomicReference<>("SOLVING_ACTIVE");
            var jobPresent = new AtomicBoolean(true);
            var start = new CountDownLatch(2);
            var failure = new AtomicReference<Throwable>();

            var save = new Thread(() -> race(failure, () -> {
                start.countDown();
                start.await();
                SolverWorker.exclusively(locks, "run-1", () -> {
                    if (jobPresent.get() && "SOLVING_ACTIVE".equals(status.get())) {
                        status.set("SOLVING_ACTIVE");
                    }
                });
            }));
            var complete = new Thread(() -> race(failure, () -> {
                start.countDown();
                start.await();
                SolverWorker.exclusively(locks, "run-1", () -> {
                    jobPresent.set(false);
                    status.set("SOLVING_COMPLETED");
                });
            }));
            save.start();
            complete.start();
            save.join();
            complete.join();

            assertThat(failure).hasValue(null);
            assertThat(status).hasValue("SOLVING_COMPLETED");
        }
    }

    private static void race(AtomicReference<Throwable> failure, Interruptible action) {
        try {
            action.run();
        } catch (Throwable throwable) {
            failure.set(throwable);
        }
    }

    @FunctionalInterface
    private interface Interruptible {
        void run() throws Exception;
    }

    @Test
    void readReturnsWhatTheStorageReturnedOrNullWhenSkipped() {
        assertThat(SolverWorker.skipOnTransientStorageFailure(ID, () -> "metadata")).isEqualTo("metadata");
        assertThat(SolverWorker.<String> skipOnTransientStorageFailure(ID, () -> {
            throw new TimefoldRuntimeException(ErrorCodes.STORAGE_UNABLE_TO_READ, "timed out", true);
        })).isNull();
    }
}
