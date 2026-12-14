package ai.timefold.solver.service.quarkus.deployment;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.stream.ConstraintMetaModel;
import ai.timefold.solver.quarkus.deployment.api.ConstraintMetaModelBuildItem;
import ai.timefold.solver.service.definition.api.SolverModel;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelConfigOverrides;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelInput;
import ai.timefold.solver.service.definition.api.dto.dataset.ModelOutput;
import ai.timefold.solver.service.definition.api.dto.scoreanalysis.ModelConstraintJustification;
import ai.timefold.solver.service.definition.api.dto.validation.issue.AbstractIssue;
import ai.timefold.solver.service.definition.api.metrics.ModelInputMetrics;
import ai.timefold.solver.service.definition.api.metrics.ModelOutputMetrics;
import ai.timefold.solver.service.definition.impl.validation.AbstractLegacyIssue;
import ai.timefold.solver.service.definition.impl.validation.JsonMappingError;
import ai.timefold.solver.service.quarkus.deployment.builditem.ModelComponentsBuildItem;
import ai.timefold.solver.service.quarkus.deployment.util.ProcessorUtils;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.Type;
import org.objectweb.asm.ClassVisitor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.BytecodeTransformerBuildItem;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.IndexDependencyBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveHierarchyBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveHierarchyIgnoreWarningBuildItem;
import io.quarkus.gizmo.Gizmo;

class TimefoldModelsProcessor {
    private static final Logger LOGGER = LoggerFactory.getLogger(TimefoldModelsProcessor.class);

    private static final String FEATURE = "platform-models";

    private static final DotName ENTERPRISE_FEATURES =
            DotName.createSimple("ai.timefold.solver.enterprise.service.definition.impl.EnterpriseFeatures");

    private static final DotName MODEL_INPUT = DotName.createSimple(ModelInput.class.getName());

    private static final DotName SOLVER_MODEL = DotName.createSimple(SolverModel.class.getName());

    private static final DotName MODEL_OUTPUT = DotName.createSimple(ModelOutput.class.getName());

    private static final DotName MODEL_CONFIG_OVERRIDES = DotName.createSimple(ModelConfigOverrides.class.getName());

    private static final DotName MODEL_INPUT_METRICS = DotName.createSimple(ModelInputMetrics.class.getName());

    private static final DotName MODEL_OUTPUT_METRICS = DotName.createSimple(ModelOutputMetrics.class.getName());

    private static final DotName MODEL_CONSTRAINT_JUSTIFICATION =
            DotName.createSimple(ModelConstraintJustification.class.getName());

