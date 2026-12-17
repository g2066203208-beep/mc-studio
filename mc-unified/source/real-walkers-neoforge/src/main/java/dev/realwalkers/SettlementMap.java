package dev.realwalkers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;

public final class SettlementMap extends SavedData {
   private static final Factory<SettlementMap> FACTORY = new Factory<>(SettlementMap::new, SettlementMap::load);
   private final Map<String, LinkedHashSet<ChunkPos>> towns = new LinkedHashMap<>();
   private final Map<String, SettlementMap.Road> roads = new LinkedHashMap<>();
   private final Set<String> shelters = new LinkedHashSet<>();
   static final int MAX_TOWNS = 128;
   static final int MAX_ROADS = 128;
   static final int MAX_TOWN_CHUNKS = 64;
   static final int MAX_ROAD_CHUNKS = 96;
   static final int MAX_CHUNK_COORD = 1875000;
   static final String STARTER_A = "starter";
   static final String STARTER_B = "wayfarer";
   static final String STARTER_ROAD = "starter_lane";
   static final int MAX_VERIFIED_NODES = 4096;
   private final Map<String, NationSite> nationSites = new LinkedHashMap<>();
   private final Map<String, List<BlockPos>> verifiedNodes = new LinkedHashMap<>();
   private List<BlockPos> starterNodes = List.of();

   public static SettlementMap get(ServerLevel var0) {
      return (SettlementMap)var0.getDataStorage().computeIfAbsent(FACTORY, "realwalkers_settlements");
   }

   public Optional<String> settlementAt(ChunkPos var1) {
      return this.towns.entrySet().stream().filter(var1x -> var1x.getValue().contains(var1)).map(Entry::getKey).findFirst();
   }

   public static boolean isSheltered(ServerLevel var0, ChunkPos var1) {
      SettlementMap var2 = get(var0);
      return var2.settlementAt(var1).filter(var2.shelters::contains).isPresent();
   }

   boolean flagShelter(String var1, boolean var2) {
      if (!this.towns.containsKey(var1)) {
         return false;
      } else {
         if (var2) {
            this.shelters.add(var1);
         } else {
            this.shelters.remove(var1);
         }

         this.setDirty();
         return true;
      }
   }

   public int civilizationLevel(String var1) {
      int var2 = this.town(var1).size();
      return var2 >= 49 ? 3 : (var2 >= 25 ? 2 : (var2 >= 9 ? 1 : 0));
   }

   public int nextCivilizationThreshold(String var1) {
      return switch (this.civilizationLevel(var1)) {
         case 0 -> 9;
         case 1 -> 25;
         case 2 -> 49;
         default -> 49;
      };
   }

   Set<ChunkPos> town(String var1) {
      LinkedHashSet var2 = this.towns.get(var1);
      return var2 == null ? Set.of() : Collections.unmodifiableSet(var2);
   }

   List<BlockPos> nodes(String var1) {
      return verifiedNodes.getOrDefault(var1, "starter_lane".equals(var1) ? this.starterNodes : List.of());
   }

   boolean hasVerifiedNodes(String name) { return verifiedNodes.containsKey(name); }

   public record NationSite(String town, String country, boolean capital, BlockPos center) {}
   public record NationRoad(String name, String from, String to,List<ChunkPos> chunks,List<BlockPos> nodes) {
      public NationRoad {
         chunks=List.copyOf(chunks);
         nodes=nodes.stream().map(BlockPos::immutable).toList();
      }
   }

   public Optional<NationSite> nationSite(String town){return Optional.ofNullable(nationSites.get(town));}

