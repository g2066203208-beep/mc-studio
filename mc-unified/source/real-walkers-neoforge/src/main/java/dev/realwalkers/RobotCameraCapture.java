package dev.realwalkers;

public final class RobotCameraCapture {
   public static final ThreadLocal<Boolean> PROBE = ThreadLocal.withInitial(() -> false);

   private RobotCameraCapture() {
   }
}
