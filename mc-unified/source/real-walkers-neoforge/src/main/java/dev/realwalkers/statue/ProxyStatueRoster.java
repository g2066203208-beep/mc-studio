package dev.realwalkers.statue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** The save's explicit assignment roster; never infer a proxy or place a statue on guessed coordinates. */
public final class ProxyStatueRoster {
    public record Seat(String faction, UUID proxy, String name, int x, int y, int z, int yaw, boolean slim) {
        public UUID statueId() {
            return UUID.nameUUIDFromBytes(("godone/divine_proxy_statue/" + faction + "/" + proxy)
                .getBytes(StandardCharsets.UTF_8));
        }
        public double radius() { return 8; }
    }

    public static List<Seat> decode(List<String> lines) {
        var seats = new ArrayList<Seat>();
        var ids = new HashSet<UUID>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] c = line.split("\t", -1);
            if (c.length != 8 || seats.size() == 128 || !c[0].matches("[a-z][a-z0-9_-]{0,40}")
                || !c[1].matches("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
                || !c[2].matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException("Invalid statue assignment");
            var seat = new Seat(c[0], UUID.fromString(c[1]), c[2], Integer.parseInt(c[3]), Integer.parseInt(c[4]),
                Integer.parseInt(c[5]), Integer.parseInt(c[6]), parseArms(c[7]));
            if (Math.abs((long)seat.x()) > 29_999_980 || Math.abs((long)seat.z()) > 29_999_980
                || Math.abs((long)seat.y()) > 8192 || seat.yaw() % 90 != 0 || seat.yaw() < 0 || seat.yaw() >= 360
                || !ids.add(seat.statueId())) {
                throw new IllegalArgumentException("Duplicate proxy or out-of-range statue assignment");
            }
            for (Seat old : seats) {
                if (Math.abs((long)seat.x() - old.x()) > seat.radius() + old.radius() + 1
                    || Math.abs((long)seat.z() - old.z()) > seat.radius() + old.radius() + 1
                    || seat.y() >= old.y() + GodBoneBlueprint.HEIGHT || old.y() >= seat.y() + GodBoneBlueprint.HEIGHT) continue;
                throw new IllegalArgumentException("Overlapping statue pedestals");
            }
            seats.add(seat);
        }
        return List.copyOf(seats);
    }

    private static boolean parseArms(String arms) {
        return switch (arms) {
            case "wide" -> false;
            case "slim" -> true;
            default -> throw new IllegalArgumentException("Expected wide or slim proxy model");
        };
    }

    private ProxyStatueRoster() {}
}
