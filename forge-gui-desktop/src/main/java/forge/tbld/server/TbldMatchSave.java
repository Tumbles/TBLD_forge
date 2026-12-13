package forge.tbld.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * The save file of one online match (Brett, 2026-12-13), so a match survives a crash or a restart of the game server. It is
 * written after every action, on a thread of its own: the new save goes to {@code <id>.json.tmp}, the save it replaces
 * becomes {@code <id>.json.prev}, and the new one becomes {@code <id>.json}. Loading reads {@code <id>.json} and, if that
 * is missing or can't be read, {@code <id>.json.prev}: the save from one action earlier.
 *
 * <p>Saving is on only when a folder is configured: {@code -Dtbld.saveDir} or the environment variable
 * {@code TBLD_SAVE_DIR}.
 */
public final class TbldMatchSave {

    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        final Thread t = new Thread(r, "tbld-save");
        t.setDaemon(true);
        return t;
    });

    private final Path dir;
    private final String id;
    private final Supplier<JsonObject> state;
    /** A write is queued and hasn't read the state yet: later changes are in it too. */
    private final AtomicBoolean queued = new AtomicBoolean();
    private volatile boolean removed;

    TbldMatchSave(final Path dir, final String id, final Supplier<JsonObject> state) {
        this.dir = dir;
        this.id = id;
        this.state = state;
    }

    /** The configured save folder, or null: no saves. */
    static Path configuredDir() {
        final String d = System.getProperty("tbld.saveDir", System.getenv("TBLD_SAVE_DIR"));
        return d == null || d.isBlank() ? null : Path.of(d.trim());
    }

    private Path file(final String suffix) {
        return dir.resolve(id + ".json" + suffix);
    }

    /** Writes the match's state soon, on the save thread. Changes made before the write starts are in it. */
    void saveSoon() {
        if (removed || !queued.compareAndSet(false, true)) {
            return;
        }
        WRITER.execute(() -> {
            queued.set(false);
            if (removed) {
                return;
            }
            try {
                write(state.get());
            } catch (final IOException | RuntimeException e) {
                System.out.println("TBLD match " + id + ": saving failed: " + e);
            }
        });
    }

    private void write(final JsonObject o) throws IOException {
        Files.createDirectories(dir);
        final Path tmp = file(".tmp");
        Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
        final Path cur = file("");
        if (Files.exists(cur)) {
            move(cur, file(".prev"));
        }
        move(tmp, cur);
    }

    private static void move(final Path from, final Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (final AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The match is over or cancelled: its save files are deleted and nothing more is written. */
    void remove() {
        removed = true;
        WRITER.execute(() -> {
            for (final String s : new String[] { "", ".prev", ".tmp" }) {
                try {
                    Files.deleteIfExists(file(s));
                } catch (final IOException e) {
                    System.out.println("TBLD match " + id + ": deleting the save failed: " + e);
                }
            }
        });
    }

    /** The ids of the matches saved in {@code dir}. */
    static List<String> savedIds(final Path dir) {
        final TreeSet<String> ids = new TreeSet<>();
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        try (var files = Files.list(dir)) {
            files.forEach(p -> {
                final String n = p.getFileName().toString();
                if (n.endsWith(".json")) {
                    ids.add(n.substring(0, n.length() - 5));
                } else if (n.endsWith(".json.prev")) {
                    ids.add(n.substring(0, n.length() - 10));
                }
            });
        } catch (final IOException e) {
            System.out.println("TBLD: reading the save folder failed: " + e);
        }
        return new ArrayList<>(ids);
    }

    /**
     * The saves of a match, newest first, that can be read: the latest and the one from an action before it. A caller that
     * can't use the first (it fails to load) tries the next.
     */
    static List<JsonObject> load(final Path dir, final String id) {
        final List<JsonObject> out = new ArrayList<>();
        for (final String s : new String[] { "", ".prev" }) {
            final Path p = dir.resolve(id + ".json" + s);
            if (!Files.exists(p)) {
                continue;
            }
            try {
                out.add(JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (final IOException | RuntimeException e) {
                System.out.println("TBLD match " + id + ": the save " + p.getFileName() + " can't be read: " + e);
            }
        }
        return out;
    }

    /** Waits until every save queued so far is written (tests). */
    public static void flush() {
        try {
            WRITER.submit(() -> { }).get();
        } catch (final Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
