package ai.timefold.solver.service.worker.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import ai.timefold.solver.core.api.domain.solution.ConstraintWeightOverrides;
import ai.timefold.solver.core.api.score.SimpleScore;
import ai.timefold.solver.core.api.solver.ProblemSizeStatistics;
import ai.timefold.solver.core.api.solver.SolverJob;
import ai.timefold.solver.core.api.solver.SolverRunResult;
import ai.timefold.solver.core.api.solver.SolverRunSummary;
import ai.timefold.solver.core.api.solver.SolverStatus;
import ai.timefold.solver.core.api.solver.change.ProblemChange;
import ai.timefold.solver.core.api.solver.phase.PhaseId;
import ai.timefold.solver.core.api.solver.termination.TerminationId;
import ai.timefold.solver.service.definition.api.SolverModel;
import ai.timefold.solver.service.definition.api.conversion.ModelConvertor;
import ai.timefold.solver.service.definition.api.dto.dataset.Configuration;
import ai.timefold.solver.service.definition.api.dto.dataset.Metadata;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelConfig;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelConfigOverrides;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelInput;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelOutput;
import ai.timefold.solver.service.definition.api.dto.dataset.SolvingStatus;
import ai.timefold.solver.service.definition.api.dto.scoreanalysis.ModelConstraintJustification;
import ai.timefold.solver.service.definition.api.metrics.ModelInputMetrics;
import ai.timefold.solver.service.definition.api.metrics.ModelOutputMetrics;
import ai.timefold.solver.service.definition.internal.dataset.ModelPostProcessor;
import ai.timefold.solver.service.definition.internal.events.FailedSolutionEvent;
import ai.timefold.solver.service.definition.internal.events.FinalBestSolutionEvent;
import ai.timefold.solver.service.definition.internal.events.ItemCompleted;
import ai.timefold.solver.service.definition.internal.events.ItemFailed;
import ai.timefold.solver.service.definition.internal.storage.AbstractStorageService;
import ai.timefold.solver.service.worker.impl.testutil.RecordingEmitter;

import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.type.TypeReference;

/**
 * Completion stores a terminal status before post-processing, and a failed status write still leaves that metadata for
 * cleanup.
 */
class SolverWorkerTerminalStatusTest {

    private static final String ID = "run-1";

