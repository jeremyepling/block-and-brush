package net.j40climb.mallet;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.brush.BrushSettings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Saved treatments travel with the brush. Locks are independent of the shared collection. */
public final class BrushMemory {
    public static final int MAX_MIXES = 12;
    private static final Gson JSON = new Gson();
    private static final String KEY = "builders_workshop:brush";

    private static final String MIX = KEY + "_mix_";
    private static final String COLORS = KEY + "_colors";

    // Older items carried a single ordered strip without any painting settings.
    private static List<String> legacyColors(CompoundTag data) {
        String encoded = string(data,COLORS);
        if (encoded.isEmpty() || encoded.length() > 2048) return List.of();
        try {
            return BrushSettings.checkedMix(List.of(JSON.fromJson(encoded,String[].class)));
        } catch (RuntimeException invalidPalette) {
            return List.of();
        }
    }

    static boolean save(ItemStack brush, BrushSettings settings) {
        var data = data(brush);
        if (!save(data,settings)) return false;
        write(brush,data);
        return true;
    }

    static boolean deleteMix(ItemStack brush, BrushSettings selected) {
        var data = data(brush);
        if (!deleteMix(data,selected)) return false;
        write(brush,data);
        return true;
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
        }
        store(to,mixes(from));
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

    public static List<BrushSettings> mixes(ItemStack brush) {
        return mixes(data(brush));
    }

    // Read legacy formats without mutating the stack. The next edit or upgrade migrates it.
    static List<BrushSettings> mixes(CompoundTag data) {
        var result = new ArrayList<BrushSettings>();
        if (data.contains(MIX + 0)) {
            for (int i = 0; i < MAX_MIXES; i++) {
                var saved = decode(string(data,MIX + i));
                if (saved != null && !result.contains(saved)) result.add(saved);
            }
        } else {
            var active = string(data,KEY);
            var single = decode(active);
            if (single != null) result.add(single);
            for (String mode : Tool.BRUSH.modes) {
                var saved = decode(string(data,KEY + "_" + mode));
                if (saved == null || !mode.equals(saved.wheelMode()) || result.contains(saved)) continue;
                if (mode.equals(active)) result.addFirst(saved);
                else result.add(saved);
            }
            var colors = legacyColors(data);
            if (!colors.isEmpty() && result.stream().noneMatch(s -> s.paletteStrip().equals(colors)))
                result.add(BrushSettings.defaults("texture",colors,0).withColors(colors));
        }
        return List.copyOf(result);
    }

    private static void store(CompoundTag data, List<BrushSettings> mixes) {
        data.remove(KEY);
        data.remove(COLORS);
        for (String mode : Tool.BRUSH.modes) data.remove(KEY + "_" + mode);
        for (int i = 0; i < MAX_MIXES; i++) {
            if (i < mixes.size()) data.putString(MIX + i,JSON.toJson(mixes.get(i)));
            else data.remove(MIX + i);
        }
    }

    static boolean save(CompoundTag data, BrushSettings settings) {
        var entries = new ArrayList<>(mixes(data));
        if (entries.contains(settings) || entries.size() >= MAX_MIXES) return false;
        entries.addFirst(settings);
        store(data,entries);
        return true;
    }

    static boolean deleteMix(CompoundTag data, BrushSettings selected) {
        var entries = new ArrayList<>(mixes(data));
        if (!entries.remove(selected)) return false;
        store(data,entries);
        return true;
    }

    static BrushSettings read(CompoundTag data, String mode) {
        // The wheel only needs the newest entry, including during repeated HUD queries.
        if (mode == null && data.contains(MIX + 0)) return decode(string(data,MIX + 0));
        for (var entry : mixes(data)) {
            if (mode == null || entry.wheelMode().equals(BrushSettings.wheelMode(mode))) return entry;
        }
        return null;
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
