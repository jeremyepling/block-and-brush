package net.j40climb.mallet.client;

import java.util.ArrayList;
import java.util.List;
import net.j40climb.mallet.Tool;

/** Mode selection is server-authoritative. History and sampling stay outside mode cycling. */
record WheelAction(String id, String command) {
    static final WheelAction SAMPLE = new WheelAction("sample", "");

    String iconPath() {
        return "textures/gui/wheel/" + id + ".png";
    }

    static WheelAction mode(String id) {
        return new WheelAction(id, "mallet mode " + Tool.commandName(id));
    }

    static List<WheelAction> forTool(Tool tool) {
        if (tool != Tool.MALLET && tool != Tool.BRUSH) return List.of();
        var actions = new ArrayList<WheelAction>();
        for (String mode : tool.modes) actions.add(mode(mode));
        if (tool == Tool.BRUSH) actions.add(SAMPLE);
        else {
            actions.add(new WheelAction("undo", "mallet undo"));
            actions.add(new WheelAction("redo", "mallet redo"));
        }
        return List.copyOf(actions);
    }
}
