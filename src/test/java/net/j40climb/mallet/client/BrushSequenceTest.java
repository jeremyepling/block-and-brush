package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrushSequenceTest {
    @Test void canReselectBeforeTheEscapeReply() {
        assertEquals("PASS", BrushSequence.replay("USE,ACCEPT,ESCAPE,USE"));
    }

    @Test void lateCloseReplyLeavesTheNewUseAvailableForAcceptance() {
        assertEquals("PASS", BrushSequence.replay("USE,ACCEPT,ESCAPE,USE,ACK,ACCEPT"));
    }

    @Test void canReselectAfterAcknowledgedEscapeOrDeniedUse() {
        assertEquals("PASS", BrushSequence.replay("USE,ACCEPT,ESCAPE,ACK,USE,ACCEPT"));
        assertEquals("PASS", BrushSequence.replay("USE,DENY,USE,ACCEPT"));
    }

    @Test void resetClearsTheSequenceState() {
        assertEquals("PASS", BrushSequence.replay("USE,ACCEPT,ESCAPE,USE,RESET,USE,ACCEPT"));
        assertEquals("INVALID", BrushSequence.replay("USE,ACCEPT,ESCAPE,RESET,ACK"));
    }

    @Test void rejectsActionsWithoutTheirPrerequisites() {
        assertEquals("INVALID", BrushSequence.replay("ACCEPT"));
        assertEquals("INVALID", BrushSequence.replay("USE,ESCAPE"));
        assertEquals("INVALID", BrushSequence.replay("USE,USE"));
        assertEquals("INVALID", BrushSequence.replay("USE,ACCEPT,USE"));
        assertEquals("INVALID", BrushSequence.replay("USE,ACCEPT,ACK"));
    }
}
