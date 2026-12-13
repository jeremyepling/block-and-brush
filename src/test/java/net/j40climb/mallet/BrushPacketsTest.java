package net.j40climb.mallet;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.j40climb.mallet.BrushPackets.Result;
import net.j40climb.mallet.brush.BrushPreview;
import net.j40climb.mallet.brush.BrushSettings;
import net.j40climb.mallet.edit.Plan.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static net.j40climb.mallet.edit.Plan.MAX_CELLS;
import static org.junit.jupiter.api.Assertions.*;

class BrushPacketsTest {
    @Test void fullOutlineFitsWithBothSparseAndDensePreviews() {
        var dimension = Identifier.fromNamespaceAndPath("minecraft","overworld");
        var outline = new ArrayList<BlockPos>();
        var blocks = new HashMap<Point,String>();
        var settings = BrushSettings.defaults("paint",List.of("minecraft:red_wool"),1L);
        // Stress both counts tables and the state palette with long names and multi-byte indices.
        var counts = new HashMap<String,Integer>();
        var palette = new ArrayList<String>();
        for (int i = 0; i < 1024; i++) {
            String id = ("minecraft:" + i + "a".repeat(80)).substring(0,80);
            counts.put(id,Integer.MAX_VALUE);
            palette.add(id + "b".repeat(176));
        }
        for (int i = 0; i < MAX_CELLS; i++) outline.add(new BlockPos(i,64,0));
        for (int stride : List.of(8,1)) {
            for (int i = 0; i < MAX_CELLS; i += stride)
                blocks.put(new Point(i,64,0),palette.get(i % palette.size()));
            var view = new BrushPreview(1,"Surface",settings,blocks,counts,counts,true,"",false,
                    Set.of(new Point(0,64,0),new Point(MAX_CELLS-stride,64,0)),true);
            var packet = new BrushPackets.Scoped<>(Result.TYPE,dimension,new Result(view,0,outline));
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
            try {
                Result.CODEC.encode(buffer,packet);
                assertTrue(buffer.readableBytes() < 1_048_576);
                assertEquals(packet,Result.CODEC.decode(buffer));
                assertFalse(buffer.isReadable());
            } finally {
                buffer.release();
            }
        }
    }
}