    private static final DotName ABSTRACT_ISSUE = DotName.createSimple(AbstractIssue.class.getName());

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    void discoverModelComponents(CombinedIndexBuildItem combinedIndex,
            ConstraintMetaModelBuildItem constraintMetaModelBuildItem,
            BuildProducer<ModelComponentsBuildItem> modelComponentsProducer) {

        ClassInfo solverModel = ProcessorUtils.findRequiredLastInHierarchyType(SOLVER_MODEL,
                combinedIndex.getIndex()::getAllKnownImplementations);
        var modelInputDetected = ProcessorUtils.findLastInHierarchyType(MODEL_INPUT,
                combinedIndex.getIndex()::getAllKnownImplementations);
        var modelOutputDetected = ProcessorUtils.findLastInHierarchyType(MODEL_OUTPUT,
                combinedIndex.getIndex()::getAllKnownImplementations);

        ClassInfo modelInput;
        ClassInfo modelOutput;
        if (modelInputDetected.isEmpty() && modelOutputDetected.isEmpty()) { // Assume the solver model is also the input and output
            modelInput = solverModel;
            modelOutput = solverModel;
        } else {
            if (modelInputDetected.isEmpty()) {
                throw new IllegalStateException(missingModelInputOrOutputMessage(MODEL_INPUT, MODEL_OUTPUT,
                        modelOutputDetected.get(), solverModel));
            }
            if (modelOutputDetected.isEmpty()) {
                throw new IllegalStateException(missingModelInputOrOutputMessage(MODEL_OUTPUT, MODEL_INPUT,
                        modelInputDetected.get(), solverModel));
            }
            modelInput = modelInputDetected.get();
            modelOutput = modelOutputDetected.get();
        }

        ClassInfo modelConfig = ProcessorUtils.findLastInHierarchyType(MODEL_CONFIG_OVERRIDES, combinedIndex.getIndex());
        ClassInfo modelInputMetrics = ProcessorUtils.findLastInHierarchyType(MODEL_INPUT_METRICS, combinedIndex.getIndex());
        ClassInfo modelOutputMetrics = ProcessorUtils.findLastInHierarchyType(MODEL_OUTPUT_METRICS, combinedIndex.getIndex());
        /*
         * The ModelConstraintJustification usually has as many implementations as there are different constraints
         * in the model.
         * The model then defines a sub-interface of ModelConstraintJustification to control the polymorphism e.g.
         * for the purpose of serialization and validation.
         */
        ClassInfo modelConstraintJustification =
                ProcessorUtils.getFirstDirectSubInterfaceOrImplementorOf(MODEL_CONSTRAINT_JUSTIFICATION,
                        combinedIndex.getIndex());

        ClassInfo validationIssueSuperType = detectValidationIssueSuperType(combinedIndex.getIndex());

        Optional<Type> scoreClazzType = lookupScoreClass(combinedIndex);

        // if no Score class is detected, fail fast
        ClassInfo modelScoreClass = scoreClazzType.map(type -> combinedIndex.getIndex().getClassByName(type.name()))
                .orElseThrow(() -> new IllegalStateException("At least one %s class has to provide a %s."
                        .formatted(PlanningSolution.class.getSimpleName(), PlanningScore.class.getSimpleName())));

        ConstraintMetaModel constraintMetaModel = createConstraintMetaModel(constraintMetaModelBuildItem);

        boolean enterprise = combinedIndex.getIndex().getClassByName(ENTERPRISE_FEATURES) != null;

        ModelComponentsBuildItem modelComponentsBuildItem =
                new ModelComponentsBuildItem(enterprise, solverModel, modelInput, modelOutput, modelConfig, modelInputMetrics,
                        modelOutputMetrics, modelConstraintJustification, validationIssueSuperType, modelScoreClass,
                        constraintMetaModel);
        LOGGER.debug("Detected model components: {}", modelComponentsBuildItem);
        modelComponentsProducer.produce(modelComponentsBuildItem);
    }

    private static String missingModelInputOrOutputMessage(DotName missingType, DotName presentType,
            ClassInfo presentImplementor, ClassInfo solverModel) {
        return """
                There is no implementor of %s, but the class (%s) implements %s.
                Maybe implement %s too, or implement neither of them to use the solver model (%s) as both the model input and the model output."""
                .formatted(missingType.withoutPackagePrefix(), presentImplementor.name(), presentType.withoutPackagePrefix(),
                        missingType.withoutPackagePrefix(), solverModel.name());
    }

