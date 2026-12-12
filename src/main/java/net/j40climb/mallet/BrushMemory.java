package net.j40climb.mallet;

import com.google.gson.Gson;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** A portable preset belongs to exactly one brush. Piece treatments live in the edit journal. */
final class BrushMemory {
    private static final Gson JSON = new Gson();
    private static final String KEY = "builders_workshop:brush";

    static void save(ItemStack brush, BrushSettings settings) {
        var data = brush.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        if (settings == null) data.remove(KEY);
        else data.putString(KEY,JSON.toJson(settings));
        if (data.isEmpty()) brush.remove(DataComponents.CUSTOM_DATA);
        else brush.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
    }

    static BrushSettings read(ItemStack brush) {
        var data = brush.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        //? if >=26.1 {
        String value = data.getStringOr(KEY,"");
        //?} else {
        /*String value = data.getString(KEY);
        *///?}
        return decode(value);
    }

    static BrushSettings decode(String value) {
        if (value.isEmpty() || value.length() > 2048) return null;
        try {
            return JSON.fromJson(value,BrushSettings.class);
        } catch (RuntimeException invalidPreset) {
            // Gson also wraps record constructor validation failures in RuntimeException.
            // Invalid custom data must not break crafting or travel to the upgraded brush.
            return null;
        }
    }
}
