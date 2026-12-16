package ai.timefold.solver.core.impl.bavet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ai.timefold.solver.core.impl.domain.variable.descriptor.VariableDescriptor;

import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Feeds facts into the root nodes of a node network.
 *
 * <p>
 * Each concrete fact class has one {@link ClassPlan}: the root nodes which accept the class,
 * and the tuple which each for-each node holds for each fact of the class.
 * Plans do not see each other, so equal facts of different classes do not fail as duplicates;
 * the solver prevents that for entities, as it fails on equal entities in the working solution.
 * Inserts, retracts and {@link #update(Object)} find the plan by class in {@link #classPlanMap}.
 * Entity updates from the score director, {@link #update(Object, VariableDescriptor)}, are the hot path;
 * they find the plan by the ordinal of the entity descriptor in {@link #entityClassPlans}, with no map lookup,
 * and skip a plan with no root nodes.
 *
 * <p>
 * A plan keeps its tuples in one of two ways:
 * <ul>
 * <li>{@link ImmediateClassPlan}, the default and the only way for problem facts:
 * one fact-to-tuple map for each for-each node.
 * An update looks the fact up in each map and updates each node at once.</li>
 * <li>{@link DeferredClassPlan}, for the classes in {@link #deferredUpdateClassSet}, such as entities with declarative shadow
 * variables: one {@link FactHandle} for each fact, with the tuples of all its for-each nodes.
 * An update only marks the handle dirty, and {@link #settle()} updates each dirty fact once in each node.
 * This pays off when a fact receives many updates between two settles,
 * but costs a second pass over the facts.</li>
 * </ul>
 * Precompute nodes are not for-each nodes; they receive every insert, update and retract at once.
 */
@NullMarked
public abstract class AbstractSession<Network_ extends AbstractBavetNodeNetwork> {

    protected final Network_ nodeNetwork;
    private final Set<Class<?>> deferredUpdateClassSet;
    private final Map<Class<?>, ClassPlan<Object>> classPlanMap;
    private final List<FactHandle<Object>> dirtyHandleList = new ArrayList<>();
    /**
     * Index is the ordinal of the entity descriptor; avoids the map lookup in {@link #update(Object, VariableDescriptor)}.
     */
    private @Nullable ClassPlan<Object>[] entityClassPlans = new ClassPlan[0];
    private @Nullable ClassPlan<Object> lastClassPlan = null;
    private boolean initialized = false;
    private boolean settled = false;

    protected AbstractSession(Network_ nodeNetwork) {
        this(nodeNetwork, Set.of());
    }

    /**
     * @param deferredUpdateClassSet updates of facts of these classes and their subclasses wait until settle;
     *        worth it for classes whose facts receive many updates between two settles
     */
    protected AbstractSession(Network_ nodeNetwork, Set<Class<?>> deferredUpdateClassSet) {
        this.nodeNetwork = nodeNetwork;
        this.deferredUpdateClassSet = deferredUpdateClassSet;
        this.classPlanMap = HashMap.newHashMap(nodeNetwork.forEachNodeCount());
    }

    public final void insert(Object fact) {
        settled = false;
        getClassPlan(fact.getClass()).insert(fact);
    }

    public final void update(Object fact) {
        settled = false;
        getClassPlan(fact.getClass()).update(fact, dirtyHandleList);
    }

    /**
     * As {@link #update(Object)}, but finds the root nodes by the ordinal of the entity descriptor.
     */
    public final void update(Object entity, VariableDescriptor<?> variableDescriptor) {
        settled = false;
        var entityOrdinal = variableDescriptor.getEntityDescriptor().getOrdinal();
        var plans = entityClassPlans;
        if (entityOrdinal < plans.length) {
            var plan = plans[entityOrdinal];
            if (plan != null && plan.factClass() == entity.getClass()) {
                if (!plan.hasNoNodes()) { // Such as shadow entities which no constraint reads directly.
                    plan.update(entity, dirtyHandleList);
                }
                return;
            }
        }
        getEntityClassPlan(entity, entityOrdinal).update(entity, dirtyHandleList);
    }

    private ClassPlan<Object> getEntityClassPlan(Object entity, int entityOrdinal) {
        var plan = getClassPlan(entity.getClass());
        if (entityOrdinal >= entityClassPlans.length) {
            entityClassPlans = Arrays.copyOf(entityClassPlans, entityOrdinal + 1);
        }
        if (entityClassPlans[entityOrdinal] == null) { // The first class wins; its subclasses use the map.
            entityClassPlans[entityOrdinal] = plan;
        }
        return plan;
    }

    public final void retract(Object fact) {
        settled = false;
        getClassPlan(fact.getClass()).retract(fact);
    }

    @SuppressWarnings("unchecked")
    private ClassPlan<Object> getClassPlan(Class<?> factClass) {
        var plan = lastClassPlan;
        if (plan != null && plan.factClass() == factClass) { // Consecutive operations often share a class.
            return plan;
        }
        // Map.computeIfAbsent() would have created lambdas on the hot path, this will not.
        plan = classPlanMap.get(factClass);
        if (plan == null) {
            var deferred = deferredUpdateClassSet.stream().anyMatch(clazz -> clazz.isAssignableFrom(factClass));
            plan = ClassPlan.of((Class<Object>) factClass, nodeNetwork.getRootNodesAcceptingType(factClass).toList(), deferred);
            classPlanMap.put(factClass, plan);
        }
        lastClassPlan = plan;
        return plan;
    }

    public final void settle() {
        if (settled) {
            return;
        }
        if (!dirtyHandleList.isEmpty()) {
            flushUpdates();
        }
        nodeNetwork.settle();
        if (!initialized && nodeNetwork.isActivationCheckComplete()) {
            var activeNodeSet = nodeNetwork.getActiveNodes();
            classPlanMap.replaceAll((factClass, plan) -> plan.withoutInactiveNodes(activeNodeSet::contains));
            // The caches hold the replaced plans; they fill again on demand.
            lastClassPlan = null;
            entityClassPlans = new ClassPlan[0];
            initialized = true;
        }
        settled = true;
    }

    private void flushUpdates() {
        for (var handleIndex = 0; handleIndex < dirtyHandleList.size(); handleIndex++) {
            dirtyHandleList.get(handleIndex).flush();
        }
        dirtyHandleList.clear();
    }

    public Network_ getNodeNetwork() {
        return nodeNetwork;
    }

}
