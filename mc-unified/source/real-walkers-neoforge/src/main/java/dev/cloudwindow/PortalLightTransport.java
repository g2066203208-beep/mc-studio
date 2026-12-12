package dev.cloudwindow;

/** Receiver-side direct-light model. The occlusion adapter must query real world geometry. */
final class PortalLightTransport {
    private static final double EPS = 1.0e-6;
    record V(double x, double y, double z) {
        V add(V v) { return new V(x + v.x, y + v.y, z + v.z); }
        V sub(V v) { return new V(x - v.x, y - v.y, z - v.z); }
        V scale(double s) { return new V(x * s, y * s, z * s); }
        double dot(V v) { return x * v.x + y * v.y + z * v.z; }
        V cross(V v) { return new V(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x); }
        V unit() {
            double length = Math.sqrt(dot(this));
            if (!(length > EPS) || !Double.isFinite(length)) throw new IllegalArgumentException("invalid direction");
            return scale(1.0 / length);
        }
        boolean finite() { return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z); }
    }
    @FunctionalInterface interface Occlusion {
        /** Omit endpoint self-hits, but include solid geometry along the receiver-side segment. */
        boolean blocked(V surface, V opening);
    }

    private final V center, u, v, facing, towardSource;
    private final double halfWidth, halfHeight, maxDistance, edgeWidth;

    PortalLightTransport(V center, V u, V v, V towardSource,
                         double halfWidth, double halfHeight, double maxDistance, double edgeWidth) {
        if (!center.finite() || !positive(halfWidth) || !positive(halfHeight) ||
            !positive(maxDistance) || !positive(edgeWidth) || edgeWidth > Math.min(halfWidth, halfHeight)) {
            throw new IllegalArgumentException("invalid aperture bounds");
        }
        this.center = center;
        this.u = u.unit();
        this.v = v.unit();
        if (Math.abs(this.u.dot(this.v)) > EPS) throw new IllegalArgumentException("nonorthogonal aperture axes");
        this.facing = this.u.cross(this.v).unit();
        this.towardSource = towardSource.unit();
        this.halfWidth = halfWidth;
        this.halfHeight = halfHeight;
        this.maxDistance = maxDistance;
        this.edgeWidth = edgeWidth;
    }

    /** Unitless multiplier for diffuse linear RGB radiance, zero outside the opening or shadowed. */
    double irradiance(boolean open, V receiver, V surfaceNormal, Occlusion occlusion) {
        if (!open || !receiver.finite()) return 0;
        V offset = receiver.sub(center);
        double planeSide = offset.dot(facing);
        double approach = towardSource.dot(facing);
        if (planeSide <= EPS || approach >= -EPS) return 0;
        double distance = -planeSide / approach;
        if (distance >= maxDistance) return 0;
        V hit = offset.add(towardSource.scale(distance));
        double edge = Math.min(halfWidth - Math.abs(hit.dot(u)), halfHeight - Math.abs(hit.dot(v)));
        if (edge <= 0) return 0;
        double cosine = Math.max(0, Math.min(1, surfaceNormal.unit().dot(towardSource)));
        if (cosine == 0 || occlusion.blocked(receiver, center.add(hit))) return 0;
        return cosine * smooth(edge / edgeWidth) * smooth((maxDistance - distance) / (maxDistance * 0.25));
    }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static double smooth(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }
}
