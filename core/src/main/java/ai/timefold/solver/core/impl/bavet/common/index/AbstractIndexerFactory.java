package ai.timefold.solver.core.impl.bavet.common.index;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import ai.timefold.solver.core.api.function.QuadFunction;
import ai.timefold.solver.core.api.function.TriFunction;
import ai.timefold.solver.core.enterprise.TimefoldSolverEnterpriseService;
import ai.timefold.solver.core.impl.bavet.bi.joiner.DefaultBiJoiner;
import ai.timefold.solver.core.impl.bavet.common.joiner.AbstractJoiner;
import ai.timefold.solver.core.impl.bavet.common.joiner.JoinerType;
import ai.timefold.solver.core.impl.bavet.common.tuple.BiTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.InTupleStorePositionTracker;
import ai.timefold.solver.core.impl.bavet.common.tuple.QuadTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.TriTuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.Tuple;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;
import ai.timefold.solver.core.impl.bavet.penta.joiner.DefaultPentaJoiner;
import ai.timefold.solver.core.impl.bavet.quad.joiner.DefaultQuadJoiner;
import ai.timefold.solver.core.impl.bavet.tri.joiner.DefaultTriJoiner;
import ai.timefold.solver.core.impl.neighborhood.stream.joiner.DefaultBiNeighborhoodsJoiner;

/**
 * Builds the key extractors and the indexes of the indexed join and ifExists nodes.
 * Subclasses decide which {@link JoinIndex} a node gets;
 * {@link DefaultIndexerFactory} is the default, and {@link #of(AbstractJoiner)} selects the subclass.
 * <p>
 * {@link Indexer Indexers} form a parent-child hierarchy,
 * each child has exactly one parent.
 * {@link LeafIndexer} is always at the bottom of the hierarchy,
 * never a parent unless it is the only indexer.
 * Parent indexers delegate to their children,
 * until they reach the ultimate {@link LeafIndexer}.
 * <p>
 * Example 1: EQUAL+LESS_THAN joiner will become EqualIndexer -> ComparisonIndexer -> NoneIndexer.
 * <p>
 * Indexers have an id, which is the position of the indexer in the chain.
 * Top-most indexer has id 0, and the id increases as we go down the hierarchy.
 * Each {@link Tuple tuple} is assigned an
 * {@link CompositeKey} instance,
 * which determines its location in the index.
 * {@link CompositeKey} instances are built from
 * {@link AbstractJoiner joiners}
 * using methods such as {@link #buildUniLeftKeysExtractor()} and {@link #buildRightKeysExtractor()}.
 * Each {@link CompositeKey#get(int) index keyFunction} has an
 * id,
 * and this id matches the id of the indexer;
 * each keyFunction in {@link CompositeKey} is associated with a
 * single indexer.
 * <p>
 * Each joiner is one level, with one indexer.
 *
 * @param <Right_>
 */
public abstract class AbstractIndexerFactory<Right_> {

    private final AbstractJoiner<Right_> joiner;

    /**
     * @return the factory of the edition in use
     */
    public static <Right_> AbstractIndexerFactory<Right_> of(AbstractJoiner<Right_> joiner) {
        return TimefoldSolverEnterpriseService.loadOrDefault(service -> service.buildIndexerFactory(joiner),
                () -> new DefaultIndexerFactory<>(joiner));
    }

    protected AbstractIndexerFactory(AbstractJoiner<Right_> joiner) {
        this.joiner = joiner;
    }

    public AbstractJoiner<Right_> getJoiner() {
        return joiner;
    }

    public boolean hasJoiners() {
        return joiner.getJoinerCount() > 0;
    }

    public <A> Function<A, Object> buildUniLeftFactKeysExtractor() {
        return buildUniFactKeysExtractor(getMappingExtractor());
    }

    public <A> UniKeysExtractor<A> buildUniLeftKeysExtractor() {
        return buildUniTupleKeysExtractor(getMappingExtractor());
    }