    /**
     * When the solver model is also the model input and the model output,
     * adds {@link ModelInput} and {@link ModelOutput} to the interfaces of the solver model class.
     * <p>
     * The generic service types bound their type parameters to {@link ModelInput} and {@link ModelOutput}.
     * Type erasure makes these bounds the runtime types of the constructor and method parameters,
     * so the solver model class must implement both interfaces at runtime.
     */
    @BuildStep
    void addModelInputAndOutputInterfacesToSolverModel(ModelComponentsBuildItem modelComponentsBuildItem,
            BuildProducer<BytecodeTransformerBuildItem> bytecodeTransformerProducer) {
        var solverModel = modelComponentsBuildItem.getSolverModel();
        if (!solverModel.equals(modelComponentsBuildItem.getModelInput())
                || !solverModel.equals(modelComponentsBuildItem.getModelOutput())) {
            return;
        }

        // Check if the class implementing the SolverModel already implements some of the target interfaces.
        var implementsModelInput = false;
        var implementsModelOutput = false;
        for (var interfaceName : solverModel.interfaceNames()) {
            if (interfaceName.equals(MODEL_INPUT)) {
                implementsModelInput = true;
            }
            if (interfaceName.equals(MODEL_OUTPUT)) {
                implementsModelOutput = true;
            }
        }

        if (implementsModelInput && implementsModelOutput) {
            return; // Nothing more to do.
        }

        if (implementsModelInput && !implementsModelOutput || implementsModelOutput && !implementsModelInput) {
            throw new IllegalStateException("""
                    The %s implementing class (%s) must either implement both %s and %s or none of them."""
                    .formatted(SOLVER_MODEL, solverModel.name().withoutPackagePrefix(),
                            MODEL_INPUT.withoutPackagePrefix(), MODEL_OUTPUT.withoutPackagePrefix()));
        }

        var missingInterfaces = Stream.of(MODEL_INPUT, MODEL_OUTPUT)
                .map(interfaceName -> interfaceName.toString().replace('.', '/'))
                .toList();
        LOGGER.debug("Adding interfaces ({}) to the solver model ({}).", missingInterfaces, solverModel.name());
        bytecodeTransformerProducer.produce(new BytecodeTransformerBuildItem.Builder()
                .setClassToTransform(solverModel.name().toString())
                .setVisitorFunction((className, classVisitor) -> new AddInterfacesClassVisitor(classVisitor, missingInterfaces))
                .build());
    }

    private static final class AddInterfacesClassVisitor extends ClassVisitor {

        private final List<String> addedInterfaces;

        private AddInterfacesClassVisitor(ClassVisitor classVisitor, List<String> addedInterfaces) {
            super(Gizmo.ASM_API_VERSION, classVisitor);
            this.addedInterfaces = addedInterfaces;
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            var newInterfaces = Stream.concat(Stream.of(interfaces), addedInterfaces.stream())
                    .distinct()
                    .toArray(String[]::new);
            // A generic class lists its interfaces in the signature too; keep both lists consistent.
            var newSignature = signature == null ? null
                    : signature + addedInterfaces.stream()
                            .map(interfaceName -> "L" + interfaceName + ";")
                            .collect(Collectors.joining());
            super.visit(version, access, name, newSignature, superName, newInterfaces);
        }
    }

    private ClassInfo detectValidationIssueSuperType(IndexView indexView) {
        Optional<ClassInfo> validationLegacyIssueSuperType =
                ProcessorUtils.getDirectSubclassExcluding(indexView, DotName.createSimple(AbstractLegacyIssue.class),
                        // defined by the SDK
                        DotName.createSimple(JsonMappingError.class));
        if (validationLegacyIssueSuperType.isPresent()) {
            return validationLegacyIssueSuperType.get();
        } else {
            return ProcessorUtils.getDirectSubclassExcluding(indexView, ABSTRACT_ISSUE,
                    DotName.createSimple(AbstractLegacyIssue.class))
                    .orElse(indexView.getClassByName(ABSTRACT_ISSUE));
        }
    }

    private static ConstraintMetaModel createConstraintMetaModel(ConstraintMetaModelBuildItem constraintMetaModelBuildItem) {
        if (constraintMetaModelBuildItem.constraintMetaModelsBySolverNames().isEmpty()) {
            return null;
        }
        if (constraintMetaModelBuildItem.constraintMetaModelsBySolverNames().size() > 1) {
            throw new IllegalStateException("Only a single solver configuration is supported.");
        }

        return constraintMetaModelBuildItem.constraintMetaModelsBySolverNames().values().iterator().next();
    }

