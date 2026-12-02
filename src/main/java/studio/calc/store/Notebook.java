package studio.calc.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.*;

public final class Notebook {
    public record Entry(String expression, String result, boolean degrees) {}

    private record State(boolean dark, boolean sound, boolean degrees, List<Entry> entries) {}

    private static final State DEFAULT = new State(true, false, true, List.of());
    private static final int LIMIT = 50;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final System.Logger LOG = System.getLogger(Notebook.class.getName());
    private static final Object WRITE_LOCK = new Object();

    private final Path file;
    private State saved = DEFAULT;
    private Changes pending = new Changes();

    public static Notebook openDefault() {
        String override = System.getProperty("studio.calc.dataDir");
        if (override != null && !override.isBlank()) {
            return new Notebook(Path.of(override, "notebook.json"));
        }
        String local = System.getenv("LOCALAPPDATA");
        Path parent = local == null || local.isBlank()
                ? Path.of(System.getProperty("user.home"), ".local", "share") : Path.of(local);
        return new Notebook(parent.resolve("CalculatorStudio/notebook.json"));
    }

    public Notebook(Path file) {
        this.file = file.toAbsolutePath().normalize();
        try {
            saved = read();
        } catch (IOException e) {
            LOG.log(System.Logger.Level.WARNING, "无法读取计算器记录 {0}：{1}", this.file, e.toString());
        }
    }

    public synchronized List<Entry> entries() {
        return pending.merge(saved).entries();
    }

    public synchronized void add(String expression, String result, boolean degrees) {
        if (expression == null || expression.isBlank() || result == null || result.isBlank()) return;
        pending.entries.addFirst(new Entry(expression, result, degrees));
        if (pending.entries.size() > LIMIT) pending.entries.removeLast();
        save();
    }

    public synchronized void clear() {
        pending.entries.clear();
        pending.clearHistory = true;
        save();
    }

    public synchronized boolean dark() {
        return Objects.requireNonNullElse(pending.dark, saved.dark());
    }

    public synchronized void setDark(boolean dark) {
        pending.dark = dark;
        save();
    }

    public synchronized boolean sound() {
        return Objects.requireNonNullElse(pending.sound, saved.sound());
    }

    public synchronized void setSound(boolean sound) {
        pending.sound = sound;
        save();
    }

    public synchronized boolean degrees() {
        return Objects.requireNonNullElse(pending.degrees, saved.degrees());
    }

    public synchronized void setDegrees(boolean degrees) {
        pending.degrees = degrees;
        save();
    }

    private void save() {
        // JVM 内先串行化，独立进程再通过同一文件锁保护整个读、改、写过程。
        synchronized (WRITE_LOCK) {
            try {
                Files.createDirectories(file.getParent());
                Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
                try (var channel = FileChannel.open(lockFile, CREATE, WRITE);
                     var lock = channel.lock()) {
                    State next = pending.merge(read());
                    Path temp = file.resolveSibling(file.getFileName() + ".tmp");
                    Files.writeString(temp, JSON.toJson(next), CREATE, TRUNCATE_EXISTING, WRITE, SYNC);
                    Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING);
                    saved = next;
                    pending = new Changes();
                }
            } catch (IOException e) {
                LOG.log(System.Logger.Level.WARNING, "计算器记录暂未保存 {0}：{1}", file, e.toString());
            }
        }
    }

    private State read() throws IOException {
        try {
            JsonElement root = JSON.fromJson(Files.readString(file), JsonElement.class);
            if (root == null || !root.isJsonObject()) return saved;
            JsonObject data = root.getAsJsonObject();
            List<Entry> history = new ArrayList<>();
            JsonElement rows = data.get("entries");
            if (rows != null && rows.isJsonArray()) {
                for (JsonElement row : rows.getAsJsonArray()) {
                    if (!row.isJsonObject()) continue;
                    JsonObject item = row.getAsJsonObject();
                    String expression = text(item.get("expression"));
                    String result = text(item.get("result"));
                    Boolean degrees = bool(item, "degrees", item.has("degrees") ? null : true);
                    if (expression != null && result != null && degrees != null) {
                        history.add(new Entry(expression, result, degrees));
                        if (history.size() == LIMIT) break;
                    }
                }
            }
            return new State(bool(data, "dark", DEFAULT.dark()), bool(data, "sound", DEFAULT.sound()),
                    bool(data, "degrees", DEFAULT.degrees()), List.copyOf(history));
        } catch (NoSuchFileException e) {
            return saved;
        } catch (JsonParseException | CharacterCodingException e) {
            LOG.log(System.Logger.Level.WARNING, "计算器记录格式损坏 {0}：{1}", file, e.toString());
            return saved;
        }
    }

    private static String text(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return null;
        String text = value.getAsString();
        return text.isBlank() ? null : text;
    }

    private static Boolean bool(JsonObject object, String key, Boolean fallback) {
        JsonElement value = object.get(key);
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
            return value.getAsBoolean();
        }
        return fallback;
    }

    // 写入失败时保留本窗口的修改，重试时可与其他窗口最近保存的状态合并。
    private static final class Changes {
        private final List<Entry> entries = new ArrayList<>();
        private boolean clearHistory;
        private Boolean dark;
        private Boolean sound;
        private Boolean degrees;

        private State merge(State base) {
            List<Entry> history = new ArrayList<>(entries);
            if (!clearHistory) {
                int count = Math.min(LIMIT - history.size(), base.entries().size());
                history.addAll(base.entries().subList(0, count));
            }
            return new State(Objects.requireNonNullElse(dark, base.dark()),
                    Objects.requireNonNullElse(sound, base.sound()),
                    Objects.requireNonNullElse(degrees, base.degrees()), List.copyOf(history));
        }
    }
}
