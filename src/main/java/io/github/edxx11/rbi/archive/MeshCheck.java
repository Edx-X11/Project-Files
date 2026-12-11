package io.github.edxx11.rbi.archive;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads Wavefront OBJ meshes (the plain-text format most tools export) and reports what matters before they go
 * into a Unity or VRChat world: triangle count, real-world size (OBJ has no units, so a 100x size usually means
 * centimetres were exported as metres), materials, UVs and a few kinds of broken geometry.
 */
public final class MeshCheck {

    /** Files larger than this are listed but not read. */
    public static final long MAX_BYTES = 64L * 1024 * 1024;

    private MeshCheck() {
    }

    /** One mesh and what's worth knowing about it. */
    public record Mesh(String path, String name, int vertices, int triangles, int faces, double[] min, double[] max,
                       List<String> materials, String materialLibrary, boolean hasUvs, boolean hasNormals,
                       int degenerate, int badIndices, double uvMin, double uvMax, List<String> problems) {

        public double sizeX() { return max[0] - min[0]; }
        public double sizeY() { return max[1] - min[1]; }
        public double sizeZ() { return max[2] - min[2]; }

        public boolean ok() {
            return problems.isEmpty();
        }

        public String size() {
            return String.format(Locale.ROOT, "%.2f x %.2f x %.2f", sizeX(), sizeY(), sizeZ());
        }
    }

    /** Checks every .obj among the entries. Unreadable files are skipped. */
    public static List<Mesh> scan(Collection<ArchiveEntry> entries, Path root) {
        List<Mesh> out = new ArrayList<>();
        for (ArchiveEntry e : entries) {
            if (!e.path().toLowerCase(Locale.ROOT).endsWith(".obj") || e.bytes() > MAX_BYTES) continue;
            try (Reader r = Files.newBufferedReader(root.resolve(e.path()), StandardCharsets.UTF_8)) {
                out.add(read(e.path(), r));
            } catch (IOException | RuntimeException ignored) {
                // not a text OBJ (some tools use .obj for object files): leave it out
            }
        }
        out.sort((a, b) -> a.path().compareTo(b.path()));
        return out;
    }

    public static Mesh read(String path, String text) {
        try {
            return read(path, new StringReader(text));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Mesh read(String path, Reader source) throws IOException {
        List<double[]> verts = new ArrayList<>();
        int uvCount = 0, normalCount = 0, triangles = 0, faces = 0, degenerate = 0, badIndices = 0;
        double uvMin = Double.POSITIVE_INFINITY, uvMax = Double.NEGATIVE_INFINITY;
        String name = null, mtllib = null;
        Set<String> materials = new LinkedHashSet<>();
        boolean faceUsesUv = false, faceUsesNormal = false;
        BufferedReader in = source instanceof BufferedReader b ? b : new BufferedReader(source);
        String line;
        while ((line = in.readLine()) != null) {
            line = line.strip();
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] p = line.split("\\s+");
            switch (p[0]) {
                case "v" -> verts.add(new double[]{num(p, 1), num(p, 2), num(p, 3)});
                case "vt" -> {
                    uvCount++;
                    for (int i = 1; i <= 2 && i < p.length; i++) {
                        double u = num(p, i);
                        uvMin = Math.min(uvMin, u);
                        uvMax = Math.max(uvMax, u);
                    }
                }
                case "vn" -> normalCount++;
                case "o", "g" -> { if (name == null && p.length > 1) name = line.substring(2).strip(); }
                case "usemtl" -> { if (p.length > 1) materials.add(line.substring(7).strip()); }
                case "mtllib" -> { if (p.length > 1) mtllib = line.substring(7).strip(); }
                case "f" -> {
                    faces++;
                    int n = p.length - 1;
                    if (n < 3) { badIndices++; continue; }
                    triangles += n - 2;
                    int[] idx = new int[n];
                    for (int i = 0; i < n; i++) {
                        String[] parts = p[i + 1].split("/", -1);
                        idx[i] = index(parts[0], verts.size());
                        if (idx[i] < 0) badIndices++;
                        if (parts.length > 1 && !parts[1].isEmpty()) faceUsesUv = true;
                        if (parts.length > 2 && !parts[2].isEmpty()) faceUsesNormal = true;
                    }
                    for (int i = 1; i + 1 < n; i++) {
                        if (idx[0] < 0 || idx[i] < 0 || idx[i + 1] < 0) continue;
                        if (zeroArea(verts.get(idx[0]), verts.get(idx[i]), verts.get(idx[i + 1]))) degenerate++;
                    }
                }
                default -> { }
            }
        }
        double[] min = {0, 0, 0}, max = {0, 0, 0};
        if (!verts.isEmpty()) {
            min = verts.get(0).clone();
            max = verts.get(0).clone();
            for (double[] v : verts) for (int k = 0; k < 3; k++) { min[k] = Math.min(min[k], v[k]); max[k] = Math.max(max[k], v[k]); }
        }
        boolean hasUvs = uvCount > 0 && faceUsesUv;
        boolean hasNormals = normalCount > 0 && faceUsesNormal;
        if (uvCount == 0) { uvMin = 0; uvMax = 0; }

        List<String> problems = new ArrayList<>();
        double biggest = Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2]));
        if (verts.isEmpty() || triangles == 0) problems.add("no geometry");
        if (biggest > 200) problems.add(String.format(Locale.ROOT, "%.0f units across: if this is a prop it was probably exported in centimetres (scale 0.01 in Unity's import settings)", biggest));
        if (biggest > 0 && biggest < 0.005) problems.add("smaller than 5 mm: probably exported in the wrong unit");
        if (badIndices > 0) problems.add(badIndices + " face(s) point at vertices that don't exist, or have fewer than 3 corners");
        if (degenerate > 0 && triangles > 0 && degenerate * 10 >= triangles) {
            problems.add(degenerate + " of " + triangles + " triangles have no area (repeated corners): Unity drops them, "
                    + "but they can break lightmap UV generation");
        }
        if (!hasUvs && triangles > 0) problems.add("no UVs: textures can't map onto it and Unity can't generate lightmap UVs properly");
        if (hasUvs && (uvMin < -0.001 || uvMax > 1.001)) {
            problems.add(String.format(Locale.ROOT, "UVs run from %.2f to %.2f: fine for tiling, but the texture repeats, and an atlas would bleed", uvMin, uvMax));
        }
        if (materials.size() > 4) problems.add(materials.size() + " materials: each is a separate draw call in VRChat");
        if (name == null) name = Path.of(path).getFileName().toString().replaceFirst("(?i)\\.obj$", "");
        return new Mesh(path, name, verts.size(), triangles, faces, min, max, List.copyOf(materials), mtllib,
                hasUvs, hasNormals, degenerate, badIndices, uvMin, uvMax, List.copyOf(problems));
    }

    private static double num(String[] p, int i) {
        if (i >= p.length) return 0;
        try {
            return Double.parseDouble(p[i]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** OBJ indices are 1-based; negative ones count back from the latest vertex. Returns -1 when out of range. */
    private static int index(String s, int count) {
        try {
            int i = Integer.parseInt(s);
            int k = i > 0 ? i - 1 : count + i;
            return k >= 0 && k < count ? k : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean zeroArea(double[] a, double[] b, double[] c) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        double cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
        return cx * cx + cy * cy + cz * cz < 1e-18;
    }
}