    @BuildStep
    void registerTypesForReflection(ModelComponentsBuildItem modelComponentsBuildItem,
            BuildProducer<ReflectiveHierarchyBuildItem> reflectiveClassHierarchyProducer) {

        ClassInfo modelInput = modelComponentsBuildItem.getModelInput();
        ClassInfo modelOutput = modelComponentsBuildItem.getModelOutput();
        ClassInfo modelConfig = modelComponentsBuildItem.getModelConfigOverrides();
        ClassInfo modelInputMetrics = modelComponentsBuildItem.getModelInputMetrics();
        ClassInfo modelOutputMetrics = modelComponentsBuildItem.getModelOutputMetrics();

        // register all model specific classes that are accessible via REST api
        reflectiveClassHierarchyProducer
                .produce(ReflectiveHierarchyBuildItem.builder(
                        modelInput.name())
                        .serialization(true).build());
        reflectiveClassHierarchyProducer
                .produce(ReflectiveHierarchyBuildItem.builder(
                        modelOutput.name())
                        .serialization(true).build());
        reflectiveClassHierarchyProducer
                .produce(ReflectiveHierarchyBuildItem.builder(
                        modelConfig.name())
                        .serialization(true).build());
        reflectiveClassHierarchyProducer
                .produce(ReflectiveHierarchyBuildItem.builder(
                        modelInputMetrics.name())
                        .serialization(true).build());
        reflectiveClassHierarchyProducer
                .produce(ReflectiveHierarchyBuildItem.builder(
                        modelOutputMetrics.name())
                        .serialization(true).build());
    }

    @BuildStep
    public ReflectiveHierarchyIgnoreWarningBuildItem ignoreJavaClassWarnings() {
        return new ReflectiveHierarchyIgnoreWarningBuildItem(
                dotName -> dotName.toString().equals(Score.class.getCanonicalName()));
    }

    @BuildStep
    void indexDependencies(BuildProducer<IndexDependencyBuildItem> indexDependency) {
        indexDependency.produce(new IndexDependencyBuildItem("io.micrometer", "micrometer-core"));
    }

    private Optional<Type> lookupScoreClass(CombinedIndexBuildItem combinedIndex) {
        Collection<AnnotationInstance> planningSolutions = combinedIndex.getIndex().getAnnotations(PlanningSolution.class);

        if (planningSolutions.isEmpty()) {
            return Optional.empty();
        }
        if (planningSolutions.size() == 1) {
            // look up for planning score class used within planning solution
            ClassInfo planningSolution = planningSolutions.iterator().next().target().asClass();
            return detectScoreClass(combinedIndex, planningSolution);
        } else {
            // more than 1 planning solutions found
            List<Type> planningScoreTypes =
                    planningSolutions.stream().map(planningSolution -> detectScoreClass(combinedIndex,
                            planningSolution.target().asClass())).filter(Optional::isPresent).map(Optional::get)
                            .filter(Objects::nonNull)
                            .toList();
            if (planningScoreTypes.size() > 1) {
                String planningSolutionClassNames =
                        planningSolutions.stream().map(planningSolution -> planningSolution.target().asClass().simpleName())
                                .collect(Collectors.joining(","));
                throw new IllegalStateException("Multiple planning solution classes that declare a %s found: %s"
                        .formatted(PlanningScore.class.getSimpleName(), planningSolutionClassNames));
            }

            return planningScoreTypes.stream().findFirst();
        }
    }

    private Optional<Type> detectScoreClass(CombinedIndexBuildItem combinedIndex, ClassInfo planningSolution) {
        ClassInfo classToCheckForScore = planningSolution;
        Optional<Type> scoreType = Optional.empty();

        while (scoreType.isEmpty() && classToCheckForScore != null) {
            final ClassInfo classToCheck = classToCheckForScore;
            scoreType = combinedIndex.getIndex().getAnnotations(PlanningScore.class).stream()
                    .map(annotationInstance -> {
                        if (annotationInstance.target().kind() == AnnotationTarget.Kind.FIELD
                                && annotationInstance.target().asField().declaringClass() == classToCheck) {
                            return annotationInstance.target().asField().type();
                        }

                        if (annotationInstance.target().kind() == AnnotationTarget.Kind.METHOD
                                && annotationInstance.target().asMethod().declaringClass() == classToCheck) {
                            return annotationInstance.target().asMethod().returnType();
                        }

                        return null;
                    }).filter(Objects::nonNull).findFirst();
            classToCheckForScore = combinedIndex.getIndex().getClassByName(classToCheckForScore.superClassType().name());
        }
        return scoreType;
    }

}
