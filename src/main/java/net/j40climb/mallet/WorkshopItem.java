package net.j40climb.mallet;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;

/** A command-only variant is a separate registered item. Its glint is cosmetic. */
abstract class WorkshopItem extends Item {
    final boolean creativeVariant;

    WorkshopItem(Properties settings, boolean creativeVariant) {
        super((creativeVariant ? settings.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true) : settings)
                .stacksTo(1));
        this.creativeVariant = creativeVariant;
    }
}