   /** Install complete, connected and already ground-verified plans without partial writes or terrain edits. */
   public boolean installNationRegion(List<NationSite> sites,List<NationRoad> links) {
      if(sites.size()<2 || sites.size()>MAX_TOWNS-towns.size()
         || links.size()<sites.size()-1 || links.size()>MAX_ROADS-roads.size())return false;
      var byTown=new LinkedHashMap<String,NationSite>();
      var capitals=new ArrayList<NationSite>();
      var countries=new LinkedHashSet<String>();
      var usedCountries=new LinkedHashSet<String>();
      nationSites.values().forEach(v->usedCountries.add(v.country));
      var staged=new SettlementMap();
      for(var entry:towns.entrySet())staged.towns.put(entry.getKey(),new LinkedHashSet<>(entry.getValue()));
      for(NationSite site:sites){
         if(!validName(site.town)||!validName(site.country)||usedCountries.contains(site.country)
            ||towns.containsKey(site.town)||byTown.containsKey(site.town)
            ||!BlockPos.of(site.center.asLong()).equals(site.center)
            ||!staged.addTownChunk(site.town,new ChunkPos(site.center)))return false;
         var fixed=new NationSite(site.town,site.country,site.capital,site.center.immutable());
         byTown.put(site.town,fixed);
         if(site.capital){
            if(!countries.add(site.country))return false;
            for(NationSite other:capitals){
               long dx=(long)site.center.getX()-other.center.getX();
               long dz=(long)site.center.getZ()-other.center.getZ();
               if(dx*dx+dz*dz<480L*480L)return false;
            }
            capitals.add(fixed);
         }
      }
      if(capitals.size()<2 || capitals.size()>16 || byTown.values().stream().anyMatch(v->!countries.contains(v.country)))
         return false;
      var neighbors=new LinkedHashMap<String,Set<String>>();
      for(String name:byTown.keySet())neighbors.put(name,new LinkedHashSet<>());
      for(NationRoad link:links){
         var from=byTown.get(link.from);
         var to=byTown.get(link.to);
         if(from==null || to==null || roads.containsKey(link.name)
            || (!from.capital&&!to.capital)
            || (!(from.capital&&to.capital)&&!from.country.equals(to.country))
            || link.nodes.size()-1>(from.capital&&to.capital?1500:560)
            || link.nodes.isEmpty() || !link.nodes.getFirst().equals(from.center) || !link.nodes.getLast().equals(to.center)
            || !neighbors.get(link.from).add(link.to) || !neighbors.get(link.to).add(link.from)
            || !staged.installVerifiedRoad(link.name,link.from,link.to,link.chunks,link.nodes))return false;
      }
      var connected=new LinkedHashSet<String>();
      var pending=new java.util.ArrayDeque<String>();
      pending.add(byTown.keySet().iterator().next());
      while(!pending.isEmpty()){
         String name=pending.removeFirst();
         if(connected.add(name))pending.addAll(neighbors.get(name));
      }
      if(connected.size()!=sites.size())return false;
      for(String name:byTown.keySet())towns.put(name,staged.towns.get(name));
      nationSites.putAll(byTown);
      roads.putAll(staged.roads);
      verifiedNodes.putAll(staged.verifiedNodes);
      setDirty();
      return true;
   }

   /** Atomically registers one complete road; does not load chunks or place blocks. */
   public boolean installVerifiedRoad(String name, String a, String b, List<ChunkPos> chunks, List<BlockPos> nodes) {
      if (!validName(name) || STARTER_ROAD.equals(name) || roads.containsKey(name) || roads.size() >= MAX_ROADS
         || !validName(a) || !validName(b) || a.equals(b) || chunks.size() < 2 || chunks.size() > MAX_ROAD_CHUNKS
         || nodes.size() < 2 || nodes.size() > MAX_VERIFIED_NODES) return false;
      var corridor = new LinkedHashSet<ChunkPos>();
      ChunkPos last = null;
      for (ChunkPos chunk : chunks) {
         if (!validChunk(chunk) || !corridor.add(chunk) || (last != null && !adjacent(last,chunk))) return false;
         last=chunk;
      }
      if (!town(a).contains(chunks.getFirst()) || !town(b).contains(chunks.getLast())
          || !new ChunkPos(nodes.getFirst()).equals(chunks.getFirst())
          || !new ChunkPos(nodes.getLast()).equals(chunks.getLast())) return false;
      BlockPos previous = null;
      var points = new ArrayList<BlockPos>(nodes.size());
      for (BlockPos step : nodes) {
         if (!BlockPos.of(step.asLong()).equals(step) || !corridor.contains(new ChunkPos(step))) return false;
         if (previous != null && (Math.abs((long)step.getX()-previous.getX())
             + Math.abs((long)step.getZ()-previous.getZ()) != 1
             || Math.abs((long)step.getY()-previous.getY()) > 1)) return false;
         previous=step;
         points.add(step.immutable());
      }
      roads.put(name,new Road(a,b,List.copyOf(chunks)));
      verifiedNodes.put(name,List.copyOf(points));
      setDirty();
      return true;
   }

