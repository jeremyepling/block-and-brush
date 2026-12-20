package net.j40climb.mallet.client;

import net.j40climb.mallet.internal.toolkit.radial.RadialWedge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class RadialButton extends WheelButton {
    private final RadialWedge wedge;

    RadialButton(RadialWedge wedge, Component label, WheelAction action, WheelPalette palette, OnPress press) {
        super(wedge.labelX(), wedge.labelY(), 16,
                WheelLabel.fit(wedge, Minecraft.getInstance().font.width(label), Minecraft.getInstance().font.lineHeight),
                label, action, palette, press);
        this.wedge = wedge;
    }

    @Override boolean contains(int x, int y) {
        return wedge.contains(x, y);
    }

    @Override void drawFace(GuiGraphicsExtractor g, int face, int rim) {
        WheelSector.draw(g, wedge, face, rim, Minecraft.getInstance().getWindow().getGuiScale());
    }
}
