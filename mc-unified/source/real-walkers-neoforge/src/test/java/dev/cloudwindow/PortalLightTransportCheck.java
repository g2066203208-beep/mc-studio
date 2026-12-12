package dev.cloudwindow;

import static dev.cloudwindow.PortalLightTransport.V;

final class PortalLightTransportCheck {
    public static void main(String[] args) {
        V center = new V(0, 4, 0), x = new V(1, 0, 0), z = new V(0, 0, 1), up = new V(0, 1, 0);
        var receive = new V(0, 0, 0);
        var light = new PortalLightTransport(center, x, z, up, 1, 1, 12, .25);
        var clear = (PortalLightTransport.Occlusion) (a, b) -> false;
        check(light.irradiance(true, receive, up, (a,b) -> { check(b.sub(center).dot(b.sub(center)) < 1e-10); return false; }) == 1);
        check(light.irradiance(false, receive, up, clear) == 0);
        check(light.irradiance(true, receive, up, (a,b) -> true) == 0);
        check(light.irradiance(true, new V(1.01,0,0), up, clear) == 0);
        check(light.irradiance(true, new V(0,5,0), up, clear) == 0);
        check(light.irradiance(true, new V(0,-9,0), up, clear) == 0);
        check(light.irradiance(true, receive, up.scale(-1), clear) == 0);
        double edge = light.irradiance(true, new V(.875,0,0), up, clear);
        check(Math.abs(edge - .5) < 1e-9);
        var angled = new PortalLightTransport(center, x, z, new V(1,1,0), 1, 1, 12, .25);
        check(angled.irradiance(true, receive, up, clear) == 0);
        check(angled.irradiance(true, new V(-4,0,0), up, clear) > .70);
        var upright = new PortalLightTransport(new V(0,0,0), up, z, x.scale(-1), 1, 1, 12, .25);
        check(upright.irradiance(true, new V(4,0,0), x.scale(-1), clear) == 1);
    }
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
}
