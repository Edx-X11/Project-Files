package io.github.edxx11.rbi.farm;

import java.util.List;

/**
 * A circle in block coordinates, with the smallest-enclosing-circle calculation used to judge whether
 * several structures can be reached from one AFK spot.
 */
public record Circle(double x, double z, double radius) {

    private static final double EPS = 1e-7;

    public boolean contains(double px, double pz) {
        return Math.hypot(px - x, pz - z) <= radius + EPS;
    }

    /** The smallest circle around all points (brute force; meant for a handful of points). */
    public static Circle enclosing(List<double[]> points) {
        if (points.isEmpty()) {
            throw new IllegalArgumentException("No points");
        }
        if (points.size() == 1) {
            return new Circle(points.getFirst()[0], points.getFirst()[1], 0);
        }
        Circle best = null;
        int n = points.size();
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                best = smaller(best, fromTwo(points.get(i), points.get(j)), points);
                for (int k = j + 1; k < n; k++) {
                    Circle c = fromThree(points.get(i), points.get(j), points.get(k));
                    if (c != null) {
                        best = smaller(best, c, points);
                    }
                }
            }
        }
        return best;
    }

    private static Circle smaller(Circle best, Circle candidate, List<double[]> points) {
        for (double[] p : points) {
            if (!candidate.contains(p[0], p[1])) {
                return best;
            }
        }
        return best == null || candidate.radius < best.radius ? candidate : best;
    }

    static Circle fromTwo(double[] a, double[] b) {
        double cx = (a[0] + b[0]) / 2;
        double cz = (a[1] + b[1]) / 2;
        return new Circle(cx, cz, Math.hypot(a[0] - cx, a[1] - cz));
    }

    /** Circle through three points, or null if they are in a line. */
    static Circle fromThree(double[] a, double[] b, double[] c) {
        double d = 2 * (a[0] * (b[1] - c[1]) + b[0] * (c[1] - a[1]) + c[0] * (a[1] - b[1]));
        if (Math.abs(d) < EPS) {
            return null;
        }
        double a2 = a[0] * a[0] + a[1] * a[1];
        double b2 = b[0] * b[0] + b[1] * b[1];
        double c2 = c[0] * c[0] + c[1] * c[1];
        double ux = (a2 * (b[1] - c[1]) + b2 * (c[1] - a[1]) + c2 * (a[1] - b[1])) / d;
        double uz = (a2 * (c[0] - b[0]) + b2 * (a[0] - c[0]) + c2 * (b[0] - a[0])) / d;
        return new Circle(ux, uz, Math.hypot(a[0] - ux, a[1] - uz));
    }
}
