package net.j40climb.mallet.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class HistoryButton extends WheelButton {
    private final HistoryTarget target;

    HistoryButton(HistoryTarget target, Component label, WheelAction action, WheelPalette palette, OnPress press) {
        super(target.centerX(), target.centerY(), target.size(), layout(target, label), label, action, palette, press);
        this.target = target;
    }

    private static WheelLabel layout(HistoryTarget target, Component label) {
        var font = Minecraft.getInstance().font;
        int icon = target.size() == 56 ? 24 : 20;
        float scale = Math.min(icon / 20f, (target.size() - 6f) / font.width(label));
        int top = target.centerY() - (icon + 2 + Math.round(scale * font.lineHeight)) / 2;
        return new WheelLabel(icon, top, scale);
    }

    @Override boolean contains(int x, int y) {
        return target.contains(x, y);
    }

    @Override void drawFace(GuiGraphicsExtractor g, int face, int rim) {
        int x = getX(), y = getY(), right = x + getWidth(), bottom = y + getHeight();
        g.fill(x + 2, y, right - 2, y + 1, rim);
        g.fill(x + 2, bottom - 1, right - 2, bottom, rim);
        g.fill(x, y + 2, x + 1, bottom - 2, rim);
        g.fill(right - 1, y + 2, right, bottom - 2, rim);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, face);
    }
}
