package net.neoforged.neoforge.common;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Fabric-target compatibility shim (see fabric-26.2/COMPAT.md).
 *
 * <p>Fabric has no config system, and the project's settings live in the shared {@code WikiConfig}, which is written
 * against NeoForge's {@code ModConfigSpec}. This class offers the same builder / value API (only the part
 * {@code WikiConfig} uses) so that file compiles and means the same thing on both loaders. The values are stored in
 * {@code config/integratedntwiki-client.toml}: same file name, same flat keys and same TOML value shapes as NeoForge's
 * client config, so a file can be copied between the two.
 *
 * <p>Behaviour kept from NeoForge: out-of-range, wrongly typed or invalid values fall back to the default and the file is
 * rewritten with every key; a missing file is created with defaults. Not provided: NeoForge's file watching (edits made
 * while the game runs are read on the next start) and its config screen.
 */
public class ModConfigSpec {
    private final List<ConfigValue<?>> entries;
    private volatile Path file;

    private ModConfigSpec(List<ConfigValue<?>> entries) {
        this.entries = entries;
        for (ConfigValue<?> entry : entries) entry.spec = this;
    }

    /** Fabric only (NeoForge's FML does this itself): bind to a file, read it, and write it back if it was incomplete or invalid. */
    public synchronized void bindAndLoad(Path file) {
        this.file = file;
        boolean rewrite = !Files.exists(file);
        Map<String, Object> parsed = Map.of();
        if (!rewrite) {
            try {
                parsed = Toml.parse(Files.readString(file, StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                rewrite = true; // unreadable or malformed: start again from the defaults, as NeoForge does after backing up
            }
        }
        for (ConfigValue<?> entry : entries) {
            if (!entry.load(parsed.get(entry.path))) rewrite = true;
        }
        if (rewrite) save();
    }

    public synchronized void save() {
        Path target = file;
        if (target == null) return;
        StringBuilder out = new StringBuilder();
        for (ConfigValue<?> entry : entries) {
            for (String line : entry.comment) out.append('#').append(line).append('\n');
            String range = entry.rangeComment();
            if (range != null) out.append('#').append(range).append('\n');
            out.append(entry.path).append(" = ").append(Toml.write(entry.get())).append("\n\n");
        }
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, out.toString(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("[integratedntwiki] Could not save " + target + ": " + e);
        }
    }

    // ---------------------------------------------------------------- builder

    public static class Builder {
        private final List<ConfigValue<?>> entries = new ArrayList<>();
        private List<String> pendingComment = List.of();

        public Builder comment(String comment) {
            return comment(new String[] {comment});
        }

        public Builder comment(String... comment) {
            pendingComment = List.of(comment);
            return this;
        }

        private <V extends ConfigValue<?>> V add(V value) {
            value.comment = pendingComment;
            pendingComment = List.of();
            entries.add(value);
            return value;
        }

        @SuppressWarnings("unchecked")
        public <T> ConfigValue<T> define(String path, T defaultValue) {
            return add(new ConfigValue<T>(path, defaultValue, o -> o != null && defaultValue.getClass().isInstance(o), o -> (T) o));
        }

        /** A value that must also pass {@code validator} (NeoForge's {@code define(String, T, Predicate)}); anything else falls back to the default. */
        @SuppressWarnings("unchecked")
        public <T> ConfigValue<T> define(String path, T defaultValue, Predicate<Object> validator) {
            return add(new ConfigValue<T>(path, defaultValue, o -> o != null && defaultValue.getClass().isInstance(o) && validator.test(o), o -> (T) o));
        }

        public BooleanValue define(String path, boolean defaultValue) {
            return add(new BooleanValue(path, defaultValue));
        }

        public IntValue defineInRange(String path, int defaultValue, int min, int max) {
            return add(new IntValue(path, defaultValue, min, max));
        }

        public DoubleValue defineInRange(String path, double defaultValue, double min, double max) {
            return add(new DoubleValue(path, defaultValue, min, max));
        }

        /** A list that may be empty; if any element fails {@code elementValidator} the whole list falls back to the default (as in NeoForge). */
        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, List<? extends T> defaultValue,
                                                                        Supplier<T> newElementSupplier, Predicate<Object> elementValidator) {
            return add(new ListValue<T>(path, defaultValue, elementValidator));
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String path, List<? extends T> defaultValue,
                                                                        Predicate<Object> elementValidator) {
            return add(new ListValue<T>(path, defaultValue, elementValidator));
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(List.copyOf(entries));
        }
    }

    // ---------------------------------------------------------------- values

    public static class ConfigValue<T> implements Supplier<T> {
        final String path;
        final T defaultValue;
        private final Predicate<Object> valid;
        private final java.util.function.Function<Object, T> convert;
        List<String> comment = List.of();
        ModConfigSpec spec;
        private volatile T value;

        ConfigValue(String path, T defaultValue, Predicate<Object> valid, java.util.function.Function<Object, T> convert) {
            this.path = path;
            this.defaultValue = defaultValue;
            this.value = defaultValue;
            this.valid = valid;
            this.convert = convert;
        }

        @Override
        public T get() {
            return value;
        }

        public T getDefault() {
            return defaultValue;
        }

        public void set(T newValue) {
            this.value = newValue;
        }

        /** Writes the whole config file (every value), like {@code ConfigValue#save()} in NeoForge. */
        public void save() {
            if (spec != null) spec.save();
        }

        /** @return false when the stored value was missing or invalid and the default was used instead. */
        boolean load(Object raw) {
            if (raw != null && valid.test(raw)) {
                value = convert.apply(raw);
                return true;
            }
            value = defaultValue;
            return false;
        }

        String rangeComment() {
            return null;
        }
    }

    public static class BooleanValue extends ConfigValue<Boolean> implements BooleanSupplier {
        BooleanValue(String path, boolean defaultValue) {
            super(path, defaultValue, o -> o instanceof Boolean, o -> (Boolean) o);
        }

        @Override
        public boolean getAsBoolean() {
            return get();
        }
    }

    public static class IntValue extends ConfigValue<Integer> implements IntSupplier {
        private final int min, max;

        IntValue(String path, int defaultValue, int min, int max) {
            super(path, defaultValue, o -> o instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())
                    && n.longValue() >= min && n.longValue() <= max, o -> ((Number) o).intValue());
            this.min = min;
            this.max = max;
        }

        @Override
        public int getAsInt() {
            return get();
        }

        @Override
        String rangeComment() {
            return "Range: " + min + " ~ " + max;
        }
    }

