package net.j40climb.mallet.edit;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static net.j40climb.mallet.edit.Plan.*;
import static org.junit.jupiter.api.Assertions.*;

class BlueprintLibraryTest {
    @TempDir Path root;
    private final Point a = new Point(20,70,-10), b = a.offset(2,0,1);
    private final Piece roof = Piece.roof(new Roof.Footprint(a,b,new Roof(Roof.Style.SHED,2,1,3,0)));
    private final Blueprint pattern = new Blueprint(a,b,Map.of(a,new Cell("minecraft:oak_stairs[facing=west]",roof),
            b,new Cell("minecraft:stone",roof)));

    @Test void personalLibraryIsScopedToPlayerAndProfileOutsideSaves() throws IOException {
        var player = UUID.randomUUID();
        var profile = root.resolve("profile");
        BlueprintLibrary.personal(profile,player).save("Gate",pattern);
        var reopened = BlueprintLibrary.personal(profile,player);
        assertEquals(pattern,reopened.load("Gate"));
        assertFalse(reopened.directory().startsWith(profile.resolve("saves")));
        assertTrue(BlueprintLibrary.personal(profile,UUID.randomUUID()).names().isEmpty());
        assertTrue(BlueprintLibrary.personal(root.resolve("other"),player).names().isEmpty());
    }

    @Test void newReaderRetainsSparseStateAndRoofWithoutOverwritingOrSharing() throws IOException {
        var library = new BlueprintLibrary(root.resolve("player-one"));
        var name = "../North roof #2";
        library.save(name,pattern);
        assertThrows(IllegalStateException.class,() -> library.save(name,pattern));
        var reopened = new BlueprintLibrary(library.directory());
        assertEquals(List.of(name),reopened.names());
        assertEquals(pattern,reopened.load(name));
        assertEquals(List.of(),new BlueprintLibrary(root.resolve("player-two")).names());
        assertThrows(IllegalArgumentException.class,() -> library.save(" ",pattern));
        assertThrows(IllegalArgumentException.class,() -> library.save("n".repeat(25),pattern));
        try (var files = Files.list(root)) {
            assertEquals(List.of(library.directory()),files.toList());
        }
    }

    @Test void partialRoofBecomesOrdinaryBlocksAndOnlyFullRoofsKeepSettings() {
        assertEquals(pattern,pattern.independent(Map.of(roof,Set.of(a,b))));
        var fragment = pattern.independent(Map.of(roof,Set.of(a,b,a.offset(1,0,0))));
        assertTrue(fragment.cells().values().stream().allMatch(c -> c.piece() == null));
        assertEquals(pattern.cells().get(a).block(),fragment.cells().get(a).block());
    }

    @Test void malformedPlansCannotWriteOutsideBoundsOrEraseTheOriginal() throws IOException {
        assertThrows(IllegalArgumentException.class,() -> new Blueprint(a,a,pattern.cells()));
        assertThrows(IllegalArgumentException.class,() -> new Blueprint(a,b,Map.of(a,EMPTY)));
        assertThrows(IllegalStateException.class,() -> new Blueprint(a,b,Map.of()));
        var library = new BlueprintLibrary(root);
        library.save("test",pattern);
        try (var files = Files.list(root)) {
            Files.writeString(files.findFirst().orElseThrow(),"truncated");
        }
        assertThrows(IOException.class,() -> library.load("test"));
        assertThrows(IllegalStateException.class,() -> library.save("test",pattern));
    }
}
