package io.github.edxx11.rbi.util;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Reads the width and height of PNG and JPEG files from their headers, without decoding the picture. */
public final class ImageSize {

    private ImageSize() {
    }

    public record Size(int width, int height) {
        public boolean powerOfTwo() {
            return width > 0 && height > 0 && (width & (width - 1)) == 0 && (height & (height - 1)) == 0;
        }

        @Override
        public String toString() {
            return width + "x" + height;
        }
    }

    public static Optional<Size> of(Path file) {
        try (InputStream raw = Files.newInputStream(file)) {
            return of(raw);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    public static Optional<Size> of(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        try {
            int a = in.readUnsignedByte();
            int b = in.readUnsignedByte();
            if (a == 0x89 && b == 'P') {
                byte[] rest = new byte[6];
                in.readFully(rest); // "NG\r\n\x1a\n"
                in.readInt(); // IHDR length
                if (in.readInt() != 0x49484452) return Optional.empty(); // "IHDR"
                return Optional.of(new Size(in.readInt(), in.readInt()));
            }
            if (a == 0xFF && b == 0xD8) {
                while (true) {
                    int marker = in.readUnsignedByte();
                    while (marker != 0xFF) marker = in.readUnsignedByte();
                    int type = in.readUnsignedByte();
                    while (type == 0xFF) type = in.readUnsignedByte();
                    if (type == 0xD8 || type == 0x01 || (type >= 0xD0 && type <= 0xD7)) continue;
                    int len = in.readUnsignedShort();
                    boolean sof = type >= 0xC0 && type <= 0xCF && type != 0xC4 && type != 0xC8 && type != 0xCC;
                    if (sof) {
                        in.readUnsignedByte(); // precision
                        int h = in.readUnsignedShort();
                        int w = in.readUnsignedShort();
                        return Optional.of(new Size(w, h));
                    }
                    if (len < 2) return Optional.empty();
                    in.skipNBytes(len - 2);
                }
            }
            return Optional.empty();
        } catch (EOFException e) {
            return Optional.empty();
        }
    }
}
