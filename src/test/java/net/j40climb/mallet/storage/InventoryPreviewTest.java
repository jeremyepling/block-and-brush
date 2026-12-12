package net.j40climb.mallet.storage;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InventoryPreviewTest {
    @Test void previewStagesBothDirectionsAndReleasesWithoutPublishing() {
        class Source implements InventorySource {
            int opened, closed, live = 64;
            String refund = "minecraft:white_wool";
            public Map<String,Integer> stock() { return Map.of("minecraft:white_wool",live); }
            public Object identity() { return this; }
            public Transaction begin() {
                opened++;
                return new Transaction() {
                    int draft = live;
                    public long extract(String id, long n) {
                        assertEquals("minecraft:white_wool", id);
                        int taken = (int) Math.min(draft,n);
                        draft -= taken;
                        return taken;
                    }
                    public long insert(String id, long n) {
                        assertEquals(refund, id);
                        int accepted = (int) Math.min(64 - draft,n);
                        draft += accepted;
                        return accepted;
                    }
                    public void apply() { live = draft; }
                    public void rollback() { fail("Preview must never apply or roll back live inventory"); }
                    public void close() { closed++; }
                };
            }
        }
        var source = new Source();
        var exchange = new InventoryExchange(List.of(source,source));
        var other = new Source();
        other.live = 9;
        var linked = Materials.fromSources(List.of(source,source,other));
        assertEquals(Map.of("minecraft:white_wool",73),linked.stock());
        assertThrows(Materials.Shortage.class, () -> linked.check(Map.of("minecraft:white_wool",74)));
        linked.check(Map.of("minecraft:white_wool",72));
        assertEquals(64,source.live);
        assertEquals(9,other.live);
        linked.exchange(Map.of("minecraft:white_wool",72), () -> {
            assertEquals(0,source.live);
            assertEquals(1,other.live);
        });
        assertEquals(Map.of("minecraft:white_wool",1),linked.stock());
        linked.exchange(Map.of("minecraft:white_wool",-72), () -> {});
        assertEquals(73,linked.stock().get("minecraft:white_wool"));
        assertEquals(source.opened,source.closed);
        assertEquals(other.opened,other.closed);
        source.opened = source.closed = 0;
        source.refund = "minecraft:red_wool";
        var fits = Map.of("minecraft:white_wool",5,"minecraft:red_wool",-4);
        exchange.check(fits);
        assertEquals(64,source.live);
        assertThrows(IllegalStateException.class, () -> exchange.check(Map.of("minecraft:red_wool",-5)));
        assertThrows(IllegalStateException.class, () -> exchange.check(Map.of("minecraft:white_wool",65)));
        assertEquals(64,source.live);
        assertEquals(3,source.opened);
        assertEquals(3,source.closed);
        exchange.exchange(fits, () -> assertEquals(63,source.live));
        assertEquals(4,source.closed);
    }
}