   public java.util.List<dev.realwalkers.territory.TerritoryHundredPlan.Claim> atlasClaims() {
      var result=new java.util.ArrayList<dev.realwalkers.territory.TerritoryHundredPlan.Claim>();
      towns.forEach((id,footprint)->{
         if(!id.matches("realm_[0-9]{3}")||footprint.isEmpty())return;
         int n=Integer.parseInt(id.substring(6)), x=Integer.MAX_VALUE,z=Integer.MAX_VALUE;
         int maxX=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE;
         if(n<1||n>100)return;
         for(ChunkPos c:footprint){x=Math.min(x,c.x);z=Math.min(z,c.z);maxX=Math.max(maxX,c.x);maxZ=Math.max(maxZ,c.z);}
         int w=maxX-x+1,d=maxZ-z+1;
         if(footprint.size()>=500 && footprint.size()<=600){
            var exact=(long)w*d==footprint.size()?java.util.Set.<Long>of():
                footprint.stream().map(ChunkPos::toLong).collect(java.util.stream.Collectors.toUnmodifiableSet());
            result.add(new dev.realwalkers.territory.TerritoryHundredPlan.Claim(id,x,z,w,d,n,dev.realwalkers.territory.TerritoryHundredPlan.color(n),exact));
         }
      });
      result.sort(java.util.Comparator.comparingInt(dev.realwalkers.territory.TerritoryHundredPlan.Claim::banner));
      return java.util.List.copyOf(result);
   }

   public java.util.Set<Long> occupiedChunksForPlanning() {
      var result=new java.util.HashSet<Long>();
      towns.values().forEach(chunks->chunks.forEach(c->result.add(dev.realwalkers.territory.ChunkTerritoryIndex.key(c.x,c.z))));
      return java.util.Set.copyOf(result);
   }

   /** Replace only incomplete naturally generated claim records; preserve valid shaped neighbours. */
   public java.util.Set<String> repairIncompleteNaturalRealms(java.util.List<dev.realwalkers.territory.TerritoryHundredPlan.Claim> plans){
      var repaired=new java.util.LinkedHashSet<String>();
      if(plans.size()!=100)return repaired;
      for(var plan:plans){
         var current=towns.get(plan.id());
         if(current!=null&&current.size()>=500)continue;
         var replacement=new java.util.LinkedHashSet<ChunkPos>();
         if(current!=null)replacement.addAll(current);
         boolean valid=true;
         for(int z=plan.minZ();z<=plan.maxZ()&&valid;z++)for(int x=plan.minX();x<=plan.maxX();x++){
            var c=new ChunkPos(x,z);
            if(!validChunk(c)||settlementAt(c).filter(owner->!owner.equals(plan.id())).isPresent()){valid=false;break;}
            replacement.add(c);
         }
         if(valid&&replacement.size()>=500&&replacement.size()<=600){
            var mask=replacement.stream().map(ChunkPos::toLong).collect(java.util.stream.Collectors.toSet());
            if(dev.realwalkers.territory.TerrainClaimShape.connected(mask)&&dev.realwalkers.territory.TerrainClaimShape.holeFree(mask)){
               towns.put(plan.id(),replacement);repaired.add(plan.id());
            }
         }
      }
      if(!repaired.isEmpty())setDirty();
      return repaired;
   }