    public static class DoubleValue extends ConfigValue<Double> implements DoubleSupplier {
        private final double min, max;

        DoubleValue(String path, double defaultValue, double min, double max) {
            super(path, defaultValue, o -> o instanceof Number n && n.doubleValue() >= min && n.doubleValue() <= max,
                    o -> ((Number) o).doubleValue());
            this.min = min;
            this.max = max;
        }

        @Override
        public double getAsDouble() {
            return get();
        }

        @Override
        String rangeComment() {
            return "Range: " + min + " ~ " + max;
        }
    }

    private static final class ListValue<T> extends ConfigValue<List<? extends T>> {
        @SuppressWarnings("unchecked")
        ListValue(String path, List<? extends T> defaultValue, Predicate<Object> elementValidator) {
            super(path, List.copyOf(defaultValue), o -> {
                if (!(o instanceof List<?> list)) return false;
                for (Object element : list) if (element == null || !elementValidator.test(element)) return false;
                return true;
            }, o -> (List<? extends T>) List.copyOf((List<?>) o));
        }
    }

    // ---------------------------------------------------------------- TOML subset (flat keys; strings, numbers, booleans, string arrays)

    static final class Toml {
        private Toml() {}

        static String write(Object value) {
            if (value instanceof Boolean || value instanceof Integer || value instanceof Long) return value.toString();
            if (value instanceof Number n) {
                String s = Double.toString(n.doubleValue());
                return s.contains("E") || s.contains("e") ? String.format(java.util.Locale.ROOT, "%.10f", n.doubleValue()) : s;
            }
            if (value instanceof List<?> list) {
                StringBuilder b = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) b.append(i == 0 ? "" : ", ").append(write(list.get(i)));
                return b.append(']').toString();
            }
            StringBuilder b = new StringBuilder("\"");
            for (char c : String.valueOf(value).toCharArray()) {
                switch (c) {
                    case '"' -> b.append("\\\"");
                    case '\\' -> b.append("\\\\");
                    case '\n' -> b.append("\\n");
                    case '\r' -> b.append("\\r");
                    case '\t' -> b.append("\\t");
                    default -> {
                        if (c < 0x20 || c == 0x7f) b.append(String.format("\\u%04X", (int) c));
                        else b.append(c);
                    }
                }
            }
            return b.append('"').toString();
        }

