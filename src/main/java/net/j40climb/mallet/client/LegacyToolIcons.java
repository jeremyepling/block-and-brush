package net.j40climb.mallet.client;

//? if <26.1 {
/*import java.util.Map;
import java.util.stream.Collectors;
import net.j40climb.mallet.ToolItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

// First accessed by the model reload callbacks, after both loaders have registered their items.
public final class LegacyToolIcons {
    private LegacyToolIcons() {}

    public static final Map<Item, Identifier> MODELS = BuiltInRegistries.ITEM.stream()
            .filter(ToolItem.class::isInstance)
            .collect(Collectors.toUnmodifiableMap(item -> item, item -> BuiltInRegistries.ITEM.getKey(item)
                    .withPrefix("item/").withSuffix("_gui")));
}
*///?}
