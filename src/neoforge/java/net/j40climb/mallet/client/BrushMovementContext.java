package net.j40climb.mallet.client;

import java.util.function.BooleanSupplier;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

/** NeoForge masks even explicitly forwarded IN_GAME keys while a screen is open. */
record BrushMovementContext(BooleanSupplier active) implements IKeyConflictContext {
    @Override public boolean isActive() { return active.getAsBoolean(); }

    @Override public boolean conflicts(IKeyConflictContext other) {
        // Preserve in-game modifier handling, e.g. Shift plus a movement key.
        return other == this || KeyConflictContext.IN_GAME.conflicts(other);
    }

    void update(KeyMapping binding, boolean down) {
        // Only borrow the vanilla context. Another mod may replace it during the press.
        if (down && binding.getKeyConflictContext() == KeyConflictContext.IN_GAME)
            binding.setKeyConflictContext(this);
        else if (!down && binding.getKeyConflictContext() == this)
            binding.setKeyConflictContext(KeyConflictContext.IN_GAME);
    }
}
