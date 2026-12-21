package net.j40climb.mallet.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.BrushNetwork;
import net.j40climb.mallet.BrushPackets.BookList;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.edit.BlueprintLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
//? if >=26.1 {
import net.minecraft.client.input.KeyEvent;
//?}
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Only the server owns the library. A row loads a copy into the clipboard for a separate paste. */
public final class SketchbookScreen extends Screen {
    private static final int ROW = 22;
    private static final int FRAME = 130;
    private final MalletWheelInput.Context owner;
    private final List<Button> rows = new ArrayList<>();
    private List<String> names = List.of();
    private EditBox name;
    private Button save, previous, next;
    private int left, top, right, bottom, page, blocks;
    private boolean requested, pending;
    private String message = "", saving = "";

    public SketchbookScreen() {
        super(label("title"));
        owner = MalletWheelInput.Context.capture(Minecraft.getInstance().player);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("sketchbook.builders_workshop." + key,args);
    }

    private boolean valid() {
        return owner != null && owner.item().tool == Tool.SKETCHBOOK
                && owner.equals(MalletWheelInput.Context.capture(minecraft.player));
    }

    @Override
    public void tick() {
        if (!valid()) onClose();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        int first = page * rows.size();
        int count = Math.clamp((height - FRAME - 16) / ROW,1,8);
        page = first / count;
        left = Math.max(8,(width - 292) / 2);
        right = width - left;
        top = (height - FRAME - count * ROW) / 2;
        bottom = height - top;
        name = addRenderableWidget(new EditBox(font,left + 11,top + 42,right - left - 89,20,name,label("name")));
        name.setMaxLength(BlueprintLibrary.NAME_LENGTH);
        name.setHint(label("name"));
        name.setTextColor(WheelPalette.LABEL);
        save = button(right - 72,top + 42,62,label("save"),this::save);
        name.setResponder(value -> updateSave());
        previous = button(right - 132,top + 69,64,label("previous"),() -> turn(-1));
        next = button(right - 70,top + 69,60,label("next"),() -> turn(1));
        rows.clear();
        for (int i = 0; i < count; i++) {
            int row = i;
            rows.add(addRenderableWidget(new PlanButton(left + 10,top + 93 + i * ROW,right - left - 20,
                    Component.empty(),ignored -> load(row),true)));
        }
        button(right - 72,bottom - 29,62,CommonComponents.GUI_DONE,this::onClose);
        if (!requested && valid()) {
            requested = pending = true;
            BrushNetwork.book("list","");
        }
        refresh();
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(name);
    }

    private Button button(int x, int y, int width, Component text, Runnable action) {
        return addRenderableWidget(new PlanButton(x,y,width,text,ignored -> action.run(),false));
    }

    private void turn(int delta) {
        page += delta;
        refresh();
        setInitialFocus(rows.getFirst());
    }

    private void updateSave() {
        String value = name.getValue().strip();
        save.active = ready() && blocks > 0 && names.size() < BlueprintLibrary.LIMIT
                && !value.isEmpty() && !names.contains(value);
    }

