package net.j40climb.mallet.client;

import java.util.List;
import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Focusable Hammer-style sector. Public GUI fills keep the renderer independent of loader internals. */
final class RadialButton extends Button {
    private final RadialWedge wedge;
    private final ItemStack icon;
    private final List<RadialWedge.Span> spans;

    RadialButton(RadialWedge wedge, Component label, ItemStack icon, OnPress press) {
        super(wedge.labelX() - 8, wedge.labelY() - 8, 16, 16, label, press, DEFAULT_NARRATION);
        this.wedge = wedge;
        this.icon = icon;
        this.spans = wedge.spans();
    }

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
        boolean highlighted = isHovered || isFocused();
        int face = highlighted ? 0xfc563c6d : 0xee302836;
        int rim = highlighted ? 0xffffcc72 : 0xff9683a8;
        for (var span : spans) {
            g.fill(span.x(), span.y(), span.end(), span.y() + 1, span.rim() ? rim : face);
        }
        var font = Minecraft.getInstance().font;
        int x = wedge.labelX(), y = wedge.labelY();
        g.item(icon, x - 8, y - 13);
        g.centeredText(font, getMessage(), x, y + 6, highlighted ? 0xffffdf94 : 0xfffaf3ff);
    }
}
