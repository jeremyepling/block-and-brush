package net.j40climb.mallet.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;

/** Replays bounded candidates against the preview request tracker without starting Minecraft. */
public final class BrushSequence {
    private enum Action { USE, ACCEPT, ESCAPE, ACK, DENY, RESET }

    private static final String PASS = "PASS";
    private static final String INVALID = "INVALID";
    private static final String CONTEXT = "same slot";

    private final BrushRequests<String> requests = new BrushRequests<>();
    private final Object stack = new Object();
    private final ArrayDeque<Long> closeReplies = new ArrayDeque<>();
    private long useTicket;
    private long liveCloseTicket;
    private boolean activeSelection;

    private BrushSequence() {}

    public static void main(String[] args) throws IOException {
        var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = input.readLine()) != null) {
            System.out.println(replay(line));
        }
    }

    static String replay(String line) {
        if (line.isBlank()) return PASS;
        var sequence = new BrushSequence();
        for (String token : line.split(",", -1)) {
            Action action;
            try {
                action = Action.valueOf(token.strip());
            } catch (IllegalArgumentException unknownAction) {
                return INVALID;
            }
            String result = sequence.step(action);
            if (!PASS.equals(result)) return result;
        }
        return PASS;
    }

    private String step(Action action) {
        return switch (action) {
            case USE -> use();
            case ACCEPT -> useReply(false);
            case ESCAPE -> escape();
            case ACK -> acknowledgeClose();
            case DENY -> useReply(true);
            case RESET -> reset();
        };
    }

    private String use() {
        if (useTicket != 0 || activeSelection) return INVALID;
        // BrushClient checks this gate before sending Use for a fresh selection.
        if (requests.pending()) {
            return liveCloseTicket != 0 ? "FAIL:blocked-reselection" : "FAIL:blocked-selection";
        }
        useTicket = requests.begin(CONTEXT, stack);
        liveCloseTicket = 0;
        return requests.pending() ? PASS : "FAIL:missing-use-request";
    }

    private String useReply(boolean empty) {
        if (useTicket == 0) return INVALID;
        var reply = requests.reply(useTicket, empty, CONTEXT, stack);
        if (reply != BrushRequests.Reply.ACCEPT) return "FAIL:unexpected-use-reply";
        if (requests.pending()) return "FAIL:use-still-pending";
        useTicket = 0;
        activeSelection = !empty;
        return PASS;
    }

    private String escape() {
        if (!activeSelection) return INVALID;
        activeSelection = false;
        liveCloseTicket = requests.close(CONTEXT, stack);
        closeReplies.addLast(liveCloseTicket);
        return PASS;
    }

    private String acknowledgeClose() {
        if (closeReplies.isEmpty()) return INVALID;
        long ticket = closeReplies.removeFirst();
        boolean current = ticket == liveCloseTicket;
        var reply = requests.reply(ticket, true, CONTEXT, stack);
        var expected = current ? BrushRequests.Reply.ACCEPT : BrushRequests.Reply.IGNORE;
        if (reply != expected) return "FAIL:unexpected-close-reply";
        if (requests.pending() != (useTicket != 0)) return "FAIL:close-changed-pending-use";
        if (current) liveCloseTicket = 0;
        return PASS;
    }

    private String reset() {
        requests.clear();
        closeReplies.clear();
        useTicket = 0;
        liveCloseTicket = 0;
        activeSelection = false;
        return requests.pending() ? "FAIL:reset-still-pending" : PASS;
    }
}
