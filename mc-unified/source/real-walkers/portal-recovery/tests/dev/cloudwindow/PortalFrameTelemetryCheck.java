package dev.cloudwindow;
public final class PortalFrameTelemetryCheck {
 public static void main(String... args){
  long[] samples={40000,17000,30000,450000,2000};
  if(PortalFrameTelemetry.quantileUs(samples,4,.5)!=30||
     PortalFrameTelemetry.quantileUs(samples,4,.95)!=450||
     PortalFrameTelemetry.quantileUs(samples,0,.99)!=-1)
   throw new AssertionError("unexpected per-frame quantile");
  System.out.println("PortalFrameTelemetryCheck: measured frame count, tails and missing samples handled.");
 }
}
