package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static net.j40climb.mallet.client.BrushRequests.Reply.*;
import static org.junit.jupiter.api.Assertions.*;

class PreviewRequestsTest {
    @Test void escapeAllowsAnImmediateNewSelectionWithoutAcceptingTheOldReply() {
        var brush = new BrushRequests<String>();
        var held = new Object();
        long cancel = brush.close("slot",held);
        assertFalse(brush.pending());
        long next = brush.begin("slot",held);
        assertTrue(next > cancel);
        assertEquals(IGNORE,brush.reply(cancel,true,"slot",held));
        assertTrue(brush.pending());
        assertEquals(ACCEPT,brush.reply(next,false,"slot",held));
        assertEquals(IGNORE,brush.reply(cancel,false,"slot",held));
        assertFalse(brush.pending());
    }

    @Test void onlyAClosingSelectionCanBeSuperseded() {
        var brush = new BrushRequests<String>();
        var held = new Object();
        long cancel = brush.close("slot",held);
        assertEquals(ACCEPT,brush.reply(cancel,true,"slot",held));

        long request = brush.begin("slot",held);
        brush.cancel(); // Escape before the first preview has a server revision.
        assertTrue(brush.pending());
        assertThrows(IllegalStateException.class, () -> brush.begin("slot",held));
        assertEquals(CANCEL,brush.reply(request,false,"slot",held));

        long closing = brush.close("slot",held);
        brush.bind("slot",held); // Mode command, with an unsolicited reply.
        assertEquals(IGNORE,brush.reply(closing,true,"slot",held));
        assertTrue(brush.pending());
        assertEquals(ACCEPT,brush.reply(0,false,"slot",held));
    }

    @Test void rejectionBeforeTheFirstSelectionAllowsImmediateRetryOnTheSameStack() {
        var brush = new BrushRequests<String>();
        var held = new Object();
        long denied = brush.begin("same slot",held);
        assertTrue(brush.pending());
        assertEquals(ACCEPT,brush.reply(denied,true,"same slot",held));
        assertFalse(brush.pending());

        long retry = brush.begin("same slot",held);
        assertEquals(IGNORE,brush.reply(denied,true,"same slot",held));
        assertEquals(IGNORE,brush.reply(0,true,"same slot",held));
        assertTrue(brush.pending());
        assertEquals(ACCEPT,brush.reply(retry,false,"same slot",held));
        assertFalse(brush.pending());
        assertEquals(IGNORE,brush.reply(retry,false,"same slot",held));
    }

    @Test void escapeBeforeFirstReplyCancelsItsSelectionExactlyOnce() {
        var brush = new BrushRequests<String>();
        var held = new Object();
        long ticket = brush.begin("owner",held);
        brush.cancel();
        assertEquals(CANCEL,brush.reply(ticket,false,"owner",held));
        long cancel = brush.begin("owner",held);
        assertEquals(IGNORE,brush.reply(ticket,false,"owner",held));
        assertEquals(ACCEPT,brush.reply(cancel,true,"owner",held));
        assertFalse(brush.pending());
        assertFalse(brush.cancelled());
    }

    @Test void replacingThePhysicalStackRejectsOldGesturesButPresetUpdatesDrainInOrder() {
        var brush = new BrushRequests<String>();
        var old = new Object();
        var replacement = new Object();
        long open = brush.begin("slot",old);
        assertEquals(CANCEL,brush.reply(open,false,"slot",replacement));

        long update = brush.editor("slot",old);
        long save = brush.editor("slot",old);
        assertEquals(ACCEPT,brush.reply(update,false,"slot",replacement));
        assertTrue(brush.editing());
        assertEquals(IGNORE,brush.reply(update,false,"slot",replacement));
        assertEquals(ACCEPT,brush.reply(save,false,"slot",replacement));
        assertFalse(brush.pending());
        assertFalse(brush.editing());

        long interrupted = brush.editor("slot",replacement);
        brush.clear();
        long resumed = brush.begin("slot",replacement);
        assertEquals(IGNORE,brush.reply(interrupted,false,"slot",replacement));
        assertEquals(CANCEL,brush.reply(resumed,false,"other slot",replacement));
    }

    @Test void staleChiselRejectionDoesNotRetireTheNextRequest() {
        var controls = new MalletControls();
        assertTrue(controls.begin(5).isEmpty());
        assertTrue(controls.complete(5,false));
        assertTrue(controls.begin(6).isEmpty());
        assertFalse(controls.complete(5,false));
        assertTrue(controls.pending());
        assertTrue(controls.complete(6,true));
        assertFalse(controls.complete(6,true));
        assertFalse(controls.pending());
    }

    @Test void queuedUseCannotCrossAWithdrawnPreviewEvenIfTheNextFrameBeatsTheInputTick() {
        var revision = new RenderedRevision();
        var queued = new ArrayList<>(List.of("early", "also early"));
        revision.offer(1);
        revision.rendered(queued::clear);
        assertTrue(queued.isEmpty());
        queued.add("after draw");
        revision.rendered(queued::clear);
        assertEquals(1, revision.acknowledge(id -> {}));
        revision.offer(2, true);
        assertTrue(revision.ready());
        assertEquals(1, revision.acknowledge(id -> fail("Refreshed offer was not drawn")));
        revision.rendered(queued::clear);
        assertEquals(2, revision.acknowledge(id -> assertEquals(2, id)));
        assertEquals(List.of("after draw"), queued);
        revision.clear();
        revision.offer(3);
        revision.rendered(queued::clear);
        assertTrue(queued.isEmpty());
        assertEquals(3, revision.consume(id -> {}));
    }

    @Test void anIdenticalRefreshCannotLoseAClickOrAuthorizeAnUnrenderedPlan() {
        var revision = new RenderedRevision();
        var sent = new ArrayList<Long>();
        revision.offer(1);
        revision.rendered(() -> {});
        revision.acknowledge(sent::add);
        revision.offer(2,true);
        assertEquals(1,revision.consume(sent::add));
        revision.rendered(() -> fail("A consumed refresh came back"));
        assertEquals(0,revision.consume(sent::add));
        assertEquals(List.of(1L),sent);

        revision.offer(3);
        revision.rendered(() -> {});
        revision.acknowledge(sent::add);
        revision.offer(4,false);
        assertFalse(revision.ready());
        assertEquals(0,revision.consume(sent::add));
        assertEquals(List.of(1L,3L),sent);
    }

    @Test void tickAndClickSendOnlyOneAcknowledgementAfterRendering() {
        var revision = new RenderedRevision();
        var sent = new ArrayList<Long>();
        revision.offer(1);
        assertEquals(0,revision.acknowledge(sent::add));
        assertTrue(sent.isEmpty());
        revision.rendered(() -> {});
        assertEquals(1,revision.acknowledge(sent::add));
        assertEquals(1,revision.acknowledge(sent::add));
        revision.offer(2);
        assertFalse(revision.ready());
        assertTrue(revision.clear());
        revision.rendered(() -> {});
        assertFalse(revision.clear());
        assertEquals(0,revision.acknowledge(sent::add));

        revision.offer(3);
        revision.rendered(() -> {});
        assertEquals(3,revision.consume(sent::add));
        assertEquals(0,revision.consume(sent::add));
        assertFalse(revision.ready());
        assertEquals(List.of(1L,3L),sent);
    }
}
