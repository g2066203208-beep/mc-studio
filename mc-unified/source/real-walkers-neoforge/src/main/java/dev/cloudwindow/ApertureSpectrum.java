package dev.cloudwindow;

/** Same time-dependent interference, diffraction and orbit as the approved web demo. */
final class ApertureSpectrum {
    static int sample(double x, double y, double seconds) {
        double d = Math.max(Math.abs(x), Math.abs(y)), r = Math.hypot(x, y), a = Math.atan2(y, x);
        double t = (seconds % (Math.PI * 100.0)) * .8;
        double rim = Math.exp(-Math.max(0, 1 - d) * 23);
        double beat = Math.sin(17 * r - 2.4 * t + 4 * Math.sin(6 * a + .5 * t));
        double diffraction = Math.pow(.5 + .5 * beat, 16) * Math.exp(-Math.max(0, 1 - d) * 9);
        double parametric = r - (.73 + .064 * Math.cos(11 * a - t) + .035 * Math.sin(19 * a + 1.3 * t));
        double orbit = Math.exp(-190 * Math.abs(parametric));
        double wave = (Math.sin(16 * x + 1.4 * t) + Math.sin(17 * y - 1.2 * t) + Math.sin(15 * (x + y) + t)) / 3;
        double caustic = Math.pow(Math.max(0, wave), 9) * Math.exp(-Math.max(0, 1 - d) * 6);
        double grating = Math.pow(.5 + .5 * Math.cos(11 * a + 8 * r - 2 * t), 28) * .5;
        double phase = 2.8 * d + 1.5 * a + .9 * t + beat * .45;
        return (channel(Math.min(.86, rim * .62 + diffraction * .38 + orbit * .23 + caustic * .33)) << 24)
             | (channel(rgb(phase, .44, 1., grating)) << 16)
             | (channel(rgb(phase - 2.094, .83, .85, grating)) << 8)
             | channel(rgb(phase - 4.189, 1., .55, grating));
    }

    private static double rgb(double phase,double base,double glint,double grating) {
        return .26 * base + .74 * (.48 + .52 * Math.cos(phase)) + glint * grating * .73;
    }
    private static int channel(double value) {return (int)Math.round(Math.max(0, Math.min(1, value)) * 255);}
    private ApertureSpectrum() {}
}
