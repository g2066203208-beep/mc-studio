package dev.reme.mcstudio.physics.activeplayer;

import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Experimental Sable joint-motor backend. Operates only on a caller-owned
 * isolated visual rig. No player launch, teleport, seat, input interception,
 * collision change or world spawning is performed here.
 *
 * Main-branch upstream API reference (version-specific runtime verification
 * still required): Leo-T22/sable-player-ragdoll RagdollAssemblyHelper.joints,
 * ryanhcode/sable PhysicsConstraintHandle.setMotor.
 *
 * All methods must be called on the rig's owning physics thread.
 */
public final class SableActiveMotorBridge implements AutoCloseable {
    public enum Part { HEAD, LEFT_ARM, RIGHT_ARM, LEFT_LEG, RIGHT_LEG }

    /** Radians in the Sable constraint frame, relative to the rig's rest target.
     * These are NOT raw Minecraft ModelPart Euler angles. */
    public record Angles(double x, double y, double z) {
        public Angles {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
                throw new IllegalArgumentException("Non-finite pose");
            if (Math.abs(x) > Math.PI || Math.abs(y) > Math.PI || Math.abs(z) > Math.PI)
                throw new IllegalArgumentException("Pose outside principal angle range");
        }
    }

    public record Muscle(double stiffness, double damping, double maxForce) {
        public Muscle {
            if (!Double.isFinite(stiffness) || !Double.isFinite(damping)
                || !Double.isFinite(maxForce) || stiffness < 0 || damping < 0
                || maxForce <= 0 || stiffness > 200 || damping > 80 || maxForce > 500)
                throw new IllegalArgumentException("Unsafe experimental motor settings");
        }
    }

    private record Joint(Object handle, double x, double y, double z,
                         double stiffness, double damping) {}
    private final EnumMap<Part, Joint> joints;
    private final Method valid, motor;
    private final Object[] axes;
    private boolean closed;

    private SableActiveMotorBridge(EnumMap<Part, Joint> joints, Method valid,
                                   Method motor, Object[] axes) {
        this.joints = joints;
        this.valid = valid;
        this.motor = motor;
        this.axes = axes;
    }

    /**
     * Resolve the actual five native Sable constraints of an existing rig.
     * Never create a stock player ragdoll or hide the player on failure.
     * Caller must guarantee ownership, isolation and lifecycle of root.
     */
    public static Optional<SableActiveMotorBridge> bind(UUID root) {
        if (root == null) return Optional.empty();
        try {
            ClassLoader loader = SableActiveMotorBridge.class.getClassLoader();
            Class<?> assembly = Class.forName(
                "dev.leo.sableplayerragdoll.physics.RagdollAssemblyHelper", false, loader);
            Class<?> handle = Class.forName(
                "dev.ryanhcode.sable.api.physics.constraint.PhysicsConstraintHandle", false, loader);
            Class<?> axis = Class.forName(
                "dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis", false, loader);
            Class<?> vec = Class.forName("org.joml.Vector3dc", false, loader);
            Method getJoints = assembly.getMethod("joints", UUID.class);
            Method valid = handle.getMethod("isValid");
            Method motor = handle.getMethod("setMotor", axis, double.class, double.class,
                                          double.class, boolean.class, double.class);
            Object[] axes = {constant(axis, "ANGULAR_X"), constant(axis, "ANGULAR_Y"),
                             constant(axis, "ANGULAR_Z")};
            Object raw = getJoints.invoke(null, root);
            if (!(raw instanceof Map<?, ?> map)) return Optional.empty();
            EnumMap<Part, Joint> result = new EnumMap<>(Part.class);
            for (var entry : map.entrySet()) {
                if (!(entry.getKey() instanceof Enum<?> key)) continue;
                Part part;
                try { part = Part.valueOf(key.name()); }
                catch (IllegalArgumentException ignored) { continue; }
                Object record = entry.getValue();
                Object h = record.getClass().getMethod("handle").invoke(record);
                if (h == null || !handle.isInstance(h) || !Boolean.TRUE.equals(valid.invoke(h)))
                    return Optional.empty();
                Object rest = record.getClass().getMethod("baseTarget").invoke(record);
                double x = number(vec.getMethod("x").invoke(rest));
                double y = number(vec.getMethod("y").invoke(rest));
                double z = number(vec.getMethod("z").invoke(rest));
                double stiffness = number(record.getClass().getMethod("baseStiffness").invoke(record));
                double damping = number(record.getClass().getMethod("baseDamping").invoke(record));
                result.put(part, new Joint(h, x, y, z, stiffness, damping));
            }
            if (result.size() != Part.values().length) return Optional.empty();
            return Optional.of(new SableActiveMotorBridge(result, valid, motor, axes));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    private static Object constant(Class<?> type, String name) {
        for (Object o : type.getEnumConstants())
            if (((Enum<?>) o).name().equals(name)) return o;
        throw new IllegalArgumentException("Missing Sable axis " + name);
    }
    private static double number(Object value) {
        double d = ((Number) value).doubleValue();
        if (!Double.isFinite(d)) throw new IllegalArgumentException("Invalid native value");
        return d;
    }

    /** Drive a complete pose with native bounded position motors. Missing pose
     * or invalid constraints fails closed, with no player-control changes. */
    public boolean drive(Map<Part, Angles> pose, Muscle muscle) {
        if (closed || pose == null || muscle == null) return false;
        EnumMap<Part, Angles> snapshot = new EnumMap<>(Part.class);
        for (Part part : Part.values()) {
            Angles value = pose.get(part);
            if (value == null) { close(); return false; }
            snapshot.put(part, value);
        }
        try {
            for (Joint j : joints.values()) {
                if (!Boolean.TRUE.equals(valid.invoke(j.handle()))) {
                    close();
                    return false;
                }
            }
            for (Part part : Part.values()) {
                Joint j = joints.get(part);
                Angles a = snapshot.get(part);
                set(j, 0, j.x() + a.x(), muscle.stiffness(), muscle.damping(), true, muscle.maxForce());
                set(j, 1, j.y() + a.y(), muscle.stiffness(), muscle.damping(), true, muscle.maxForce());
                set(j, 2, j.z() + a.z(), muscle.stiffness(), muscle.damping(), true, muscle.maxForce());
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            close();
            return false;
        }
    }

    private void set(Joint joint, int axis, double angle, double stiffness,
                     double damping, boolean bounded, double cap)
            throws ReflectiveOperationException {
        motor.invoke(joint.handle(), axes[axis], angle, stiffness, damping, bounded, cap);
    }

    /** Restore upstream rest motors before rig disposal. No world entities or
     * players are modified. Best-effort if native rig was already destroyed. */
    @Override public void close() {
        if (closed) return;
        closed = true;
        for (Joint j : joints.values()) {
            try {
                if (!Boolean.TRUE.equals(valid.invoke(j.handle()))) continue;
                set(j, 0, j.x(), j.stiffness(), j.damping(), false, 0);
                set(j, 1, j.y(), j.stiffness(), j.damping(), false, 0);
                set(j, 2, j.z(), j.stiffness(), j.damping(), false, 0);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // Owner must dispose the failed visual rig and keep vanilla rendering.
            }
        }
    }
}
