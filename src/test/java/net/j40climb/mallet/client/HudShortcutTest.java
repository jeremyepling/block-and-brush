package net.j40climb.mallet.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudShortcutTest {
    @Test void punctuationKeysStayLegibleInsideBrackets() {
        assertEquals("[Left Bracket]", HudShortcut.key("["));
        assertEquals("[Right Bracket]", HudShortcut.key("]"));
        assertEquals("[Backtick]", HudShortcut.key("`"));
    }

    @Test void onlyKeyboardBindingsGetBrackets() {
        assertEquals("[G]", HudShortcut.label("key.keyboard.g", "G"));
        assertEquals("[Left Shift]", HudShortcut.label("key.keyboard.left.shift", "Left Shift"));
        assertEquals("[Ctrl]", HudShortcut.key("Ctrl"));
        assertEquals("Left Button", HudShortcut.label("key.mouse.left", "Left Button"));
        assertEquals("Button 4", HudShortcut.label("key.mouse.4", "Button 4"));
    }
}
