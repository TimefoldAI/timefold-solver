package ai.timefold.solver.core.impl.bavet.common.index;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import ai.timefold.solver.core.api.score.stream.Joiners;
import ai.timefold.solver.core.impl.bavet.bi.joiner.BiJoinerComber;
import ai.timefold.solver.core.impl.bavet.bi.joiner.DefaultBiJoiner;
import ai.timefold.solver.core.impl.bavet.common.tuple.UniTuple;

import org.junit.jupiter.api.Test;

/**
 * The levels follow the written order of the joiners, so an equal joiner may come after other joiners.
 */
class WrittenOrderIndexTest {

    record Item(int id, int group, int start, int end, List<String> tags) {
    }

    @SuppressWarnings("unchecked")
    private static final List<DefaultBiJoiner<Item, Item>> JOINERS = List.of(
            (DefaultBiJoiner<Item, Item>) Joiners.lessThan(Item::start).and(Joiners.equal(Item::group)),
            (DefaultBiJoiner<Item, Item>) Joiners.overlapping(Item::start, Item::end).and(Joiners.equal(Item::group)),
            (DefaultBiJoiner<Item, Item>) Joiners.containingAnyOf(Item::tags).and(Joiners.equal(Item::group)),
            (DefaultBiJoiner<Item, Item>) Joiners.containing(Item::tags, (Item item) -> "T" + item.group())
                    .and(Joiners.equal(Item::group)),
            (DefaultBiJoiner<Item, Item>) Joiners.greaterThan(Item::id).and(Joiners.equal(Item::group))
                    .and(Joiners.lessThanOrEqual(Item::start, Item::end)),
            (DefaultBiJoiner<Item, Item>) Joiners.equal(Item::group).and(Joiners.equal(Item::id))
                    .and(Joiners.lessThan(Item::start)));

    @Test
    void equalAfterOtherJoinerIsNotTheTopLevel() {
        var factory = new DefaultIndexerFactory<>(combed(JOINERS.getFirst()));
        assertThat(factory.buildIndexer(true)).isInstanceOf(ComparisonIndexer.class);
        assertThat(factory.buildIndexer(false)).isInstanceOf(ComparisonIndexer.class);
    }

    @Test
    void eachJoinerIsOneLevel() {
        var factory = new DefaultIndexerFactory<>(combed(JOINERS.getLast()));
        var key = (CompositeKey) factory.<Item> buildUniLeftFactKeysExtractor()
                .apply(new Item(7, 2, 5, 9, List.of()));
        assertThat((Object) key.get(0)).isEqualTo(2);
        assertThat((Object) key.get(1)).isEqualTo(7);
        assertThat((Object) key.get(2)).isEqualTo(5);
        assertThat(factory.buildIndexer(true)).isInstanceOf(EqualIndexer.class);
    }

    @Test
    void sameMatchesAsBruteForce() {
        var random = new Random(41);
        var items = new ArrayList<Item>();
        for (var id = 0; id < 300; id++) {
            var start = random.nextInt(50);
            var tags = new HashSet<String>();
            for (var t = 0; t < 1 + random.nextInt(3); t++) {
                tags.add("T" + random.nextInt(4));
            }
            items.add(new Item(id, random.nextInt(4), start, start + random.nextInt(12) - 2, List.copyOf(tags)));
        }
        for (var joiner : JOINERS) {
            assertSameMatches(joiner, items);
        }
    }

    private static void assertSameMatches(DefaultBiJoiner<Item, Item> joiner, List<Item> items) {
        var factory = new DefaultIndexerFactory<>(combed(joiner));
        var leftKeys = factory.<Item> buildUniLeftKeysExtractor();
        var rightKeys = factory.buildRightKeysExtractor();
        Indexer<Item> leftIndexer = factory.buildIndexer(true);
        Indexer<Item> rightIndexer = factory.buildIndexer(false);
        for (var item : items) {
            leftIndexer.put(leftKeys.apply(UniTuple.of(item, 0)), item);
            rightIndexer.put(rightKeys.apply(UniTuple.of(item, 0)), item);
        }
        for (var query : items) {
            var expectedLeft = new HashSet<Item>();
            var expectedRight = new HashSet<Item>();
            for (var other : items) {
                if (joiner.matches(other, query)) {
                    expectedLeft.add(other);
                }
                if (joiner.matches(query, other)) {
                    expectedRight.add(other);
                }
            }
            var rightKey = rightKeys.apply(UniTuple.of(query, 0));
            var leftKey = leftKeys.apply(UniTuple.of(query, 0));
            var leftMatches = new HashSet<Item>();
            leftIndexer.forEach(rightKey, leftMatches::add);
            var rightMatches = new HashSet<Item>();
            rightIndexer.forEach(leftKey, rightMatches::add);
            assertThat(leftMatches).as("left %s", query).isEqualTo(expectedLeft);
            assertThat(rightMatches).as("right %s", query).isEqualTo(expectedRight);
            assertThat(leftIndexer.size(rightKey)).isEqualTo(expectedLeft.size());
            assertThat(rightIndexer.size(leftKey)).isEqualTo(expectedRight.size());
        }
    }

    /**
     * The joiner as the stream gives it to the factory.
     */
    private static DefaultBiJoiner<Item, Item> combed(DefaultBiJoiner<Item, Item> joiner) {
        return BiJoinerComber.comb(joiner).getMergedJoiner();
    }

}