   public boolean reshapeNaturalRealm(String realm,java.util.Set<Long> exact,boolean allowRemoval){
      var existing=towns.get(realm);
      if(existing==null||!realm.matches("realm_[0-9]{3}")||exact.size()<500||exact.size()>600
          ||!dev.realwalkers.territory.TerrainClaimShape.connected(exact)
          ||!dev.realwalkers.territory.TerrainClaimShape.holeFree(exact)
          ||(!allowRemoval&&existing.stream().anyMatch(c->!exact.contains(c.toLong()))))return false;
      var replacement=new java.util.LinkedHashSet<ChunkPos>();
      for(long key:exact){
         var c=new ChunkPos(key);if(!validChunk(c)||settlementAt(c).filter(owner->!owner.equals(realm)).isPresent())return false;
         replacement.add(c);
      }
      towns.put(realm,replacement);setDirty();return true;
   }

   /** Atomic install: validation does not force chunks or write region/terrain files. */
   public boolean installTerritoryHundred(java.util.List<dev.realwalkers.territory.TerritoryHundredPlan.Claim> plans) {
      if(plans.size()!=100 || towns.size()+plans.size()>MAX_TOWNS)return false;
      var occupied=new java.util.HashSet<>(occupiedChunksForPlanning());
      var staged=new java.util.LinkedHashMap<String,java.util.LinkedHashSet<ChunkPos>>();
      for(var plan:plans) {
         if(!validName(plan.id())||!plan.id().matches("realm_[0-9]{3}")||towns.containsKey(plan.id())
               ||staged.containsKey(plan.id())||plan.width()<1||plan.depth()<1
               ||(long)plan.width()*plan.depth()<500||(long)plan.width()*plan.depth()>600)return false;
         var footprint=new java.util.LinkedHashSet<ChunkPos>();
         for(int dz=0;dz<plan.depth();dz++)for(int dx=0;dx<plan.width();dx++) {
            var c=new ChunkPos(plan.minX()+dx,plan.minZ()+dz);
            if(!validChunk(c)||!occupied.add(dev.realwalkers.territory.ChunkTerritoryIndex.key(c.x,c.z)))return false;
            footprint.add(c);
         }
         staged.put(plan.id(),footprint);
      }
      towns.putAll(staged);
      setDirty();return true;
   }

   boolean hasDefaultLayout() {
      return this.starterNodes.size() >= 2;
   }

   void installDefaults(ChunkPos var1, ChunkPos var2, List<BlockPos> var3) {
      for (Entry var5 : List.of(Map.entry("starter", var1), Map.entry("wayfarer", var2))) {
         ChunkPos var6 = (ChunkPos)var5.getValue();

         for (int var7 = -1; var7 <= 1; var7++) {
            for (int var8 = -1; var8 <= 1; var8++) {
               if (!this.addTownChunk((String)var5.getKey(), new ChunkPos(var6.x + var8, var6.z + var7))) {
                  throw new IllegalStateException("Overlapping default settlements");
               }
            }
         }

         this.flagShelter((String)var5.getKey(), true);
      }

      ArrayList var9 = new ArrayList();

      for (BlockPos var11 : var3) {
         ChunkPos var12 = new ChunkPos(var11);
         if (var9.isEmpty() || !((ChunkPos)var9.getLast()).equals(var12)) {
            var9.add(var12);
         }
      }

      this.roads.put("starter_lane", new SettlementMap.Road("starter", "wayfarer", var9));
      this.starterNodes = List.copyOf(var3);
      this.setDirty();
   }

   SettlementMap.Road road(String var1) {
      return this.roads.get(var1);
   }

   static boolean validName(String var0) {
      return var0.matches("[a-z0-9_-]{1,32}");
   }

