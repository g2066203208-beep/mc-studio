package dev.realwalkers;
/** Preserve ordinary player vertices only in the invisible Real Camera binding probe. */
public final class RobotCameraCapture {
    public static final ThreadLocal<Boolean> PROBE=ThreadLocal.withInitial(()->false);
    private RobotCameraCapture(){}
}
