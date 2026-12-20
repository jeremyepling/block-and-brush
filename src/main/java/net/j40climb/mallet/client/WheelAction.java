package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.Tool;
import net.j40climb.mallet.client.camera.ArchitectsCamera.Choice;

/** Mode selection is server-authoritative. History and sampling stay outside mode cycling. */
record WheelAction(String id, String command, Choice choice) {
    WheelAction(String id, String command) {
        this(id, command, null);
    }

    static WheelAction camera(Choice choice) {
        return new WheelAction(choice.action(), "", choice);
    }

    static final WheelAction UNDO = new WheelAction("undo", "mallet undo");
    static final WheelAction REDO = new WheelAction("redo", "mallet redo");
    static final WheelAction LIBRARY = new WheelAction("library", "");
    static final WheelAction SAMPLE = new WheelAction("sample", "");

    String iconPath() {
        return choice == null ? "textures/gui/wheel/" + id + ".png" : choice.icon();
    }

    static WheelAction mode(String id) {
        return new WheelAction(id, "mallet mode " + Tool.commandName(id));
    }

    static List<WheelAction> forTool(Tool tool) {
        var actions = new ArrayList<WheelAction>();
        for (String mode : tool.modes) actions.add(mode(mode));
        if (tool == Tool.BRUSH) actions.add(SAMPLE);
        if (tool == Tool.SKETCHBOOK) actions.add(LIBRARY);
        return List.copyOf(actions);
    }
}
