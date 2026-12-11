package dev.cloudwindow;

import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.Opening;
import dev.cloudwindow.WindowGeometry.V;

/** Face identity and the ray/segment contract used by the existing X0 aperture. */
final class PairedFaces {
    static final int ALL = (1 << Face.values().length) - 1;
    static final double HALF = 2.0;
    private static final double EPSILON = 1.0e-7;

    static Face opposite(Face face) {
        // The ordering isn't part of the pairing contract.
        return switch (face) {
            case EAST -> Face.WEST; case WEST -> Face.EAST;
            case UP -> Face.DOWN; case DOWN -> Face.UP;
            case SOUTH -> Face.NORTH; case NORTH -> Face.SOUTH;
        };
    }

    static int bit(Face face) { return 1 << face.ordinal(); }
    static Opening opening(V center, Face face) {
        return new Opening(center.add(face.n.mul(HALF)), face, HALF * 2, HALF * 2);
    }

    /** Translate matching points on the source and opposite destination planes. */
    static V translation(V source, V destination, Face face) {
        return opening(destination, opposite(face)).origin().sub(opening(source, face).origin());
    }

    /** Block on the visible side of the target seam, not in front of the virtual camera. */
    static V targetBlockSample(Opening source, V translation, double u, double v) {
        return source.from(u,v,-.01).add(translation);
    }

    record Pair(int main, int nether) {
        Pair { if (((main | nether) & ~ALL) != 0) throw new IllegalArgumentException("Invalid face mask"); }
        int mask(boolean onNether) { return onNether ? nether : main; }
        Pair open(boolean onNether, Face face) {
            int here = bit(face), there = bit(opposite(face));
            return onNether ? new Pair(main | there, nether | here) : new Pair(main | here, nether | there);
        }
    }

    record Hit(Face face, double time, V position) {}

    static Hit enter(V center, V from, V delta, double limit, int mask) {
        Hit best = null;
        for (Face face : Face.values()) {
            if ((mask & bit(face)) == 0) continue;
            var pane = opening(center, face);
            double approach = delta.dot(face.n), depth = pane.depth(from);
            if (approach >= -EPSILON || depth < -EPSILON) continue;
            double t = Math.max(0, -depth / approach);
            if (t > limit || best != null && t >= best.time) continue;
            var point = from.add(delta.mul(t));
            if (pane.contains(point)) best = new Hit(face, t, point);
        }
        return best;
    }

    private PairedFaces() {}
}
