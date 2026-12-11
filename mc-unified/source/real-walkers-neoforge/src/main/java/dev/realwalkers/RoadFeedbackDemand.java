package dev.realwalkers;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

final class RoadFeedbackDemand {
   static final int LIMIT = 16;
   static final int THRESHOLD = 3;
   static final long WINDOW = 1200L;
   private final LinkedHashMap<Integer, Long> requests = new LinkedHashMap<>();

   boolean prune(long var1) {
      boolean var3 = false;
      Iterator var4 = this.requests.entrySet().iterator();

      while (var4.hasNext()) {
         long var5 = (Long)((Entry)var4.next()).getValue();
         if (var5 < 0L || var5 > var1 || var1 - var5 >= 1200L) {
            var4.remove();
            var3 = true;
         }
      }

      return var3;
   }

   boolean add(int var1, long var2) {
      if (var1 > 0 && var2 >= 0L) {
         Long var4 = this.requests.remove(Integer.valueOf(var1));
         if (var4 == null && this.requests.size() >= 16) {
            Entry var5 = this.requests.entrySet().stream().min(Entry.<Integer, Long>comparingByValue().thenComparingInt(Entry::getKey)).orElseThrow();
            this.requests.remove(var5.getKey());
         }

         this.requests.put(Integer.valueOf(var1), Long.valueOf(var4 == null ? var2 : Math.max(var4, var2)));
         return var4 == null;
      } else {
         return false;
      }
   }

   long lastRequest(int var1) {
      return this.requests.getOrDefault(var1, -1L);
   }

   boolean threshold() {
      return this.requests.size() >= 3;
   }

   boolean clear() {
      if (this.requests.isEmpty()) {
         return false;
      } else {
         this.requests.clear();
         return true;
      }
   }

   Map<Integer, Long> entries() {
      return Map.copyOf(this.requests);
   }
}
