package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWheel;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
//? if >=26.1 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Clicks act immediately. Releasing the opening key or mouse button only dismisses the wheel. */
final class MalletWheelScreen extends Screen {
    private final KeyMapping binding;
    private final MalletWheelInput.Context context;
    private final ItemStack held;
    private final Component hint;
    private final WheelPalette palette;
    private int outer;

    MalletWheelScreen(KeyMapping binding, MalletWheelInput.Context context) {
        super(context.player().getMainHandItem().getHoverName());
        this.binding = binding;
        this.context = context;
        palette = WheelPalette.forTier(context.item().tier);
        held = context.player().getMainHandItem().copy();
        hint = Component.translatable("wheel.builders_workshop.hint", binding.getTranslatedKeyMessage());
    }

    @Override
    protected void init() {
        outer = RadialWheel.fitRadius(width - 48, height - 48);
        var wheel = new RadialWheel(width / 2, height / 2, outer);
        var actions = WheelAction.forTool(context.item().tool);
        for (int i = 0; i < actions.size(); i++) {
            var action = actions.get(i);
            var wedge = wheel.wedge(i, actions.size());
            var label = Component.translatable("wheel.builders_workshop." + action.id());
            addRenderableWidget(new RadialButton(wedge, label, icon(action.id()), palette, ignored -> choose(action)));
        }
    }

    private static ItemStack icon(String action) {
        return new ItemStack(switch (action) {
            case "wall" -> Items.BRICKS;
            case "roof" -> Items.OAK_STAIRS;
            case "break" -> Items.IRON_PICKAXE;
            case "opening" -> Items.OAK_DOOR;
            case "floor" -> Items.OAK_PLANKS;
            case "paint" -> Items.BRUSH;
            case "sample" -> Items.SPYGLASS;
            case "gradient" -> Items.AMETHYST_SHARD;
            case "depth" -> Items.STONE_BRICK_STAIRS;
            case "texture" -> Items.CHISELED_STONE_BRICKS;
            case "weather" -> Items.MOSSY_COBBLESTONE;
            case "undo" -> Items.CLOCK;
            case "redo" -> Items.COMPASS;
            default -> Items.STONE;
        });
    }

    private boolean valid() {
        return context.equals(MalletWheelInput.Context.capture(minecraft.player));
    }

    private void choose(WheelAction action) {
        if (valid()) MalletWheelInput.send(minecraft, action.command());
        else onClose();
    }

    @Override
    //? if <26.4 {
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    //?} else {
    /*public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
    *///?}
        int cx = width / 2, cy = height / 2;
        g.item(held, cx - 8, cy - 8);
        g.centeredText(font, getTitle(), cx, cy - outer - 16, palette.metal());
        g.centeredText(font, hint, cx, cy + outer + 8, WheelPalette.LABEL);
    }

    @Override
    //? if >=26.1 {
    public boolean keyReleased(KeyEvent event) {
        if (!binding.matches(event)) return super.keyReleased(event);
    //?} else {
    /*public boolean keyReleased(int key, int scancode, int modifiers) {
        if (!binding.matches(key, scancode)) return super.keyReleased(key, scancode, modifiers);
    *///?}
        onClose();
        return true;
    }

    @Override
    //? if >=26.1 {
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!binding.matchesMouse(event)) return super.mouseReleased(event);
    //?} else {
    /*public boolean mouseReleased(double x, double y, int button) {
        if (!binding.matchesMouse(button)) return super.mouseReleased(x, y, button);
    *///?}
        onClose();
        return true;
    }

    @Override
    //? if >=26.1 {
    public boolean keyPressed(KeyEvent event) {
        return binding.matches(event) || super.keyPressed(event);
    //?} else {
    /*public boolean keyPressed(int key, int scancode, int modifiers) {
        return binding.matches(key, scancode) || super.keyPressed(key, scancode, modifiers);
    *///?}
    }

    @Override
    public void tick() {
        if (!valid()) onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
