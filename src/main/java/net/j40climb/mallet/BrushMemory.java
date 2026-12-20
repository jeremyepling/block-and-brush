package net.j40climb.mallet;

import com.google.gson.Gson;
import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Each brush carries one preset per wheel mode. Piece treatments live in the edit journal. */
final class BrushMemory {
    private static final Gson JSON = new Gson();
    private static final String KEY = "builders_workshop:brush";

    // A single color strip belongs to the brush, independently of mode presets and locks.
    private static final String COLORS = KEY + "_colors";

    static void saveColors(ItemStack brush, BrushSettings settings) {
        var data = data(brush);
        saveColors(data,settings);
        write(brush,data);
    }

    static void saveColors(CompoundTag data, BrushSettings settings) {
        data.putString(COLORS, JSON.toJson(settings.paletteStrip()));
    }

    static List<String> colors(ItemStack brush) {
        return colors(data(brush));
    }

    static List<String> colors(CompoundTag data) {
        String encoded = string(data,COLORS);
        if (encoded.isEmpty() || encoded.length() > 2048) return List.of();
        try {
            return BrushSettings.checkedMix(List.of(JSON.fromJson(encoded,String[].class)));
        } catch (RuntimeException invalidPalette) {
            return List.of();
        }
    }

    static void save(ItemStack brush, BrushSettings settings) {
        var data = data(brush);
        save(data,settings);
        write(brush,data);
    }

    static void deleteMix(ItemStack brush, String mode) {
        var data = data(brush);
        deleteMix(data,mode);
        write(brush,data);
    }

    static BrushSettings locked(ItemStack brush, String mode) {
        return locked(data(brush),mode);
    }

    static BrushSettings locked(CompoundTag data, String mode) {
        var saved = decode(string(data,KEY + "_lock_" + mode));
        return saved != null && saved.wheelMode().equals(mode) ? saved : null;
    }

    static void lock(ItemStack brush, BrushSettings settings, boolean enabled) {
        var data = data(brush);
        lock(data,settings,enabled);
        write(brush,data);
    }

    static void lock(CompoundTag data, BrushSettings settings, boolean enabled) {
        String key = KEY + "_lock_" + settings.wheelMode();
        if (enabled) data.putString(key,JSON.toJson(settings));
        else data.remove(key);
    }

    static void copyPresets(ItemStack source, ItemStack result) {
        var from = data(source);
        var to = data(result);
        for (String mode : Tool.BRUSH.modes) {
            var pinned = locked(from,mode);
            if (pinned != null) lock(to,pinned,true);
            var preset = read(from,mode);
            if (preset != null) to.putString(KEY + "_" + mode,JSON.toJson(preset));
        }
        var colors = colors(from);
        if (!colors.isEmpty()) to.putString(COLORS,JSON.toJson(colors));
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
            data.remove(COLORS);
            for (String mode : Tool.BRUSH.modes) reset(data,mode);
            return;
        }
        var legacy = decode(string(data,KEY));
        if (legacy != null) data.putString(KEY + "_" + legacy.wheelMode(),JSON.toJson(legacy));
        data.putString(KEY + "_" + settings.wheelMode(),JSON.toJson(settings));
        data.putString(KEY,settings.wheelMode());
    }

    static void reset(CompoundTag data, String mode) {
        deleteMix(data,mode);
        data.remove(KEY + "_lock_" + BrushSettings.wheelMode(mode));
    }

    // A preset, the kept palette and the saved color strip are independent item data.
    static void deleteMix(CompoundTag data, String mode) {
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