        /** Top-level {@code key = value} pairs; tables and comments are skipped. Throws on malformed values. */
        static Map<String, Object> parse(String text) {
            Map<String, Object> out = new LinkedHashMap<>();
            Reader in = new Reader(text);
            while (true) {
                in.skipBlankAndComments();
                if (in.eof()) break;
                if (in.peek() == '[') { in.skipLine(); continue; } // [table] headers are not used by this config
                String key = in.readKey();
                in.skipSpaces();
                in.expect('=');
                in.skipSpaces();
                out.put(key, in.readValue());
                in.skipSpaces();
                if (!in.eof() && in.peek() == '#') in.skipLine();
            }
            return out;
        }

        private static final class Reader {
            private final String s;
            private int i;

            Reader(String s) { this.s = s; }

            boolean eof() { return i >= s.length(); }
            char peek() { return s.charAt(i); }

            void skipSpaces() { while (!eof() && (peek() == ' ' || peek() == '\t')) i++; }

            void skipLine() { while (!eof() && peek() != '\n') i++; }

            void skipBlankAndComments() {
                while (!eof()) {
                    char c = peek();
                    if (c == '#') skipLine();
                    else if (Character.isWhitespace(c)) i++;
                    else break;
                }
            }

            void expect(char c) {
                if (eof() || peek() != c) throw new IllegalArgumentException("Expected '" + c + "' at " + i);
                i++;
            }

            String readKey() {
                int start = i;
                if (!eof() && (peek() == '"' || peek() == '\'')) return readString();
                while (!eof() && (Character.isLetterOrDigit(peek()) || peek() == '_' || peek() == '-' || peek() == '.')) i++;
                if (start == i) throw new IllegalArgumentException("Expected a key at " + i);
                return s.substring(start, i);
            }

            Object readValue() {
                if (eof()) throw new IllegalArgumentException("Missing value");
                char c = peek();
                if (c == '"' || c == '\'') return readString();
                if (c == '[') return readArray();
                int start = i;
                while (!eof() && peek() != ',' && peek() != ']' && peek() != '#' && peek() != '\n' && peek() != '\r') i++;
                String token = s.substring(start, i).trim().replace("_", "");
                if (token.equals("true")) return Boolean.TRUE;
                if (token.equals("false")) return Boolean.FALSE;
                try {
                    return token.contains(".") || token.contains("e") || token.contains("E")
                            ? (Object) Double.parseDouble(token) : (Object) Long.parseLong(token);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Bad value '" + token + "'");
                }
            }

            List<Object> readArray() {
                expect('[');
                List<Object> list = new ArrayList<>();
                while (true) {
                    skipBlankAndComments();
                    if (eof()) throw new IllegalArgumentException("Unterminated array");
                    if (peek() == ']') { i++; return list; }
                    list.add(readValue());
                    skipBlankAndComments();
                    if (!eof() && peek() == ',') i++;
                }
            }

            String readString() {
                char quote = peek();
                i++;
                StringBuilder b = new StringBuilder();
                while (true) {
                    if (eof()) throw new IllegalArgumentException("Unterminated string");
                    char c = s.charAt(i++);
                    if (c == quote) return b.toString();
                    if (c == '\n') throw new IllegalArgumentException("Newline in string");
                    if (quote == '\'' || c != '\\') { b.append(c); continue; }
                    if (eof()) throw new IllegalArgumentException("Bad escape");
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n' -> b.append('\n');
                        case 't' -> b.append('\t');
                        case 'r' -> b.append('\r');
                        case 'b' -> b.append('\b');
                        case 'f' -> b.append('\f');
                        case '"' -> b.append('"');
                        case '\\' -> b.append('\\');
                        case 'u' -> { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                        case 'U' -> { b.appendCodePoint(Integer.parseInt(s.substring(i, i + 8), 16)); i += 8; }
                        default -> throw new IllegalArgumentException("Bad escape \\" + e);
                    }
                }
            }
        }
    }
}
