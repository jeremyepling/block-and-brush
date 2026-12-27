package net.j40climb.mallet.brush;

import java.util.List;
import net.j40climb.mallet.brush.Pigments.Tone;

/** Remember which part of a face the builder chose, independent of tile positions and resource reloads. */
public enum BrushColor {
    AVERAGE, MAIN, ACCENT;

    // A ramp may sort its start to the far end. The color belongs to the face, not a slot.
    public record Pick(String face, BrushColor role) {
        public static final Pick AUTO = new Pick("", MAIN);

        public BrushColor forFace(String id) { return face.equals(id) ? role : MAIN; }

        public Pick forEndpoints(String first, String last) {
            return face.equals(first) || face.equals(last) ? this : AUTO;
        }

        public Pigments.Faces matching(Pigments.Faces faces) {
            return role.forPalette(faces, face);
        }
    }

    public Tone tone(Pigments.Faces faces, String id) {
        if (this != AVERAGE) {
            var pair = faces.components(id);
            if (!pair.isEmpty()) return this == MAIN ? pair.getFirst() : pair.getLast();
        }
        return faces.tone(id);
    }

    // Keep the catalog and placement constraints intact. Only the selected anchor
    // can opt into an accent. Every other candidate has one automatic matching color.
    public Pigments.Faces forPalette(Pigments.Faces source, String anchor) {
        return new Pigments.Faces() {
            @Override public Tone tone(String id) {
                return (id.equals(anchor) ? BrushColor.this : MAIN).tone(source, id);
            }

            @Override public List<String> materials(boolean creative, BrushSettings.Shape filter) {
                return source.materials(creative, filter);
            }

            @Override public boolean included(String id) { return source.included(id); }

            @Override public boolean supported(String item) { return source.supported(item); }

            @Override public boolean allowAutomatic(String item, PaletteBuilder.Style style) {
                return source.allowAutomatic(item, style);
            }

            @Override public List<String> variants(String item, String sample) {
                return source.variants(item, sample);
            }

            @Override public List<String> automaticVariants(String item, String sample) {
                return source.automaticVariants(item, sample);
            }

            @Override public Object textureKey(String id) { return source.textureKey(id); }

            @Override public Pigments.Texture texture(String id) { return source.texture(id); }

            @Override public Tone averageTone(String id) {
                return id.equals(anchor) && BrushColor.this == ACCENT ? tone(id) : source.averageTone(id);
            }

            @Override public double contrast(String id) { return source.contrast(id); }
        };
    }
}