    @Test
    void postProcessingDoesNotKeepTheStatusLock() throws Exception {
        var entered = new AtomicBoolean(false);
        var contenderFinished = new AtomicBoolean(false);
        var contender = new AtomicReference<Thread>();
        var worker = new AtomicReference<SolverWorker>();
        var postProcessor = new ModelPostProcessor() {
            @Override
            public void process(ModelOutput modelOutput, SolverModel<?> solverModel, String id) {
                var other = new Thread(() -> worker.get().exclusively(id, () -> entered.set(true)));
                contender.set(other);
                other.start();
                try {
                    contenderFinished.set(other.join(Duration.ofSeconds(2)));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        worker.set(worker(new MemoryStorage(null), List.of(postProcessor), new RecordingEmitter<>(),
                new RecordingEmitter<>(), new RecordingEmitter<>(), new RecordingEmitter<>()));
        worker.get().putSolverJob(ID, new IdleJob(ID));

        worker.get().notifyOnComplete(ID, model(), summary());

        assertThat(contenderFinished).isTrue();
        assertThat(entered).isTrue();
        contender.get().join();
    }

    @Test
    void failedStatusWriteStillPublishesTheMetadata() {
        var storageFailure = new IllegalStateException("disk full");
        var storage = new MemoryStorage(storageFailure);
        var failedEvents = new RecordingEmitter<ItemFailed>();
        var worker = worker(storage, List.of(), new RecordingEmitter<>(), failedEvents, new RecordingEmitter<>(),
                new RecordingEmitter<>());

        assertThatThrownBy(() -> worker.notifyOnFailure(ID, storageFailure)).isSameAs(storageFailure);

        assertThat(storage.metadataStores).isEqualTo(2);
        var failed = failedEvents.getLastMessage();
        assertThat(failed.getMetadata().getId()).isEqualTo(storage.metadata.getId());
        assertThat(failed.getMetadata().getSolverStatus()).isEqualTo(SolvingStatus.SOLVING_FAILED);
        assertThat(failed.getMetadata().getShutdownDateTime()).isNotNull();
    }

    private static SolverWorker worker(MemoryStorage storage, List<ModelPostProcessor> postProcessors,
            Emitter<ItemCompleted> completed, Emitter<ItemFailed> failed, Emitter<FinalBestSolutionEvent> finalSolution,
            Emitter<FailedSolutionEvent> failedSolution) {
        return new SolverWorker(storage, new PassthroughConvertor(), postProcessors, completed, failed, finalSolution,
                failedSolution, new CompletionStatus(), new ShutdownOnTerminate(null));
    }

    private static SolverModel<SimpleScore> model() {
        return new SolverModel<>() {
            @Override
            public SimpleScore getScore() {
                return null;
            }

            @Override
            public ConstraintWeightOverrides<SimpleScore> getConstraintWeightOverrides() {
                return null;
            }
        };
    }

    private static SolverRunSummary summary() {
        var size = new ProblemSizeStatistics(0, Collections.emptySortedMap(), 0, 0, Collections.emptySortedMap(), 0);
        return new SolverRunSummary() {
            @Override
            public Duration solvingDuration() {
                return Duration.ZERO;
            }

            @Override
            public long scoreCalculationCount() {
                return 0;
            }

            @Override
            public long scoreCalculationSpeed() {
                return 0;
            }

            @Override
            public long moveEvaluationCount() {
                return 0;
            }

            @Override
            public long moveEvaluationSpeed() {
                return 0;
            }

            @Override
            public boolean solutionInitialized() {
                return true;
            }

            @Override
            public ProblemSizeStatistics problemSizeStatistics() {
                return size;
            }

            @Override
            public boolean terminatedEarly() {
                return false;
            }

            @Override
            public TerminationId termination() {
                return null;
            }

            @Override
            public PhaseId lastPhase() {
                return null;
            }

            @Override
            public Duration timeToBestSolution() {
                return Duration.ZERO;
            }
        };
    }

    private static final class PassthroughConvertor
            implements
            ModelConvertor<SimpleScore, ModelInput, ModelConfigOverrides, SolverModel<SimpleScore>, ModelOutput> {

        private final ModelOutput output = new ModelOutput() {
        };

        @Override
        public SolverModel<SimpleScore> toSolverModel(ModelInput modelInput, ModelConfig<ModelConfigOverrides> modelConfig,
                java.util.Optional<ModelOutput> lastModelOutput) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ModelOutput toModelOutput(SolverModel<SimpleScore> solverModel) {
            return output;
        }

        @Override
        public ModelInput applyOutputToInput(ModelInput modelInput, ModelOutput modelOutput) {
            return modelInput;
        }
    }

    private static final class MemoryStorage extends
            AbstractStorageService<ModelInput, ModelConfigOverrides, ModelInputMetrics, ModelOutputMetrics, ModelOutput, SimpleScore, ModelConstraintJustification> {

        private final Metadata<SimpleScore> metadata = new Metadata<>("run");
        private final RuntimeException storeFailure;
        private int metadataStores;

        private MemoryStorage(RuntimeException storeFailure) {
            this.storeFailure = storeFailure;
        }

        @Override
        public Metadata<SimpleScore> getMetadata(String id) {
            return metadata;
        }

        @Override
        public void storeMetadata(String id, Metadata<SimpleScore> metadata) {
            metadataStores++;
            if (storeFailure != null && metadataStores == 1) {
                throw storeFailure;
            }
        }

        @Override
        public ModelInput getModelInput(String id) {
            return new ModelInput() {
            };
        }

        @Override
        public void storeSolvedModelInput(String id, ModelInput modelInput) {
            // The solved input is not what this test checks.
        }

        @Override
        public void storeSolution(String id, ModelOutput modelOutput, Metadata<SimpleScore> metadata,
                ModelInputMetrics inputMetrics, ModelOutputMetrics outputMetrics) {
            // The terminal solution is stored before post-processing. This test does not read it back.
        }

        @Override
        protected Class<?> getModelInputClass() {
            return ModelInput.class;
        }

        @Override
        protected Class<?> getModelOutputClass() {
            return ModelOutput.class;
        }

        @Override
        protected Class<?> getInputMetricsClass() {
            return ModelInputMetrics.class;
        }

        @Override
        protected Class<?> getOutputMetricsClass() {
            return ModelOutputMetrics.class;
        }

        @Override
        protected TypeReference<Configuration<ModelConfigOverrides>> getConfigurationClass() {
            return new TypeReference<>() {
            };
        }
    }

    private static final class IdleJob implements SolverJob<SolverModel> {

        private final String id;

        private IdleJob(String id) {
            this.id = id;
        }

        @Override
        public Object getProblemId() {
            return id;
        }

        @Override
        public SolverStatus getSolverStatus() {
            return SolverStatus.NOT_SOLVING;
        }

        @Override
        public CompletableFuture<Void> addProblemChanges(List<ProblemChange<SolverModel>> problemChangeList) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void terminateEarly() {
            // The job is already finished.
        }

        @Override
        public boolean isTerminatedEarly() {
            return false;
        }

        @Override
        public SolverRunResult<SolverModel> getResult() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Duration getSolvingDuration() {
            return Duration.ZERO;
        }

        @Override
        public long getScoreCalculationCount() {
            return 0;
        }

        @Override
        public long getMoveEvaluationCount() {
            return 0;
        }

        @Override
        public ProblemSizeStatistics getProblemSizeStatistics() {
            return new ProblemSizeStatistics(0, Collections.emptySortedMap(), 0, 0, Collections.emptySortedMap(), 0);
        }

        @Override
        public long getScoreCalculationSpeed() {
            return 0;
        }

        @Override
        public long getMoveEvaluationSpeed() {
            return 0;
        }
    }
}