    private <A> IntFunction<Function<A, Object>> getMappingExtractor() {
        if (joiner instanceof DefaultBiJoiner<?, Right_> castJoiner) {
            return i -> (Function<A, Object>) castJoiner.getLeftMapping(i);
        } else if (joiner instanceof DefaultBiNeighborhoodsJoiner<?, Right_> castJoiner) {
            return i -> (Function<A, Object>) castJoiner.getLeftMapping(i);
        } else {
            throw new IllegalStateException("Impossible state: The joiner (%s) is neither %s nor %s."
                    .formatted(joiner.getClass(), DefaultBiJoiner.class, DefaultBiNeighborhoodsJoiner.class));
        }
    }

    private <A> Function<A, Object> buildUniFactKeysExtractor(IntFunction<Function<A, Object>> mappingExtractor) {
        var joinerCount = joiner.getJoinerCount();
        if (joinerCount == 0) {
            return a -> CompositeKey.none();
        } else if (joinerCount == 1) {
            var keyFunction = mappingExtractor.apply(0);
            return a -> CompositeKey.of(keyFunction.apply(a));
        }
        return combineFactKeysExtractor(buildKeyFunctionList(mappingExtractor));
    }

    /**
     * Tuple-typed counterpart of {@link #buildUniFactKeysExtractor(IntFunction)}.
     * Kept separate
     * (instead of wrapping the fact extractor with a {@code tuple -> factExtractor.apply(tuple.getA())} layer)
     * because this feeds the indexed join/if-exists hot path,
     * where every tuple insert, update, and retract pays for the extra call.
     */
    private <A> UniKeysExtractor<A> buildUniTupleKeysExtractor(IntFunction<Function<A, Object>> mappingExtractor) {
        var joinerCount = joiner.getJoinerCount();
        if (joinerCount == 0) {
            return tuple -> CompositeKey.none();
        } else if (joinerCount == 1) {
            var keyFunction = mappingExtractor.apply(0);
            return tuple -> CompositeKey.of(keyFunction.apply(tuple.getA()));
        }
        return combineTupleKeysExtractor(buildKeyFunctionList(mappingExtractor));
    }

    private <A> List<Function<A, Object>> buildKeyFunctionList(IntFunction<Function<A, Object>> mappingExtractor) {
        var joinerCount = joiner.getJoinerCount();
        var keyFunctionList = new ArrayList<Function<A, Object>>(joinerCount);
        for (var i = 0; i < joinerCount; i++) {
            keyFunctionList.add(mappingExtractor.apply(i));
        }
        return keyFunctionList;
    }

    private static <A> Function<A, Object> combineFactKeysExtractor(List<Function<A, Object>> keyFunctionList) {
        var keyFunctionCount = keyFunctionList.size();
        return switch (keyFunctionCount) {
            case 1 -> {
                var keyFunction = keyFunctionList.getFirst();
                yield a -> CompositeKey.of(keyFunction.apply(a));
            }
            case 2 -> {
                var keyFunction1 = keyFunctionList.getFirst();
                var keyFunction2 = keyFunctionList.getLast();
                yield a -> CompositeKey.of(keyFunction1.apply(a), keyFunction2.apply(a));
            }
            default -> a -> {
                var arr = new Object[keyFunctionCount];
                for (var i = 0; i < keyFunctionCount; i++) {
                    arr[i] = keyFunctionList.get(i).apply(a);
                }
                return CompositeKey.ofMany(arr);
            };
        };
    }

    private static <A> UniKeysExtractor<A> combineTupleKeysExtractor(List<Function<A, Object>> keyFunctionList) {
        var keyFunctionCount = keyFunctionList.size();
        return switch (keyFunctionCount) {
            case 1 -> {
                var keyFunction = keyFunctionList.getFirst();
                yield tuple -> CompositeKey.of(keyFunction.apply(tuple.getA()));
            }
            case 2 -> {
                var keyFunction1 = keyFunctionList.getFirst();
                var keyFunction2 = keyFunctionList.getLast();
                yield tuple -> {
                    var a = tuple.getA();
                    return CompositeKey.of(keyFunction1.apply(a), keyFunction2.apply(a));
                };
            }
            default -> tuple -> {
                var a = tuple.getA();
                var arr = new Object[keyFunctionCount];
                for (var i = 0; i < keyFunctionCount; i++) {
                    arr[i] = keyFunctionList.get(i).apply(a);
                }
                return CompositeKey.ofMany(arr);
            };
        };
    }

