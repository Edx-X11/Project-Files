package io.github.edxx11.rbi.util;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Reads (and, for tests and tools, writes) Minecraft's NBT format, as used by {@code level.dat} and the files in
 * a world's {@code data} folder. Gzip, zlib and uncompressed files are all accepted.
 *
 * <p>Values come back as plain Java: {@code Byte}, {@code Short}, {@code Integer}, {@code Long},
 * {@code Float}, {@code Double}, {@code String}, {@code byte[]}, {@code int[]}, {@code long[]},
 * {@code List<Object>} and {@code Map<String, Object>} (in file order). Damaged or hostile files are refused
 * with a clear error instead of using unbounded memory.
 */
public final class Nbt {

    /** Largest uncompressed file accepted (level.dat is a few KB; this leaves lots of room). */
    public static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final int MAX_DEPTH = 512;

    private Nbt() {
    }

    /** Thrown for data that isn't valid NBT. */
    public static final class NbtException extends IOException {
        private static final long serialVersionUID = 1L;

        public NbtException(String message) {
            super(message);
        }
    }

    /** A named root tag. */
    public record Root(String name, Map<String, Object> value) {
    }

    /** Reads a whole NBT file, detecting gzip or zlib compression. */
    public static Root read(InputStream raw) throws IOException {
        BufferedInputStream in = new BufferedInputStream(raw);
        in.mark(2);
        int b1 = in.read();
        int b2 = in.read();
        in.reset();
        InputStream body;
        if (b1 == 0x1f && b2 == 0x8b) {
            body = new GZIPInputStream(in);
        } else if (b1 == 0x78 && (b2 == 0x01 || b2 == 0x5e || b2 == 0x9c || b2 == 0xda)) {
            body = new InflaterInputStream(in);
        } else {
            body = in;
        }
        byte[] data = readAll(body);
        DataInputStream d = new DataInputStream(new java.io.ByteArrayInputStream(data));
        try {
            int type = d.readUnsignedByte();
            if (type != 10) throw new NbtException("The file doesn't start with a compound tag (type " + type + ").");
            String name = d.readUTF();
            @SuppressWarnings("unchecked")
            Map<String, Object> root = (Map<String, Object>) payload(d, 10, 0, data.length);
            return new Root(name, root);
        } catch (EOFException e) {
            throw new NbtException("The file ends too early: it may be damaged.");
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_BYTES) throw new NbtException("The file is larger than " + (MAX_BYTES >> 20) + " MB uncompressed.");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static int length(DataInputStream d, int perItem, int limit) throws IOException {
        int n = d.readInt();
        if (n < 0 || (long) n * perItem > limit) throw new NbtException("A list says it holds " + n + " items, which can't be right.");
        return n;
    }

    private static Object payload(DataInputStream d, int type, int depth, int limit) throws IOException {
        if (depth > MAX_DEPTH) throw new NbtException("Tags are nested too deeply.");
        return switch (type) {
            case 1 -> d.readByte();
            case 2 -> d.readShort();
            case 3 -> d.readInt();
            case 4 -> d.readLong();
            case 5 -> d.readFloat();
            case 6 -> d.readDouble();
            case 7 -> {
                byte[] a = new byte[length(d, 1, limit)];
                d.readFully(a);
                yield a;
            }
            case 8 -> d.readUTF();
            case 9 -> {
                int et = d.readUnsignedByte();
                int n = length(d, 1, limit);
                if (n > 0 && (et < 1 || et > 12)) throw new NbtException("Unknown list item type " + et + ".");
                List<Object> list = new ArrayList<>(Math.min(n, 1024));
                for (int i = 0; i < n; i++) list.add(payload(d, et, depth + 1, limit));
                yield list;
            }
            case 10 -> {
                Map<String, Object> m = new LinkedHashMap<>();
                while (true) {
                    int t = d.readUnsignedByte();
                    if (t == 0) break;
                    if (t > 12) throw new NbtException("Unknown tag type " + t + ".");
                    String key = d.readUTF();
                    m.put(key, payload(d, t, depth + 1, limit));
                }
                yield m;
            }
            case 11 -> {
                int[] a = new int[length(d, 4, limit)];
                for (int i = 0; i < a.length; i++) a[i] = d.readInt();
                yield a;
            }
            case 12 -> {
                long[] a = new long[length(d, 8, limit)];
                for (int i = 0; i < a.length; i++) a[i] = d.readLong();
                yield a;
            }
            default -> throw new NbtException("Unknown tag type " + type + ".");
        };
    }

    // ------------------------------------------------------------------ finding values

    /** Follows a path of compound keys, such as {@code Data / WorldGenSettings / seed}. */
    public static Optional<Object> at(Map<String, Object> root, String... path) {
        Object cur = root;
        for (String key : path) {
            if (!(cur instanceof Map<?, ?> m) || !m.containsKey(key)) return Optional.empty();
            cur = m.get(key);
        }
        return Optional.ofNullable(cur);
    }

    /** The first value stored under {@code key} anywhere in the tree (depth-first, in file order). */
    public static Optional<Object> find(Object tree, String key) {
        if (tree instanceof Map<?, ?> m) {
            if (m.containsKey(key)) return Optional.ofNullable(m.get(key));
            for (Object v : m.values()) {
                Optional<Object> f = find(v, key);
                if (f.isPresent()) return f;
            }
        } else if (tree instanceof List<?> l) {
            for (Object v : l) {
                Optional<Object> f = find(v, key);
                if (f.isPresent()) return f;
            }
        }
        return Optional.empty();
    }

    // ------------------------------------------------------------------ writing (gzip)

    /** Writes a gzip-compressed NBT file. Supports the same types {@link #read} returns. */
    public static void write(OutputStream raw, String rootName, Map<String, ?> root) throws IOException {
        try (DataOutputStream d = new DataOutputStream(new GZIPOutputStream(raw))) {
            d.writeByte(10);
            d.writeUTF(rootName);
            writePayload(d, root);
        }
    }

    private static int typeOf(Object v) {
        return switch (v) {
            case Byte b -> 1;
            case Boolean b -> 1;
            case Short s -> 2;
            case Integer i -> 3;
            case Long l -> 4;
            case Float f -> 5;
            case Double x -> 6;
            case byte[] a -> 7;
            case String s -> 8;
            case List<?> l -> 9;
            case Map<?, ?> m -> 10;
            case int[] a -> 11;
            case long[] a -> 12;
            default -> throw new IllegalArgumentException("Can't write " + v.getClass().getSimpleName() + " as NBT");
        };
    }

    private static void writePayload(DataOutputStream d, Object v) throws IOException {
        switch (v) {
            case Byte b -> d.writeByte(b);
            case Boolean b -> d.writeByte(b ? 1 : 0);
            case Short s -> d.writeShort(s);
            case Integer i -> d.writeInt(i);
            case Long l -> d.writeLong(l);
            case Float f -> d.writeFloat(f);
            case Double x -> d.writeDouble(x);
            case byte[] a -> {
                d.writeInt(a.length);
                d.write(a);
            }
            case String s -> d.writeUTF(s);
            case List<?> l -> {
                d.writeByte(l.isEmpty() ? 0 : typeOf(l.getFirst()));
                d.writeInt(l.size());
                for (Object o : l) writePayload(d, o);
            }
            case Map<?, ?> m -> {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    d.writeByte(typeOf(e.getValue()));
                    d.writeUTF(String.valueOf(e.getKey()));
                    writePayload(d, e.getValue());
                }
                d.writeByte(0);
            }
            case int[] a -> {
                d.writeInt(a.length);
                for (int x : a) d.writeInt(x);
            }
            case long[] a -> {
                d.writeInt(a.length);
                for (long x : a) d.writeLong(x);
            }
            default -> throw new IllegalArgumentException("Can't write " + v.getClass().getSimpleName() + " as NBT");
        }
    }

    static String utf8(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
