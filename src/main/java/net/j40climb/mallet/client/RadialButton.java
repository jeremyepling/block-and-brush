package net.j40climb.mallet.client;

import net.j40climb.mallet.ToolItem;
import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
//? if >=26.1 {
//? if <26.4 {
import net.minecraft.client.renderer.RenderPipelines;
//?} else {
/*import net.minecraft.client.gui.GuiPipeline;
*///?}
//?}

/** Focusable sector with the toolkit's pointer target and Workshop's colors. */
final class RadialButton extends Button {
    private final RadialWedge wedge;
    private final WheelAction action;
    private final Identifier icon;
    private final WheelPalette palette;

    RadialButton(RadialWedge wedge, Component label, WheelAction action, WheelPalette palette, OnPress press) {
        super(wedge.labelX() - 8, wedge.labelY() - 8, 16, 16, label, press, DEFAULT_NARRATION);
        this.wedge = wedge;
        this.action = action;
        this.icon = Identifier.fromNamespaceAndPath(ToolItem.MOD_ID, action.iconPath());
        this.palette = palette;
    }

    WheelAction action() { return action; }

    @Override
    public boolean isMouseOver(double x, double y) {
        return isActive() && wedge.contains(x, y);
    }

    //? if <26.1 {
    /*@Override
    protected boolean clicked(double x, double y) {
        return isMouseOver(x, y);
    }
    *///?}

    @Override
    //? if <26.4 {
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
    //?} else {
    /*protected void extractContents(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
    *///?}
        isHovered = wedge.contains(mouseX, mouseY);
        var minecraft = Minecraft.getInstance();
        boolean highlighted = isHovered || isFocused() && minecraft.getLastInputType().isKeyboard();
        int face = highlighted ? WheelPalette.HIGHLIGHT : WheelPalette.FACE;
        int rim = highlighted ? palette.metal() : WheelPalette.RIM;
        WheelSector.draw(g, wedge, face, rim, minecraft.getWindow().getGuiScale());
        var font = minecraft.font;
        int x = wedge.labelX(), y = wedge.labelY();
        int size = wedge.outer() >= 120 ? 24 : wedge.outer() >= 95 ? 20 : 16;
        float textScale = wedge.outer() >= 120 && font.width(getMessage()) * 1.25f <= wedge.labelWidth() ? 1.25f : 1;
        int top = y - (size + 2 + Math.round(font.lineHeight * textScale)) / 2;
        push(g, x, top, size / 16f);
        //? if <26.1 {
        /*g.blit(icon, -8, 0, 0, 0, 16, 16, 16, 16);
        *///?} else {
        //? if <26.4 {
        g.blit(RenderPipelines.GUI_TEXTURED, icon, -8, 0, 0, 0, 16, 16, 16, 16);
        //?} else {
        /*g.blit(GuiPipeline.TEXTURED, icon, -8, 0, 0, 0, 16, 16, 16, 16);
        *///?}
        //?}
        pop(g);
        push(g, x, top + size + 2, textScale);
        g.centeredText(font, getMessage(), 0, 0, highlighted ? WheelPalette.HONEY : WheelPalette.LABEL);
        pop(g);
    }

    static void push(GuiGraphicsExtractor g, int x, int y, float scale) {
        //? if >=26.1 {
        g.pose().pushMatrix().translate(x, y).scale(scale, scale);
        //?} else {
        /*g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        *///?}
    }

    static void pop(GuiGraphicsExtractor g) {
        //? if >=26.1 {
        g.pose().popMatrix();
        //?} else {
        /*g.pose().popPose();
        *///?}
    }
}
