package dev.realwalkers;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

final class NightmareMesh {
   static final NightmareMesh WIDE = load("steve");
   static final NightmareMesh SLIM = load("alex");
   final List<NightmareMesh.Batch> skin;
   private final List<List<NightmareMesh.Batch>> shadowsByLod;

   private NightmareMesh(List<NightmareMesh.Batch> var1, List<NightmareMesh.Batch> var2) {
      this.skin = List.copyOf(var1);
      ArrayList var3 = new ArrayList(3);

      for (int var4 = 0; var4 < 3; var4++) {
         ArrayList var5 = new ArrayList(var2.size());

         for (NightmareMesh.Batch var7 : var2) {
            if (visibleAtLod(var7, var4)) {
               var5.add(var7);
            }
         }

         var3.add(List.copyOf(var5));
      }

      this.shadowsByLod = List.copyOf(var3);
   }

   List<NightmareMesh.Batch> shadows(int var1) {
      return this.shadowsByLod.get(var1);
   }

   private static boolean visibleAtLod(NightmareMesh.Batch var0, int var1) {
      return switch (var0.material()) {
         case 2 -> var1 == 0;
         case 3 -> var1 != 2 || var0.hand() == 1 || var0.hand() == 2;
         default -> true;
         case 6 -> var1 < 2 && (var0.link() & 1) != 0 && (var1 == 0 || var0.link() == 1 || var0.link() == 7);
      };
   }

   private static NightmareMesh load(String var0) {
      String var1 = "/assets/realwalkers/models/nightmare/" + var0 + ".rwm";
      InputStream var2 = NightmareMesh.class.getResourceAsStream(var1);
      if (var2 == null) {
         throw new IllegalStateException("Missing exported Blender asset " + var1);
      } else {
         try {
            NightmareMesh var23;
            try (DataInputStream var3 = new DataInputStream(new BufferedInputStream(var2))) {
               if (var3.readInt() != 1381453105) {
                  throw new IOException("Bad model header");
               }

               int var4 = var3.readInt();
               int var5 = 0;
               if (var4 < 1 || var4 > 180) {
                  throw new IOException("Bad batch limit");
               }

               ArrayList var6 = new ArrayList();
               ArrayList var7 = new ArrayList();

               for (int var8 = 0; var8 < var4; var8++) {
                  int var9 = var3.readUnsignedByte();
                  int var10 = var3.readUnsignedByte();
                  int var11 = var3.readUnsignedByte();
                  int var12 = var3.readUnsignedByte();
                  int var13 = var3.readUnsignedByte();
                  int var14 = var3.readUnsignedShort();
                  var5 += var14;
                  if (var9 > 5 || var10 > 6 || var5 > 2600 || var14 == 0 || var13 > 9) {
                     throw new IOException("Model over budget");
                  }

                  float[] var15 = new float[var14 * 23];

                  for (byte var16 = 0; var16 < var15.length; var16 += 23) {
                     for (int var17 = 0; var17 < 3; var17++) {
                        var15[var16 + var17] = (float)var3.readByte() / 127.0F;
                     }

                     for (int var25 = 0; var25 < 4; var25++) {
                        int var18 = var16 + 3 + var25 * 5;

                        for (int var19 = 0; var19 < 3; var19++) {
                           var15[var18 + var19] = (float)var3.readShort() / 2048.0F;
                        }

                        for (int var26 = 3; var26 < 5; var26++) {
                           var15[var18 + var26] = (float)var3.readUnsignedShort() / 65535.0F;
                        }
                     }
                  }

                  NightmareMesh.Batch var24 = new NightmareMesh.Batch(var9, var10, var11, var12, var13, var14, var15);
                  if (var10 < 2) {
                     var6.add(var24);
                  } else {
                     var7.add(var24);
                  }
               }

               if (var3.read() != -1) {
                  throw new IOException("Trailing bytes");
               }

               var23 = new NightmareMesh(var6, var7);
            }

            return var23;
         } catch (IOException var22) {
            throw new IllegalStateException("Invalid Blender asset " + var1, var22);
         }
      }
   }

   static record Batch(int bone, int material, int hand, int fragment, int link, int n, float[] quads) {
   }
}
