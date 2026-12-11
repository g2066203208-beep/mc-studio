package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;

public final class WindowGeometry {
   public static WindowGeometry.V transferVector(WindowGeometry.V var0, WindowGeometry.Opening var1, WindowGeometry.Opening var2) {
      return var2.face.u().mul(-var0.dot(var1.face.u())).add(var2.face.v().mul(var0.dot(var1.face.v()))).add(var2.face.n.mul(-var0.dot(var1.face.n)));
   }

   public static WindowGeometry.V transfer(WindowGeometry.V var0, WindowGeometry.Opening var1, WindowGeometry.Opening var2) {
      return var2.origin.add(transferVector(var0.sub(var1.origin), var1, var2));
   }

   public static List<WindowGeometry.V> clipToWindow(List<WindowGeometry.V> var0, WindowGeometry.V var1, WindowGeometry.Opening var2) {
      return clipToWindow(var0, planes(var1, var2));
   }

   static List<WindowGeometry.Plane> planes(WindowGeometry.V var0, WindowGeometry.Opening var1) {
      if (var1.depth(var0) <= 1.0E-5) {
         return List.of();
      } else {
         List var2 = var1.corners();
         WindowGeometry.V var3 = var1.origin;
         ArrayList var4 = new ArrayList(5);
         var4.add(new WindowGeometry.Plane(var3, var1.face.n.mul(-1.0)));

         for (int var5 = 0; var5 < 4; var5++) {
            WindowGeometry.V var6 = ((WindowGeometry.V)var2.get(var5)).sub(var0);
            WindowGeometry.V var7 = ((WindowGeometry.V)var2.get((var5 + 1) % 4)).sub(var0);
            WindowGeometry.V var8 = var6.cross(var7);
            if (var3.sub(var0).dot(var8) < 0.0) {
               var8 = var8.mul(-1.0);
            }

            var4.add(new WindowGeometry.Plane(var0, var8));
         }

         return var4;
      }
   }

   static List<WindowGeometry.V> clipToWindow(List<WindowGeometry.V> var0, List<WindowGeometry.Plane> var1) {
      if (var1.isEmpty()) {
         return List.of();
      } else {
         List var2 = var0;

         for (WindowGeometry.Plane var4 : var1) {
            var2 = clip(var2, var4);
            if (var2.isEmpty()) {
               break;
            }
         }

         return var2;
      }
   }

   private static List<WindowGeometry.V> clip(List<WindowGeometry.V> var0, WindowGeometry.Plane var1) {
      if (var0.size() < 3) {
         return List.of();
      } else {
         ArrayList<V> var2 = new ArrayList<>(var0.size() + 2);
         WindowGeometry.V var3 = (WindowGeometry.V)var0.getLast();
         double var4 = var1.eval(var3);

         for (WindowGeometry.V var7 : var0) {
            double var8 = var1.eval(var7);
            boolean var10 = var4 >= -1.0E-8;
            boolean var11 = var8 >= -1.0E-8;
            if (var10 != var11) {
               var2.add(var3.add(var7.sub(var3).mul(var4 / (var4 - var8))));
            }

            if (var11) {
               var2.add(var7);
            }

            var3 = var7;
            var4 = var8;
         }

         return var2.size() < 3 ? List.of() : var2;
      }
   }

   private WindowGeometry() {
   }

   public static enum Face {
      EAST(1.0, 0.0, 0.0),
      WEST(-1.0, 0.0, 0.0),
      UP(0.0, 1.0, 0.0),
      DOWN(0.0, -1.0, 0.0),
      SOUTH(0.0, 0.0, 1.0),
      NORTH(0.0, 0.0, -1.0);

      public final WindowGeometry.V n;

      private Face(double nullxx, double nullxxx, double nullxxxx) {
         this.n = new WindowGeometry.V(nullxx, nullxxx, nullxxxx);
      }

      public WindowGeometry.V u() {
         return Math.abs(this.n.y) > 0.5 ? new WindowGeometry.V(1.0, 0.0, 0.0) : new WindowGeometry.V(0.0, 1.0, 0.0).cross(this.n);
      }

      public WindowGeometry.V v() {
         return this.n.cross(this.u());
      }
   }

   public static record Opening(WindowGeometry.V origin, WindowGeometry.Face face, double width, double height) {
      public Opening(WindowGeometry.V origin, WindowGeometry.Face face, double width, double height) {
         if (origin != null && face != null && Double.isFinite(width) && Double.isFinite(height) && !(width <= 0.0) && !(height <= 0.0)) {
            this.origin = origin;
            this.face = face;
            this.width = width;
            this.height = height;
         } else {
            throw new IllegalArgumentException("Invalid portal");
         }
      }

      public double depth(WindowGeometry.V var1) {
         return var1.sub(this.origin).dot(this.face.n);
      }

      public WindowGeometry.V from(double var1, double var3, double var5) {
         return this.origin.add(this.face.u().mul(var1)).add(this.face.v().mul(var3)).add(this.face.n.mul(var5));
      }

      public boolean crossed(WindowGeometry.V var1, WindowGeometry.V var2) {
         double var3 = this.depth(var1);
         double var5 = this.depth(var2);
         return !(var3 <= 1.0E-7) && !(var5 > 0.0) ? this.contains(var1.add(var2.sub(var1).mul(var3 / (var3 - var5)))) : false;
      }

      public boolean contains(WindowGeometry.V var1) {
         WindowGeometry.V var2 = var1.sub(this.origin);
         return Math.abs(var2.dot(this.face.u())) <= this.width / 2.0 + 1.0E-7 && Math.abs(var2.dot(this.face.v())) <= this.height / 2.0 + 1.0E-7;
      }

      List<WindowGeometry.V> corners() {
         return List.of(
            this.from(-this.width / 2.0, -this.height / 2.0, 0.0),
            this.from(this.width / 2.0, -this.height / 2.0, 0.0),
            this.from(this.width / 2.0, this.height / 2.0, 0.0),
            this.from(-this.width / 2.0, this.height / 2.0, 0.0)
         );
      }
   }

   static record Plane(WindowGeometry.V p, WindowGeometry.V n) {
      double eval(WindowGeometry.V var1) {
         return var1.sub(this.p).dot(this.n);
      }
   }

   public static record V(double x, double y, double z) {
      public WindowGeometry.V add(WindowGeometry.V var1) {
         return new WindowGeometry.V(this.x + var1.x, this.y + var1.y, this.z + var1.z);
      }

      public WindowGeometry.V sub(WindowGeometry.V var1) {
         return new WindowGeometry.V(this.x - var1.x, this.y - var1.y, this.z - var1.z);
      }

      public WindowGeometry.V mul(double var1) {
         return new WindowGeometry.V(this.x * var1, this.y * var1, this.z * var1);
      }

      public double dot(WindowGeometry.V var1) {
         return this.x * var1.x + this.y * var1.y + this.z * var1.z;
      }

      public WindowGeometry.V cross(WindowGeometry.V var1) {
         return new WindowGeometry.V(this.y * var1.z - this.z * var1.y, this.z * var1.x - this.x * var1.z, this.x * var1.y - this.y * var1.x);
      }
   }
}
