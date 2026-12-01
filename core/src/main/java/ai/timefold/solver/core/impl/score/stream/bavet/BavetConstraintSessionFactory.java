package ai.timefold.solver.core.impl.score.stream.bavet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintMetaModel;
import ai.timefold.solver.core.enterprise.TimefoldSolverEnterpriseService;
import ai.timefold.solver.core.impl.bavet.AbstractSession;
import ai.timefold.solver.core.impl.bavet.common.AbstractRootNode;
import ai.timefold.solver.core.impl.bavet.common.BavetAbstractConstraintStream;
import ai.timefold.solver.core.impl.bavet.common.InnerConstraintProfiler;
import ai.timefold.solver.core.impl.bavet.uni.AbstractForEachUniNode;
import ai.timefold.solver.core.impl.domain.solution.descriptor.SolutionDescriptor;
import ai.timefold.solver.core.impl.domain.variable.declarative.ConsistencyTracker;
import ai.timefold.solver.core.impl.score.constraint.ConstraintMatchPolicy;
import ai.timefold.solver.core.impl.score.stream.bavet.common.ConstraintNodeBuildHelper;
import ai.timefold.solver.core.impl.score.stream.common.inliner.AbstractScoreInliner;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

public final class BavetConstraintSessionFactory<Solution_, Score_ extends Score<Score_>> {

    private static final Logger LOGGER = LoggerFactory.getLogger(BavetConstraintSessionFactory.class);
    public static final Level CONSTRAINT_WEIGHT_LOGGING_LEVEL = Level.DEBUG;

    private final SolutionDescriptor<Solution_> solutionDescriptor;
    private final ConstraintMetaModel constraintMetaModel;
    private final @Nullable InnerConstraintProfiler constraintProfiler;
    /**
     * Entities with declarative shadow variables receive many updates per move,
     * so the session defers their updates; see {@link AbstractSession}.
     */
    private final Set<Class<?>> deferredUpdateClassSet;

    public BavetConstraintSessionFactory(SolutionDescriptor<Solution_> solutionDescriptor,
            ConstraintMetaModel constraintMetaModel, boolean profilingEnabled) {
        this.solutionDescriptor = Objects.requireNonNull(solutionDescriptor);
        this.constraintMetaModel = Objects.requireNonNull(constraintMetaModel);
        this.deferredUpdateClassSet = solutionDescriptor.getDeclarativeShadowVariableDescriptors().stream()
                .map(descriptor -> descriptor.getEntityDescriptor().getEntityClass())
                .collect(Collectors.toUnmodifiableSet());
        this.constraintProfiler = profilingEnabled
                ? TimefoldSolverEnterpriseService.loadOrFail(TimefoldSolverEnterpriseService.Feature.CONSTRAINT_PROFILING)
                        .buildConstraintProfiler()
                : null;
    }

    // ************************************************************************
    // Node creation
    // ************************************************************************

    @SuppressWarnings("unchecked")
    public BavetConstraintSession<Score_> buildSession(Solution_ workingSolution,
            ConsistencyTracker<Solution_> consistencyTracker, ConstraintMatchPolicy constraintMatchPolicy,
            boolean scoreDirectorDerived) {
        var constraintWeightSupplier = solutionDescriptor.getConstraintWeightSupplier();
        var constraints = constraintMetaModel.getConstraints();
        if (constraintWeightSupplier != null) { // Fail fast on unknown constraints.
            var knownConstraints = constraints.stream().map(Constraint::getConstraintRef).collect(Collectors.toSet());
            constraintWeightSupplier.validate(workingSolution, knownConstraints);
        }
        var scoreDefinition = solutionDescriptor.<Score_> getScoreDefinition();
        var zeroScore = scoreDefinition.getZeroScore();
        var constraintStreamSet = new LinkedHashSet<BavetAbstractConstraintStream<Solution_>>();
        var constraintWeightMap = HashMap.<Constraint, Score_> newHashMap(constraints.size());

        // Only log constraint weights if logging is enabled; otherwise we don't need to build the string.
        var constraintWeightLoggingEnabled = !scoreDirectorDerived && LOGGER.isEnabledForLevel(CONSTRAINT_WEIGHT_LOGGING_LEVEL);
        var constraintWeightString = constraintWeightLoggingEnabled
                ? new StringBuilder("Constraint weights for solution (%s):%n".formatted(workingSolution))
                : null;

        for (var constraint : constraints) {
            var constraintRef = constraint.getConstraintRef();
            var castConstraint = (BavetConstraint<Solution_>) constraint;
            var defaultConstraintWeight = castConstraint.getConstraintWeight();
            var constraintWeight = (Score_) castConstraint.extractConstraintWeight(workingSolution);
            if (!constraintWeight.equals(zeroScore)) {
                if (constraintWeightLoggingEnabled) {
                    if (defaultConstraintWeight != null && !defaultConstraintWeight.equals(constraintWeight)) {
                        constraintWeightString.append("  Constraint (%s) weight overridden to (%s) from (%s).%n"
                                .formatted(constraintRef, constraintWeight, defaultConstraintWeight));
                    } else {
                        constraintWeightString
                                .append("  Constraint (%s) weight set to (%s).%n".formatted(constraintRef, constraintWeight));
                    }
                }
                /*
                 * Relies on BavetConstraintFactory#share(Stream_) occurring for all constraint stream instances
                 * to ensure there are no 2 equal ConstraintStream instances (with different child stream lists).
                 */
                castConstraint.collectActiveConstraintStreams(constraintStreamSet);
                constraintWeightMap.put(constraint, constraintWeight);
            } else {
                if (constraintWeightLoggingEnabled) {
                    /*
                     * Filter out nodes that only lead to constraints with zero weight.
                     * Note: Node sharing happens earlier, in BavetConstraintFactory#share(Stream_).
                     */
                    constraintWeightString.append("  Constraint (%s) disabled.%n".formatted(constraintRef));
                }
            }
        }

        var scoreInliner = AbstractScoreInliner.buildScoreInliner(scoreDefinition, constraintWeightMap, constraintMatchPolicy);
        if (constraintStreamSet.isEmpty()) {
            LOGGER.warn("No constraints enabled for solution ({}).", workingSolution);
            return new BavetConstraintSession<>(scoreInliner);
        }

        if (constraintWeightLoggingEnabled) {
            LOGGER.atLevel(CONSTRAINT_WEIGHT_LOGGING_LEVEL).log(constraintWeightString.toString().trim());
        }
        return new BavetConstraintSession<>(scoreInliner,
                buildNodeNetwork(workingSolution, consistencyTracker, constraintStreamSet, scoreInliner, constraintProfiler,
                        constraintMatchPolicy.isIndictmentsEnabled(), scoreDirectorDerived),
                deferredUpdateClassSet);
    }

