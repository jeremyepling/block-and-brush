package net.j40climb.mallet;

import java.nio.file.Files;
import java.nio.file.Path;
import net.j40climb.mallet.edit.FileStore;
import net.j40climb.mallet.edit.Journal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class JournalAccessTest {
    @Test void unreadableJournalIsPreservedAndRecoveryCanBeRetried(@TempDir Path root) throws Exception {
        Path file = Files.writeString(root.resolve("history.json"),"{incomplete");
        var store = new FileStore(file);
        var access = new JournalAccess(store);
        assertTrue(assertThrows(JournalAccess.Unavailable.class,() -> access.open(1)).firstAttempt);
        assertEquals("{incomplete",Files.readString(file));
        store.save(new Journal());
        assertFalse(assertThrows(JournalAccess.Unavailable.class,() -> access.open(200)).firstAttempt);
        var recovered = access.open(201);
        assertSame(recovered,access.open(401));
    }
}
