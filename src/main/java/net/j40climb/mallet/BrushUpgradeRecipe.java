package net.j40climb.mallet;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
//? if >=26.1 {
import net.minecraft.world.item.ItemStackTemplate;
//?} else {
/*import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
*///?}

/** Preserve vanilla shaped matching, recipe-book placement, consumption and remainders. */
final class BrushUpgradeRecipe extends ShapedRecipe {
    static final String ID = "brush_upgrade";

    //? if >=26.1 {
    // Data packs load before item components are bound. Preserve the result template
    // through both codecs and construct the stack only when the player crafts it.
    private final Recipe.CommonInfo common;
    private final CraftingRecipe.CraftingBookInfo book;
    private final ShapedRecipePattern layout;
    private final ItemStackTemplate output;

    private BrushUpgradeRecipe(Recipe.CommonInfo common, CraftingRecipe.CraftingBookInfo book,
                               ShapedRecipePattern layout, ItemStackTemplate output) {
        super(common, book, layout, output);
        this.common = common;
        this.book = book;
        this.layout = layout;
        this.output = output;
    }

    static final RecipeSerializer<ShapedRecipe> SERIALIZER = new RecipeSerializer<>(
            com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                    Recipe.CommonInfo.MAP_CODEC.forGetter(r -> ((BrushUpgradeRecipe) r).common),
                    CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(r -> ((BrushUpgradeRecipe) r).book),
                    ShapedRecipePattern.MAP_CODEC.forGetter(r -> ((BrushUpgradeRecipe) r).layout),
                    ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> ((BrushUpgradeRecipe) r).output)
            ).apply(i, BrushUpgradeRecipe::new)),
            net.minecraft.network.codec.StreamCodec.composite(
                    Recipe.CommonInfo.STREAM_CODEC, r -> ((BrushUpgradeRecipe) r).common,
                    CraftingRecipe.CraftingBookInfo.STREAM_CODEC, r -> ((BrushUpgradeRecipe) r).book,
                    ShapedRecipePattern.STREAM_CODEC, r -> ((BrushUpgradeRecipe) r).layout,
                    ItemStackTemplate.STREAM_CODEC, r -> ((BrushUpgradeRecipe) r).output,
                    BrushUpgradeRecipe::new));

    @Override
    public ItemStack assemble(CraftingInput input) {
        return upgrade(input, super.assemble(input));
    }
    //?} else {
    /*private final ShapedRecipe original;

    private static ShapedRecipe original(ShapedRecipe recipe) {
        return ((BrushUpgradeRecipe) recipe).original;
    }

    private BrushUpgradeRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(),
                new ShapedRecipePattern(recipe.getWidth(), recipe.getHeight(), recipe.getIngredients(), java.util.Optional.empty()),
                recipe.getResultItem(null), recipe.showNotification());
        original = recipe;
    }

    static final RecipeSerializer<ShapedRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override public MapCodec<ShapedRecipe> codec() {
            return SHAPED_RECIPE.codec().xmap(BrushUpgradeRecipe::new, BrushUpgradeRecipe::original);
        }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> streamCodec() {
            return SHAPED_RECIPE.streamCodec().map(BrushUpgradeRecipe::new, BrushUpgradeRecipe::original);
        }
    };

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return upgrade(input, super.assemble(input, registries));
    }
    *///?}

    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() { return SERIALIZER; }

    private static ItemStack upgrade(CraftingInput input, ItemStack result) {
        // The two upgrade recipes each have exactly one brush at the center of the cross.
        if (input.width() != 3 || input.height() != 3) return result;
        var source = input.getItem(1, 1);
        if (source.getItem() instanceof ToolItem tool && tool.tool == Tool.BRUSH
                && result.getItem() instanceof ToolItem upgraded && upgraded.tool == Tool.BRUSH) {
            var preset = BrushMemory.read(source);
            if (preset != null) BrushMemory.save(result, preset);
        }
        return result;
    }
}