    @SuppressWarnings("unchecked")
    public <A, B> BiKeysExtractor<A, B> buildBiLeftKeysExtractor() {
        var joinerCount = joiner.getJoinerCount();
        var castJoiner = (DefaultTriJoiner<A, B, Right_>) joiner;
        if (joinerCount == 0) {
            return tuple -> CompositeKey.none();
        } else if (joinerCount == 1) {
            return toKeysExtractor(castJoiner.getLeftMapping(0));
        }
        var keyFunctionList = new ArrayList<BiFunction<A, B, Object>>(joinerCount);
        for (var i = 0; i < joinerCount; i++) {
            keyFunctionList.add(castJoiner.getLeftMapping(i));
        }
        var keyFunctionCount = keyFunctionList.size();
        return switch (keyFunctionCount) {
            case 1 -> toKeysExtractor(keyFunctionList.getFirst());
            case 2 -> {
                var keyFunction1 = keyFunctionList.getFirst();
                var keyFunction2 = keyFunctionList.getLast();
                yield tuple -> {
                    var a = tuple.getA();
                    var b = tuple.getB();
                    return CompositeKey.of(keyFunction1.apply(a, b), keyFunction2.apply(a, b));
                };
            }
            default -> tuple -> {
                var a = tuple.getA();
                var b = tuple.getB();
                var arr = new Object[keyFunctionCount];
                for (var i = 0; i < keyFunctionCount; i++) {
                    arr[i] = keyFunctionList.get(i).apply(a, b);
                }
                return CompositeKey.ofMany(arr);
            };
        };
    }

    private static <A, B> BiKeysExtractor<A, B> toKeysExtractor(BiFunction<A, B, Object> keyFunction) {
        return tuple -> CompositeKey.of(keyFunction.apply(tuple.getA(), tuple.getB()));
    }

    @SuppressWarnings("unchecked")
    public <A, B, C> TriKeysExtractor<A, B, C> buildTriLeftKeysExtractor() {
        var joinerCount = joiner.getJoinerCount();
        var castJoiner = (DefaultQuadJoiner<A, B, C, Right_>) joiner;
        if (joinerCount == 0) {
            return tuple -> CompositeKey.none();
        } else if (joinerCount == 1) {
            return toKeysExtractor(castJoiner.getLeftMapping(0));
        }
        var keyFunctionList = new ArrayList<TriFunction<A, B, C, Object>>(joinerCount);
        for (var i = 0; i < joinerCount; i++) {
            keyFunctionList.add(castJoiner.getLeftMapping(i));
        }
        var keyFunctionCount = keyFunctionList.size();
        return switch (keyFunctionCount) {
            case 1 -> toKeysExtractor(keyFunctionList.getFirst());
            case 2 -> {
                var keyFunction1 = keyFunctionList.getFirst();
                var keyFunction2 = keyFunctionList.getLast();
                yield tuple -> {
                    var a = tuple.getA();
                    var b = tuple.getB();
                    var c = tuple.getC();
                    return CompositeKey.of(keyFunction1.apply(a, b, c), keyFunction2.apply(a, b, c));
                };
            }
            default -> tuple -> {
                var a = tuple.getA();
                var b = tuple.getB();
                var c = tuple.getC();
                var arr = new Object[keyFunctionCount];
                for (var i = 0; i < keyFunctionCount; i++) {
                    arr[i] = keyFunctionList.get(i).apply(a, b, c);
                }
                return CompositeKey.ofMany(arr);
            };
        };
    }

