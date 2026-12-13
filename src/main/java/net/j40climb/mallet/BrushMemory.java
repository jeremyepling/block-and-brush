package net.j40climb.mallet;

import com.google.gson.Gson;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Each brush carries one preset per wheel mode. Piece treatments live in the edit journal. */
final class BrushMemory {
    private static final Gson JSON = new Gson();
    private static final String KEY = "builders_workshop:brush";

    static void save(ItemStack brush, BrushSettings settings) {
        var data = data(brush);
        save(data,settings);
        write(brush,data);
    }

    static void reset(ItemStack brush, String mode) {
        var data = data(brush);
        reset(data,mode);
        write(brush,data);
    }

    static void copyPresets(ItemStack source, ItemStack result) {
        var from = data(source);
        var to = data(result);
        for (String mode : Tool.BRUSH.modes) {
            var preset = read(from,mode);
            if (preset != null) to.putString(KEY + "_" + mode,JSON.toJson(preset));
        }
        var active = read(from,null);
        if (active != null) to.putString(KEY,active.wheelMode());
        write(result,to);
    }

    private static CompoundTag data(ItemStack brush) {
        return brush.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }

    private static void write(ItemStack brush, CompoundTag data) {
        if (data.isEmpty()) brush.remove(DataComponents.CUSTOM_DATA);
        else brush.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
    }

    static BrushSettings read(ItemStack brush) {
        return read(data(brush),null);
    }

    static BrushSettings read(ItemStack brush, String mode) {
        return read(data(brush),mode);
    }

    private static String string(CompoundTag data, String key) {
        //? if >=26.1 {
        return data.getStringOr(key,"");
        //?} else {
        /*return data.getString(key);
        *///?}
    }

    // Older brushes used the active-mode key for a single JSON preset. Preserve it
    // when a different mode is saved for the first time.
    static void save(CompoundTag data, BrushSettings settings) {
        if (settings == null) {
            data.remove(KEY);
            for (String mode : Tool.BRUSH.modes) data.remove(KEY + "_" + mode);
            return;
        }
        var legacy = decode(string(data,KEY));
        if (legacy != null) data.putString(KEY + "_" + legacy.wheelMode(),JSON.toJson(legacy));
        data.putString(KEY + "_" + settings.wheelMode(),JSON.toJson(settings));
        data.putString(KEY,settings.wheelMode());
    }

    static void reset(CompoundTag data, String mode) {
        String wheel = BrushSettings.wheelMode(mode);
        var active = read(data,null);
        data.remove(KEY + "_" + wheel);
        if (active != null && active.wheelMode().equals(wheel)) data.remove(KEY);
    }

    static BrushSettings read(CompoundTag data, String mode) {
        String active = string(data,KEY);
        String wheel = mode == null ? active : BrushSettings.wheelMode(mode);
        if (Tool.BRUSH.modes.contains(wheel)) {
            var saved = decode(string(data,KEY + "_" + wheel));
            if (saved != null && saved.wheelMode().equals(wheel)) return saved;
        }
        var legacy = decode(active);
        return legacy != null && (mode == null || legacy.wheelMode().equals(wheel)) ? legacy : null;
    }

    static BrushSettings decode(String value) {
        if (value.isEmpty() || value.length() > 2048 || !value.stripLeading().startsWith("{")) return null;
        try {
            return JSON.fromJson(value,BrushSettings.class);
        } catch (RuntimeException invalidPreset) {
            // Gson also wraps record constructor validation failures in RuntimeException.
            // Invalid custom data must not break crafting or travel to the upgraded brush.
            return null;
        }
    }
}
