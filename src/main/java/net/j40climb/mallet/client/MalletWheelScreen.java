package net.j40climb.mallet.client;

import net.j40climb.mallet.client.camera.ArchitectsCamera;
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

/** A release selects under the pointer unless the player already chose explicitly. */
final class MalletWheelScreen extends Screen {
    private final KeyMapping binding;
    private final MalletWheelInput.WheelOwner context;
    private final ItemStack original, held;
    private final Component hint;
    private final WheelPalette palette;
    private int outer;
    private boolean chosen;

    MalletWheelScreen(KeyMapping binding, MalletWheelInput.WheelOwner context) {
        this(binding, context, context.camera() ? ArchitectsCamera.cameraStack()
                : net.minecraft.client.Minecraft.getInstance().player.getMainHandItem());
    }

    private MalletWheelScreen(KeyMapping binding, MalletWheelInput.WheelOwner context, ItemStack icon) {
        super(icon.getHoverName());
        this.binding = binding;
        this.context = context;
        palette = WheelPalette.forTier(context.camera() ? net.j40climb.mallet.Tool.Tier.BASIC : context.tool().item().tier);
        original = net.minecraft.client.Minecraft.getInstance().player.getMainHandItem();
        held = icon.copy();
        hint = Component.translatable("wheel.builders_workshop.hint", HudShortcut.label(binding));
    }

    @Override
    protected void init() {
        outer = RadialWheel.fitRadius(width - (context.camera() ? 48 : 128), height - 48);
        var wheel = new RadialWheel(width / 2, height / 2, outer);
        var actions = context.camera()
                ? ArchitectsCamera.choices().stream().map(WheelAction::camera).toList()
                : WheelAction.forTool(context.tool().item().tool);
        for (int i = 0; i < actions.size(); i++) {
            var action = actions.get(i);
            var wedge = wheel.wedge(i, actions.size());
            var label = context.camera()
                    ? Component.translatable("wheel.builders_workshop.camera_" + action.id(), action.choice().id())
                    : Component.translatable("wheel.builders_workshop." + action.id());
            addRenderableWidget(new RadialButton(wedge, label, action, palette, ignored -> choose(action)));
        }
        if (!context.camera()) {
            for (var action : java.util.List.of(WheelAction.UNDO, WheelAction.REDO)) {
                var target = new HistoryTarget(wheel, action == WheelAction.UNDO);
                var label = Component.translatable("wheel.builders_workshop." + action.id());
                addRenderableWidget(new HistoryButton(target, label, action, palette, ignored -> choose(action)));
            }
        }
    }

    private boolean valid() {
        return context.equals(MalletWheelInput.WheelOwner.capture(minecraft))
                && original == minecraft.player.getMainHandItem();
    }

    private void choose(WheelAction action) {
        if (!valid()) {
            onClose();
            return;
        }
        chosen = true;
        if (context.camera()) {
            onClose();
            ArchitectsCamera.choose(action.choice());
        } else if (action == WheelAction.LIBRARY) {
            MalletWheelInput.setScreen(minecraft,new SketchbookScreen());
        } else if (action == WheelAction.SAMPLE) {
            onClose();
            BrushClient.sample(minecraft);
        } else {
            MalletWheelInput.send(minecraft, action.command());
        }
    }

    private boolean release(double x, double y) {
        if (MalletWheelInput.screen(minecraft) != this) return true;
        if (!chosen && valid()) {
            // Use the same hit test and GUI pixels as the rendered highlight, even between frames.
            for (var child : children()) {
                if (child instanceof WheelButton button && button.isMouseOver((int)x, (int)y)) {
                    choose(button.action());
                    break;
                }
            }
        }
        if (MalletWheelInput.screen(minecraft) == this) onClose();
        return true;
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
        WheelButton.push(g, cx, cy, outer >= 120 ? 2 : 1.5f);
        g.item(held, -8, -8);
        WheelButton.pop(g);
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
        var window = minecraft.getWindow();
        var mouse = minecraft.mouseHandler;
        //? if >=26.1 {
        return release(mouse.getScaledXPos(window), mouse.getScaledYPos(window));
        //?} else {
        /*return release(mouse.xpos() * window.getGuiScaledWidth() / window.getScreenWidth(),
                mouse.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        *///?}
    }

    @Override
    //? if >=26.1 {
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!binding.matchesMouse(event)) return super.mouseReleased(event);
        return release(event.x(), event.y());
    //?} else {
    /*public boolean mouseReleased(double x, double y, int button) {
        if (!binding.matchesMouse(button)) return super.mouseReleased(x, y, button);
        return release(x, y);
    *///?}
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
