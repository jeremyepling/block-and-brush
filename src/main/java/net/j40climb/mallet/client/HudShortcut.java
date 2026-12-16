package net.j40climb.mallet.client;

import net.minecraft.client.KeyMapping;

/** Keep the translated binding name and reserve brackets for keyboard shortcuts. */
final class HudShortcut {
    static String label(KeyMapping binding) {
        String name = binding.getTranslatedKeyMessage().getString();
        return binding.isUnbound() ? name : label(binding.saveString(), name);
    }

    static String label(String binding, String name) {
        return binding.startsWith("key.mouse.") ? name : key(name);
    }

    static String key(String name) {
        return "[" + name + "]";
    }

    private HudShortcut() {}
}
