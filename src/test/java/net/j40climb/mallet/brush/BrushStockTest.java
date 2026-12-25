package net.j40climb.mallet.brush;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BrushStockTest {
    @Test void largeNetworkReportsOnlyVisibleMaterialsAndKeepsThePlanFirst() {
        var balances = new HashMap<String,Integer>();
        var shapes = new ArrayList<String>();
        String tooLong = "minecraft:" + "a".repeat(71);
        balances.put(tooLong, 10);
        shapes.add(tooLong);
        shapes.add("minecraft:oak_log");
        shapes.add("minecraft:red_wool");
        shapes.add("other:custom");
        balances.put("other:custom", 4);
        for (int i = 0; i < 1500; i++) {
            shapes.add("minecraft:shape_" + i);
            balances.put("minecraft:shape_" + i, 3);
            balances.put("other:ignored_" + i, 7);
        }
        balances.put("minecraft:oak_log", 1);
        balances.put("minecraft:red_wool", Integer.MAX_VALUE);
        var stock = BrushStock.visible(balances, Map.of("minecraft:shape_1499", 3), false, shapes);
        assertEquals(1024, stock.size());
        assertEquals(3, stock.get("minecraft:shape_1499"));
        assertEquals(Integer.MAX_VALUE, stock.get("minecraft:red_wool"));
        assertEquals(1,stock.get("minecraft:oak_log"));
        assertFalse(stock.containsKey(tooLong));
        assertEquals(4, stock.get("other:custom"));
        assertFalse(stock.keySet().stream().anyMatch(id -> id.startsWith("other:ignored_")));
        assertEquals(1, BrushStock.visible(balances, Map.of(), true, shapes).get("minecraft:oak_log"));
    }
}