   static boolean adjacent(ChunkPos var0, ChunkPos var1) {
      return Math.abs((long)var0.x - (long)var1.x) + Math.abs((long)var0.z - (long)var1.z) == 1L;
   }

   static boolean validChunk(ChunkPos var0) {
      return Math.abs((long)var0.x) <= 1875000L && Math.abs((long)var0.z) <= 1875000L;
   }

   boolean addTownChunk(String var1, ChunkPos var2) {
      if (validName(var1) && validChunk(var2) && !this.settlementAt(var2).isPresent()) {
         LinkedHashSet<ChunkPos> var3 = this.towns.get(var1);
         if (var3 == null) {
            if (this.towns.size() >= 128) {
               return false;
            }

            var3 = new LinkedHashSet();
            this.towns.put(var1, var3);
         }

         if (var3.size() < (var1.matches("realm_[0-9]{3}") ? 600 : MAX_TOWN_CHUNKS) && (var3.isEmpty() || !var3.stream().noneMatch(var1x -> adjacent(var2, var1x)))) {
            var3.add(var2);
            this.setDirty();
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   boolean startRoad(String var1, String var2, String var3, ChunkPos var4) {
      if (validName(var1)
         && !this.roads.containsKey(var1)
         && this.roads.size() < 128
         && !var2.equals(var3)
         && this.town(var2).contains(var4)
         && !this.town(var3).isEmpty()) {
         this.roads.put(var1, new SettlementMap.Road(var2, var3, new ArrayList<>(List.of(var4))));
         this.setDirty();
         return true;
      } else {
         return false;
      }
   }

   boolean appendRoad(String var1, ChunkPos var2) {
      SettlementMap.Road var3 = this.roads.get(var1);
      if (var3 != null
         && validChunk(var2)
         && !this.complete(var3)
         && var3.chunks.size() < 96
         && !var3.chunks.contains(var2)
         && adjacent(var3.chunks.getLast(), var2)) {
         var3.chunks.add(var2);
         this.setDirty();
         return true;
      } else {
         return false;
      }
   }

   boolean complete(SettlementMap.Road var1) {
      return var1 != null && var1.chunks.size() >= 2 && this.town(var1.b).contains(var1.chunks.getLast());
   }

   String overview() {
      return "Towns " + this.towns.keySet() + " | roads " + this.roads.keySet();
   }

   public CompoundTag save(CompoundTag var1, Provider var2) {
      CompoundTag var3 = new CompoundTag();
      CompoundTag var4 = new CompoundTag();
      this.towns.forEach((var1x, var2x) -> var3.putLongArray(var1x, var2x.stream().mapToLong(ChunkPos::toLong).toArray()));
      this.roads.forEach((var1x, var2x) -> {
         CompoundTag var3x = new CompoundTag();
         var3x.putString("A", var2x.a);
         var3x.putString("B", var2x.b);
         var3x.putLongArray("Chunks", var2x.chunks.stream().mapToLong(ChunkPos::toLong).toArray());
         List<BlockPos> points=verifiedNodes.get(var1x);
         if(points!=null)var3x.putLongArray("VerifiedNodes",points.stream().mapToLong(BlockPos::asLong).toArray());
         var4.put(var1x, var3x);
      });
      var1.put("Towns", var3);
      var1.put("Roads", var4);
      CompoundTag origins=new CompoundTag();
      nationSites.forEach((name,site)->{
         var tag=new CompoundTag();tag.putString("Country",site.country);
         tag.putBoolean("Capital",site.capital);tag.putLong("Center",site.center.asLong());
         origins.put(name,tag);
      });
      var1.put("NationSites",origins);
      ListTag var5 = new ListTag();
      this.shelters.forEach(var1x -> var5.add(StringTag.valueOf(var1x)));
      var1.put("Shelters", var5);
      var1.putLongArray("StarterNodes", this.starterNodes.stream().mapToLong(BlockPos::asLong).toArray());
      return var1;
   }

   static SettlementMap load(CompoundTag var0, Provider var1) {
      SettlementMap var2 = new SettlementMap();
      CompoundTag var3 = var0.getCompound("Towns");
      CompoundTag var4 = var0.getCompound("Roads");

      for (String var6 : var3.getAllKeys()) {
         if (validName(var6)) {
            long[] stored=var3.getLongArray(var6);
            if(var6.matches("realm_[0-9]{3}")&&stored.length>=500&&stored.length<=600){
               var exact=Arrays.stream(stored).boxed().collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
               if(exact.size()==stored.length&&dev.realwalkers.territory.TerrainClaimShape.connected(exact)
                   &&exact.stream().map(ChunkPos::new).allMatch(c->validChunk(c)&&var2.settlementAt(c).isEmpty())){
                  var2.towns.put(var6,exact.stream().map(ChunkPos::new).collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new)));
                  continue;
               }
            }
            for (long var10 : stored) {
               if (!var2.addTownChunk(var6, new ChunkPos(var10))) {
                  break;
               }
            }
         }
      }

      ListTag var13 = var0.getList("Shelters", 8);

      for (int var14 = 0; var14 < var13.size(); var14++) {
         var2.flagShelter(var13.getString(var14), true);
      }

      for (String var16 : var4.getAllKeys()) {
         CompoundTag var17 = var4.getCompound(var16);
         long[] var18 = var17.getLongArray("Chunks");
         if (var17.contains("VerifiedNodes")) {
            long[] points=var17.getLongArray("VerifiedNodes");
            if(var18.length>=2 && var18.length<=MAX_ROAD_CHUNKS && points.length>=2 && points.length<=MAX_VERIFIED_NODES)
               var2.installVerifiedRoad(var16,var17.getString("A"),var17.getString("B"),
                  Arrays.stream(var18).mapToObj(ChunkPos::new).toList(),Arrays.stream(points).mapToObj(BlockPos::of).toList());
            // Invalid exact routes are rejected rather than downgrading to arbitrary chunk walking.
            continue;
         }
         if (var18.length != 0 && var18.length <= 96 && var2.startRoad(var16, var17.getString("A"), var17.getString("B"), new ChunkPos(var18[0]))) {
            if ("starter_lane".equals(var16) && "starter".equals(var17.getString("A")) && "wayfarer".equals(var17.getString("B"))) {
               long[] var19 = var0.getLongArray("StarterNodes");
               if (var19.length >= 2 && var19.length <= 96) {
                  List var11 = Arrays.stream(var19).mapToObj(BlockPos::of).toList();
                  List var12 = Arrays.stream(var18).mapToObj(ChunkPos::new).toList();
                  if (var2.town("starter").contains(new ChunkPos((BlockPos)var11.getFirst()))
                     && var2.town("wayfarer").contains(new ChunkPos((BlockPos)var11.getLast()))) {
                     var2.roads.put(var16, new SettlementMap.Road("starter", "wayfarer", new ArrayList<>(var12)));
                     var2.starterNodes = var11;
                     continue;
                  }
               }
            }

            for (int var20 = 1; var20 < var18.length; var20++) {
               if (!var2.appendRoad(var16, new ChunkPos(var18[var20]))) {
                  var2.roads.remove(var16);
                  break;
               }
            }
         }
      }

      var origins=var0.getCompound("NationSites");
      for(String name:origins.getAllKeys()){
         var tag=origins.getCompound(name);
         String country=tag.getString("Country");
         if(!validName(name)||!validName(country)||!tag.contains("Center",4))continue;
         var center=BlockPos.of(tag.getLong("Center"));
         if(var2.town(name).contains(new ChunkPos(center)))
            var2.nationSites.put(name,new NationSite(name,country,tag.getBoolean("Capital"),center));
      }
      return var2;
   }

   static record Road(String a, String b, List<ChunkPos> chunks) {
   }
}