    private static <A, B, C> TriKeysExtractor<A, B, C> toKeysExtractor(TriFunction<A, B, C, Object> keyFunction) {
        return tuple -> CompositeKey.of(keyFunction.apply(tuple.getA(), tuple.getB(), tuple.getC()));
    }

    @SuppressWarnings("unchecked")
    public <A, B, C, D> QuadKeysExtractor<A, B, C, D> buildQuadLeftKeysExtractor() {
        var joinerCount = joiner.getJoinerCount();
        var castJoiner = (DefaultPentaJoiner<A, B, C, D, Right_>) joiner;
        if (joinerCount == 0) {
            return tuple -> CompositeKey.none();
        } else if (joinerCount == 1) {
            return toKeysExtractor(castJoiner.getLeftMapping(0));
        }
        var keyFunctionList = new ArrayList<QuadFunction<A, B, C, D, Object>>(joinerCount);
        for (var i = 0; i < joinerCount; i++) {
            keyFunctionList.add(castJoiner.getLeftMapping(i));
        }
        var keyFunctionCount = keyFunctionList.size();
        return switch (keyFunctionList.size()) {
            case 1 -> toKeysExtractor(keyFunctionList.getFirst());
            case 2 -> {
                var keyFunction1 = keyFunctionList.getFirst();
                var keyFunction2 = keyFunctionList.getLast();
                yield tuple -> {
                    var a = tuple.getA();
                    var b = tuple.getB();
                    var c = tuple.getC();
                    var d = tuple.getD();
                    return CompositeKey.of(keyFunction1.apply(a, b, c, d), keyFunction2.apply(a, b, c, d));
                };
            }
            default -> tuple -> {
                var a = tuple.getA();
                var b = tuple.getB();
                var c = tuple.getC();
                var d = tuple.getD();
                var arr = new Object[keyFunctionCount];
                for (var i = 0; i < keyFunctionCount; i++) {
                    arr[i] = keyFunctionList.get(i).apply(a, b, c, d);
                }
                return CompositeKey.ofMany(arr);
            };
        };
    }

    private static <A, B, C, D> QuadKeysExtractor<A, B, C, D> toKeysExtractor(QuadFunction<A, B, C, D, Object> keyFunction) {
        return tuple -> CompositeKey.of(keyFunction.apply(tuple.getA(), tuple.getB(), tuple.getC(), tuple.getD()));
    }

    public UniKeysExtractor<Right_> buildRightKeysExtractor() {
        return buildUniTupleKeysExtractor(joiner::getRightMapping);
    }

    /**
     * Builds the indexer of one side as a chain of community indexers, one per level.
     * Random-access callers (Neighborhoods datasets) use it directly.
     */
    public final <T> Indexer<T> buildIndexer(boolean isLeftBridge) {
        Supplier<Indexer<T>> backendSupplier =
                joiner.requiresRandomAccess() ? RandomAccessLeafIndexer::new : LinkedListLeafIndexer::new;
        if (!hasJoiners()) { // NoneJoiner results in a bare backend (NoneIndexer).
            return backendSupplier.get();
        }
        return buildIndexerChain(isLeftBridge, 0, backendSupplier).get();
    }

    /**
     * Builds the indexer chain for levels {@code [fromLevelInclusive, last]}, children-first,
     * and returns a supplier of its top indexer.
     */
    protected final <T> Supplier<Indexer<T>> buildIndexerChain(boolean isLeftBridge, int fromLevelInclusive,
            Supplier<Indexer<T>> backendSupplier) {
        return buildIndexerChain(isLeftBridge, fromLevelInclusive, joiner.getJoinerCount(), backendSupplier);
    }