    private void refresh() {
        updateSave();
        previous.active = ready() && page > 0;
        next.active = ready() && (page + 1) * rows.size() < names.size();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int index = page * rows.size() + i;
            boolean visible = index < names.size();
            //? if >=26.4 {
            /*row.setVisible(visible);
            *///?} else {
            row.visible = visible;
            //?}
            row.active = visible && ready();
            if (visible) row.setMessage(Component.literal(names.get(index)));
        }
    }

    private void save() {
        if (!valid() || !save.active) return;
        saving = name.getValue().strip();
        pending = true;
        refresh();
        BrushNetwork.book("save",saving);
    }

    private void load(int row) {
        if (!valid() || !rows.get(row).active) return;
        pending = true;
        refresh();
        BrushNetwork.book("load",names.get(page * rows.size() + row));
    }

    boolean ready() { return requested && !pending; }
    boolean containsPlan(String value) { return names.contains(value); }

    public static void receive(BookList list) {
        if (MalletWheelInput.screen(Minecraft.getInstance()) instanceof SketchbookScreen screen
                && screen.valid() && screen.pending) screen.accept(list);
    }

    private void accept(BookList list) {
        pending = false;
        if (list.close()) {
            onClose();
            return;
        }
        names = List.copyOf(list.names());
        blocks = list.blocks();
        message = list.message();
        int index = names.indexOf(saving);
        if (index >= 0) {
            page = index / rows.size();
            if (name.getValue().strip().equals(saving)) name.setValue("");
        } else page = Math.min(page,Math.max(0,names.size() - 1) / rows.size());
        saving = "";
        refresh();
        if (blocks > 0) setInitialFocus(name);
        else if (!names.isEmpty()) setInitialFocus(rows.getFirst());
    }

    @Override
    //? if >=26.1 {
    public boolean keyPressed(KeyEvent event) {
        return libraryKey(event.key()) || super.keyPressed(event);
    }
    //?} else {
    /*public boolean keyPressed(int key, int scancode, int modifiers) {
        return libraryKey(key) || super.keyPressed(key,scancode,modifiers);
    }
    *///?}

    private boolean libraryKey(int key) {
        if (name.isFocused() && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
            save();
            return true;
        }
        if (key == InputConstants.KEY_PAGEUP && previous.active) turn(-1);
        else if (key == InputConstants.KEY_PAGEDOWN && next.active) turn(1);
        else return false;
        return true;
    }

    private void text(GuiGraphicsExtractor g, Component text, int x, int y, int color) {
        //? if >=26.1 {
        g.text(font,text,x,y,color);
        //?} else {
        /*g.drawString(font,text,x,y,color);
        *///?}
    }

    @Override
    //? if <26.4 {
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
    //?} else {
    /*public void extractRenderState(GuiGraphicsExtractor g) {
    *///?}
        g.fill(left - 1,top - 1,right + 1,bottom + 1,0xff976945);
        g.fill(left,top,right,bottom,0xff241e1b);
        g.fill(left,top,right,top + 24,0xff483122);
        g.fill(left,top,right,top + 1,WheelPalette.HONEY);
        g.item(owner.player().getMainHandItem(),left + 8,top + 4);
        text(g,getTitle(),left + 29,top + 8,WheelPalette.HONEY);
        text(g,blocks == 0 ? label("empty") : label("clipboard",blocks),left + 11,top + 29,WheelPalette.LABEL);
        text(g,label("plans",names.size()),left + 11,top + 75,WheelPalette.HONEY);
        if (ready() && names.isEmpty())
            g.centeredText(font,label("none"),width / 2,(top + 93 + bottom - 37) / 2 - 4,0xffc3b6aa);
        String status = pending ? label("waiting").getString() : message;
        text(g,Component.literal(font.plainSubstrByWidth(status,right - left - 89)),left + 11,bottom - 23,WheelPalette.LABEL);
        //? if <26.4 {
        super.extractRenderState(g,mouseX,mouseY,tick);
        //?} else {
        /*super.extractRenderState(g);
        *///?}
    }

    private final class PlanButton extends Button {
        private final boolean entry;

        PlanButton(int x, int y, int width, Component text, OnPress press, boolean entry) {
            super(x,y,width,20,text,press,DEFAULT_NARRATION);
            this.entry = entry;
        }

        @Override
        //? if <26.4 {
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        //?} else {
        /*protected void extractContents(GuiGraphicsExtractor g) {
        *///?}
            int x = getX(), y = getY(), end = x + getWidth();
            boolean lit = active && (isHovered() || isFocused());
            int ink = !active ? 0xff998d81 : lit ? WheelPalette.HONEY : WheelPalette.LABEL;
            g.fill(x,y,end,y + 20,lit ? WheelPalette.HONEY : entry ? 0xff514238 : 0xff816046);
            g.fill(x + 1,y + 1,end - 1,y + 19,lit ? WheelPalette.HIGHLIGHT : entry ? 0xff322925 : 0xff463427);
            if (entry) {
                var load = label("load");
                int loadX = end - font.width(load) - 8;
                var plan = Component.literal(font.plainSubstrByWidth(getMessage().getString(),loadX - x - 14));
                text(g,plan,x + 7,y + 6,ink);
                text(g,load,loadX,y + 6,active ? WheelPalette.HONEY : ink);
            } else g.centeredText(font,getMessage(),x + getWidth() / 2,y + 6,ink);
        }
    }
}
