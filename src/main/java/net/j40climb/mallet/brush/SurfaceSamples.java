package net.j40climb.mallet.brush;

import com.google.gson.*;
import net.j40climb.mallet.edit.FileStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static net.j40climb.mallet.edit.Plan.*;

/** Personal color history only. No selection, structure, or permission can be restored from it. */
public final class SurfaceSamples {
    private static final Gson JSON = new GsonBuilder()
            .registerTypeAdapter(Point.class,new FileStore.PointAdapter().nullSafe()).create();
    private final Path directory;
    private final Map<Page,Map<Key,Stamp>> pages = new LinkedHashMap<>(16,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<Page,Map<Key,Stamp>> entry) { return size() > 16; }
    };

    public record Sample(List<String> mix, boolean automatic) {
        public Sample {
            mix = List.copyOf(mix);
            if (mix.isEmpty() || mix.size() > 5) throw new IllegalArgumentException("Invalid sample");
        }
    }

    private record Page(int x,int z) {
        static Page at(Point p) { return new Page(p.x() >> 7,p.z() >> 7); }
    }
    private record Key(Point position, Point face, String mode) {}
    private record Stamp(Sample palette, String original, String painted) {}
    private record Row(Point face, String mode, Stamp stamp, List<Point> positions) {}

    public SurfaceSamples(Path directory) { this.directory = directory; }

    /** The journal path already identifies the save and dimension. Keep the player boundary here. */
    public static SurfaceSamples forPlayer(Path journal, UUID player) {
        String name = journal.getFileName().toString();
        String dimension = name.endsWith(".json") ? name.substring(0,name.length()-5) : name;
        return new SurfaceSamples(journal.resolveSibling("samples").resolve(dimension).resolve(player.toString()));
    }

    private Path file(Page page) {
        return directory.resolve(page.x()+"_"+page.z()+".json.gz");
    }

    private Map<Key,Stamp> load(Page page) {
        // Preserve stroke order so adjacent coordinates stay close in the compressed page.
        var result = new LinkedHashMap<Key,Stamp>();
        var path = file(page);
        if (Files.notExists(path)) return result;
        try (var in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(path)),StandardCharsets.UTF_8)) {
            for (var row : JSON.fromJson(in,Row[].class)) {
                for (var p : row.positions()) result.put(new Key(p,row.face(),row.mode()),row.stamp());
            }
            return result;
        } catch (IOException | RuntimeException error) {
            throw new IllegalStateException("Cannot read surface samples",error);
        }
    }

    public Sample find(Point p, Point face, String mode, String block) {
        var stamp = pages.computeIfAbsent(Page.at(p),this::load).get(new Key(p,face,mode));
        return stamp != null && (stamp.original().equals(item(block)) || stamp.painted().equals(item(block)))
                ? stamp.palette() : null;
    }

    public void remember(BrushSelection selection, String mode, Sample sample, Map<Point,String> painted) {
        var batches = new HashMap<Page,List<Point>>();
        for (var p : selection.cells().keySet())
            batches.computeIfAbsent(Page.at(p),key -> new ArrayList<>()).add(p);
        batches.forEach((page,points) -> {
            var cells = pages.computeIfAbsent(page,this::load);
            boolean changed = false;
            for (var p : points) {
                var key = new Key(p,selection.normals().get(p),mode);
                var before = item(selection.cells().get(p).block());
                var after = item(painted.getOrDefault(p,before));
                var previous = cells.get(key);
                if (previous != null && previous.palette().equals(sample) && !painted.containsKey(p)
                        && (before.equals(previous.original()) || before.equals(previous.painted()))) continue;
                var stamp = new Stamp(sample,before,after);
                if (!stamp.equals(previous)) {
                    cells.put(key,stamp);
                    changed = true;
                }
            }
            if (changed) save(page,cells);
        });
    }

    private static final class FastGzip extends GZIPOutputStream {
        FastGzip(OutputStream output) throws IOException {
            super(output,16384);
            def.setLevel(Deflater.BEST_SPEED);
        }
    }

    private void save(Page page, Map<Key,Stamp> cells) {
        record Group(Point face, String mode, Stamp stamp) {}
        var groups = new HashMap<Group,List<Point>>();
        cells.forEach((key,stamp) -> groups.computeIfAbsent(new Group(key.face(),key.mode(),stamp),
                ignored -> new ArrayList<>()).add(key.position()));
        var rows = new ArrayList<Row>();
        groups.forEach((g,positions) -> rows.add(new Row(g.face(),g.mode(),g.stamp(),positions)));
        var path = file(page);
        var tmp = path.resolveSibling(path.getFileName()+".tmp");
        try {
            Files.createDirectories(directory);
            try (var out = new BufferedWriter(new OutputStreamWriter(
                    new FastGzip(Files.newOutputStream(tmp)),StandardCharsets.UTF_8))) {
                JSON.toJson(rows,out);
            }
            Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            pages.remove(page);
            throw new IllegalStateException("Cannot save surface samples",error);
        }
    }
}
