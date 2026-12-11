package dev.cloudwindow;

final class RenderHandoffLease {
   static final long STARTUP_CAP_NS = 8000000000L;
   static final long DRAW_CAP_NS = 1100000000L;
   private final long armedAt;
   private long firstArrivalFrame;
   private boolean started;
   private boolean destinationSubmittedThisFrame;

   RenderHandoffLease(long var1) {
      this.armedAt = var1;
   }

   void beginFrame() {
      this.destinationSubmittedThisFrame = false;
   }

   void arrivedFrame(long var1) {
      if (!this.started) {
         this.firstArrivalFrame = var1;
         this.started = true;
      }
   }

   void submittedDestinationLayers(int var1) {
      if (this.started && var1 > 0) {
         this.destinationSubmittedThisFrame = true;
      }
   }

   boolean hasDestinationFrame() {
      return this.destinationSubmittedThisFrame;
   }

   boolean expired(long var1) {
      return this.started ? var1 - this.firstArrivalFrame >= 1100000000L : var1 - this.armedAt >= 8000000000L;
   }
}