    private ConstraintStreamsBavetNodeNetwork buildNodeNetwork(Solution_ workingSolution,
            ConsistencyTracker<Solution_> consistencyTracker, Set<BavetAbstractConstraintStream<Solution_>> constraintStreamSet,
            AbstractScoreInliner<Score_> scoreInliner, InnerConstraintProfiler profiler,
            boolean indictmentsEnabled,
            boolean scoreDirectorDerived) {
        var buildHelper =
                new ConstraintNodeBuildHelper<>(consistencyTracker, constraintStreamSet, scoreInliner, indictmentsEnabled,
                        profiler);
        var declaredClassToNodeMap = new LinkedHashMap<Class<?>, List<AbstractRootNode<?>>>();
        var nodeList =
                buildHelper.buildNodeList(constraintStreamSet, buildHelper, BavetAbstractConstraintStream::buildNode, node -> {
                    if (!(node instanceof AbstractRootNode<?> tupleSourceRoot)) {
                        return;
                    }

                    if (tupleSourceRoot instanceof AbstractForEachUniNode<?> forEachUniNode) {
                        var forEachClass = forEachUniNode.getForEachClass();
                        var forEachUniNodeList = declaredClassToNodeMap.computeIfAbsent(forEachClass, k -> new ArrayList<>(2));
                        if (forEachUniNodeList.stream().filter(sourceNode -> sourceNode instanceof AbstractForEachUniNode<?>)
                                .count() == 3) {
                            // Each class can have at most three forEach nodes: one including everything, one including consistent + null vars, the last consistent + no null vars.
                            throw new IllegalStateException(
                                    "Impossible state: For class (%s) there are already 3 nodes (%s), not adding another (%s)."
                                            .formatted(forEachClass, forEachUniNodeList, forEachUniNode));
                        }
                        forEachUniNodeList.add(forEachUniNode);
                    } else {
                        for (var sourceClass : tupleSourceRoot.getSourceClasses()) {
                            var forEachUniNodeList =
                                    declaredClassToNodeMap.computeIfAbsent(sourceClass, k -> new ArrayList<>(2));
                            forEachUniNodeList.add(tupleSourceRoot);
                        }
                    }
                });
        var constraintToScorerMap = scoreInliner.getConstraints()
                .stream()
                .map(constraint -> (BavetConstraint<Solution_>) constraint)
                .collect(Collectors.toMap(Function.identity(),
                        constraint -> buildHelper.getScorer(constraint.getScoringConstraintStream()), (a, b) -> a,
                        LinkedHashMap::new));

        if (constraintProfiler != null) {
            constraintProfiler.registerNodeGraph(workingSolution, nodeList, scoreInliner.getConstraints(),
                    buildHelper::getNodeCreatingStream, buildHelper::findParentNode);
        }

        return buildHelper.buildNodeNetwork(nodeList, declaredClassToNodeMap, (Map) constraintToScorerMap,
                scoreDirectorDerived);
    }

}
