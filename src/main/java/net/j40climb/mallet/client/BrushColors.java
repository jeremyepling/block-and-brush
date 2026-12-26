package net.j40climb.mallet.client;

import java.util.*;
import net.j40climb.mallet.brush.BrushColor;
import net.j40climb.mallet.brush.Pigments;
import net.j40climb.mallet.brush.Pigments.Tone;

/** One visible block face per choice. Each group has a fixed layout independent of the selection. */
final class BrushColors {
    static final int SIDE = 9;
    record Block(String id, Tone tone) {
        double distance(Tone target) {
            return net.j40climb.mallet.brush.ColorMatch.squared(tone, target);
        }
    }

    private final List<Block> blocks;
    private final Pigments.Faces faces;
    private BrushColumn column;
    private String base;
    private BrushAtlas atlas;
    private BrushLayout.AtlasColumns columns;
    private int active = -1, selectedSlot = -1;

    BrushColors(String start, Set<String> stock, boolean creative, Pigments.Faces faces) {
        this.faces = faces;
        blocks = Pigments.suggestions(start, stock, Pigments.paletteShape(start), creative, faces)
                .stream().map(id -> new Block(id, primary(id).tone(faces, id))).toList();
        select(start);
    }

    // A saved rotation may share its sprite with another orientation. Rebuild once so
    // SwatchFace can prefer that exact ID, even when the material shape did not change.
    boolean canSelect(String id) {
        return base.equals(id) || blocks.stream().anyMatch(b -> b.id.equals(id));
    }
    boolean empty() { return blocks.isEmpty(); }
    String block(int index) {
        return column().id(index);
    }
    // Reuse the same map as the player moves between swatches in this material group.
    private BrushAtlas atlas() {
        if (atlas == null) {
            atlas = new BrushAtlas(blocks, faces::components);
            // Every populated column has a shade tile in the first row.
            columns = new BrushLayout.AtlasColumns(i -> atlas.rows() > 0 && atlas.tile(i) != null);
            updateSelection();
        }
        return atlas;
    }

    BrushLayout.AtlasColumns columns() {
        atlas();
        return columns;
    }

    int rows() { return atlas().rows(); }
    Block atlas(int index) { return atlas().tile(index); }
    int group(String id) { return atlas().group(id); }
    int secondaryColumn(String id) { return atlas().secondaryGroup(id) % BrushAtlas.COLUMNS; }
    int highlighted() {
        atlas();
        return active;
    }

    int selectedSlot() {
        atlas();
        return selectedSlot;
    }

    List<String> members(int index) {
        return atlas().members(index).stream().map(Block::id).toList();
    }

    BrushColor primary(String id) {
        return faces.dominant(id) || !faces.visibleAverage(id) ? BrushColor.MAIN : BrushColor.AVERAGE;
    }

    BrushColumn column() {
        atlas();
        return column;
    }

    Tone tone(int index) {
        var cell = column().cell(index);
        return cell == null ? null : cell.tone();
    }

    int group(String id, BrushColor role) {
        if (role == primary(id)) return group(id);
        if (role == BrushColor.AVERAGE || faces.components(id).isEmpty()) return -1;
        Tone target = role.tone(faces, id);
        int index = atlas().closest(target);
        return atlas.members(index).stream().anyMatch(b -> b.id.equals(id) && b.tone.equals(target))
                ? index : -1;
    }

    void select(String id) {
        if (id.equals(base)) return;
        base = id;
        if (atlas != null) updateSelection();
    }

    // A grid click stays in the column the player was browsing, even for a shared face.
    void selectVisible(String id) {
        int secondary = atlas().secondaryGroup(id);
        if (secondary >= 0 && secondary % BrushAtlas.COLUMNS == active % BrushAtlas.COLUMNS) {
            base = id;
            updateSelection(secondary);
        } else select(id);
    }

    private void updateSelection() {
        updateSelection(atlas.group(base));
    }

    private void updateSelection(int group) {
        int family = group % BrushAtlas.COLUMNS;
        if (group < 0) {
            // Saved, out-of-stock targets stay visible until another face is chosen.
            column = new BrushColumn(List.of(new Block(base, primary(base).tone(faces, base))));
        } else if (column == null || family != active % BrushAtlas.COLUMNS) {
            column = new BrushColumn(blocks.stream()
                    .filter(b -> atlas.group(b.id()) % BrushAtlas.COLUMNS == family
                            || secondaryColumn(b.id()) == family).toList());
        }
        active = group;
        selectedSlot = -1;
        for (int i = 0; i < column.size(); i++) {
            if (base.equals(column.id(i))) {
                selectedSlot = i;
                break;
            }
        }
    }

    // Switch before sizing the viewport, even when the same face was selected in a shared column.
    void focusPrimary() {
        if (highlighted() != group(base)) updateSelection();
    }

    void reveal() {
        int index = highlighted();
        if (index < 0) return;
        int next = index + BrushAtlas.COLUMNS;
        column.reveal(selectedSlot, index < BrushAtlas.COLUMNS,
                next >= atlas.rows() * BrushAtlas.COLUMNS || atlas.tile(next) == null);
    }

    List<String> choices() {
        return blocks.stream().map(Block::id).toList();
    }
}
