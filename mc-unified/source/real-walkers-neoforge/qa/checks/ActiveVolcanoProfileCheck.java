import dev.realwalkers.worldgen.ActiveVolcanoProfile;
import static dev.realwalkers.worldgen.ActiveVolcanoProfile.Zone.*;

public final class ActiveVolcanoProfileCheck {
    public static void main(String[] args) {
        var p = new ActiveVolcanoProfile(1200, -800, 448, 240, 0);
        assert p.at(1200, -800).zone() == CALDERA_LAKE;
        assert p.at(1200 - 110, -800).zone() == RIM;
        assert p.at(1200 - 330, -800).zone() == FOOT;
        assert p.at(1200 - 110, -800).rise() - p.at(1200, -800).rise() >= 75;
        assert p.at(1200 - 448, -800).zone() == OUTSIDE;
        assert p.at(1200 + 448, -800).rise() == 0;
        assert p.at(Integer.MIN_VALUE, -800).zone() == OUTSIDE;

        int last = 240;
        for (int dist = 86; dist < 340; dist++) {
            double angle = 0.17 * Math.sin(4.5 * ((dist / 448.0 - 0.19) / 0.81));
            int x = 1200 + (int) Math.round(dist * Math.cos(angle));
            int z = -800 + (int) Math.round(dist * Math.sin(angle));
            var c = p.at(x, z);
            assert c.zone() == LAVA_CHANNEL : dist + " " + c;
            assert c.rise() <= last + 1 : "outlet must not climb at " + dist + " from " + last + " to " + c.rise();
            last = c.rise();
        }
        for (int dx = -448; dx <= 448; dx++) {
            for (int dz = -448; dz <= 448; dz++) {
                var c = p.at(1200 + dx, -800 + dz);
                assert c.rise() >= 0 && c.rise() <= 240;
                if (dx * dx + dz * dz >= 448 * 448) {
                    assert c.zone() == OUTSIDE && c.rise() == 0;
                }
            }
        }
        System.out.println("Volcano profile: wide crater, bounded rise and 254 downhill outlet samples passed");
    }
}