    /**
     * Builds the indexer chain for levels {@code [fromLevelInclusive, toLevelExclusive)}, children-first,
     * on top of {@code downstreamSupplier}, and returns a supplier of its top indexer.
     * Level ids (hence the {@link KeyUnpacker#composite(int)} ids)
     * are anchored to the FULL chain;
     * the bounds only limit which levels are built.
     * Therefore a suffix built with {@code fromLevelInclusive == 1} still uses
     * {@code KeyUnpacker.composite(1)} for its top level.
     * With only one level, the key is the level key itself, so that level uses {@link KeyUnpacker#single()}.
     *
     * @param downstreamSupplier the indexer below the lowest built level
     */
    protected final <T> Supplier<Indexer<T>> buildIndexerChain(boolean isLeftBridge, int fromLevelInclusive,
            int toLevelExclusive, Supplier<Indexer<T>> downstreamSupplier) {
        // Build children-first, so iterate the levels bottom-up (the leaf is the highest indexPropertyId).
        var levelCount = joiner.getJoinerCount();
        var downstreamIndexerSupplier = downstreamSupplier;
        for (var indexPropertyId = toLevelExclusive - 1; indexPropertyId >= fromLevelInclusive; indexPropertyId--) {
            var joinerType = joiner.getJoinerType(indexPropertyId);
            KeyUnpacker<?> keyUnpacker =
                    levelCount == 1 ? KeyUnpacker.single() : KeyUnpacker.composite(indexPropertyId);
            var actualDownstreamIndexerSupplier = downstreamIndexerSupplier;
            downstreamIndexerSupplier =
                    () -> buildIndexerPart(isLeftBridge, joinerType, keyUnpacker, actualDownstreamIndexerSupplier);
        }
        return downstreamIndexerSupplier;
    }

    /**
     * Builds the index of a node with two inputs (join, ifExists), for both of its sides.
     * It may reserve tuple-store slots from the tracker.
     *
     * @param <L> the left element type (a left tuple, or the counter of a left tuple for ifExists)
     * @param <R> the right element type (a right tuple)
     */
    public abstract <L, R> JoinIndex<L, R> buildJoinIndex(InTupleStorePositionTracker tupleStorePositionTracker);

    /**
     * A right bridge node stores B, keyed by rightMapping,
     * and is queried using A's leftMapping-derived key.
     * The joiner type has to be flipped to translate "leftMapping(A) OP rightMapping(B)"
     * into the equivalent "storedKey OP' queryKey" relation,
     * regardless of whether a left bridge also exists to pair with it.
     */
    private static <T> Indexer<T> buildIndexerPart(boolean isLeftBridge, JoinerType joinerType, KeyUnpacker<?> keyUnpacker,
            Supplier<Indexer<T>> downstreamIndexerSupplier) {
        if (!isLeftBridge) {
            joinerType = joinerType.flip();
        }
        return switch (joinerType) {
            case EQUAL -> new EqualIndexer<>(keyUnpacker, downstreamIndexerSupplier);
            case LESS_THAN, LESS_THAN_OR_EQUAL, GREATER_THAN, GREATER_THAN_OR_EQUAL ->
                new ComparisonIndexer<>(joinerType, keyUnpacker, downstreamIndexerSupplier);
            case CONTAINING -> new ContainingIndexer<>(keyUnpacker, downstreamIndexerSupplier);
            case CONTAINED_IN -> new ContainedInIndexer<>(keyUnpacker, downstreamIndexerSupplier);
            case CONTAINING_ANY_OF -> new ContainingAnyOfIndexer<>(keyUnpacker, downstreamIndexerSupplier);
        };
    }

    /**
     * Represents a function which extracts index keys from a tuple.
     *
     * @param <Tuple_>
     */
    @FunctionalInterface
    public interface KeysExtractor<Tuple_ extends Tuple> extends Function<Tuple_, Object> {
    }

    @FunctionalInterface
    public interface UniKeysExtractor<A> extends KeysExtractor<UniTuple<A>> {
    }

    @FunctionalInterface
    public interface BiKeysExtractor<A, B> extends KeysExtractor<BiTuple<A, B>> {
    }

    @FunctionalInterface
    public interface TriKeysExtractor<A, B, C> extends KeysExtractor<TriTuple<A, B, C>> {
    }

    @FunctionalInterface
    public interface QuadKeysExtractor<A, B, C, D> extends KeysExtractor<QuadTuple<A, B, C, D>> {
    }

}
