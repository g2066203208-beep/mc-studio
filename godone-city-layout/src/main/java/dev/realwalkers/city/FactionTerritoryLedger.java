package dev.realwalkers.city;

import java.util.*;

/** Pure canonical claim state: accepted replacements atomically validate and regenerate exterior edges. */
public final class FactionTerritoryLedger {
    public record Style(String item,String face,int rgb) {
        public Style {
            if(item==null||!item.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")||item.length()>96||
               !Set.of("UP","SOUTH","AUTO").contains(face)||rgb<0||rgb>0xffffff)
                throw new IllegalArgumentException("Bad faction emblem style");
        }
    }
    public record Entry(String id,Style style,List<CityPlanner.Point> chunks) {
        public Entry {
            if(id==null||!id.matches("[a-z0-9_]{1,48}")||style==null||chunks==null)throw new IllegalArgumentException("Bad faction record");
            chunks=List.copyOf(chunks);
        }
    }
    public record RenderClaim(String id,Style style,List<CityChunkBoundary.Segment> edges){}
    private final NavigableMap<String,Entry> entries;
    private final Map<CityPlanner.Point,String> owners;
    private final List<RenderClaim> boundaries;
    public FactionTerritoryLedger(Collection<Entry> raw){
        if(raw.size()>32)throw new IllegalArgumentException("Too many factions");
        var list=new TreeMap<String,Entry>();var lookup=new HashMap<CityPlanner.Point,String>();var draw=new ArrayList<RenderClaim>();
        for(var e:raw){
            var unique=new HashSet<>(e.chunks());
            if(unique.size()!=e.chunks().size()||unique.size()>4096)throw new IllegalArgumentException("Duplicate/excess claims for "+e.id());
            var ordered=unique.stream().sorted(Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z)).toList();
            if(list.putIfAbsent(e.id(),new Entry(e.id(),e.style(),ordered))!=null)throw new IllegalArgumentException("Faction already registered");
            if(!unique.isEmpty())draw.add(new RenderClaim(e.id(),e.style(),TerritoryClaimGrid.perimeter(unique)));
            for(var p:unique)if(lookup.putIfAbsent(p,e.id())!=null)throw new IllegalArgumentException("Chunk already owned at "+p);
        }
        entries=Collections.unmodifiableNavigableMap(list);
        owners=Map.copyOf(lookup);
        boundaries=draw.stream().sorted(Comparator.comparing(RenderClaim::id)).toList();
    }
    public static FactionTerritoryLedger empty(){return new FactionTerritoryLedger(List.of());}
    public List<Entry> entries(){return List.copyOf(entries.values());}
    public List<RenderClaim> boundaries(){return boundaries;}
    public String owner(int chunkX,int chunkZ){return owners.get(new CityPlanner.Point(chunkX,chunkZ));}
    public FactionTerritoryLedger register(String id,Style style){
        if(entries.containsKey(id))throw new IllegalArgumentException("Faction already registered");
        var next=new ArrayList<>(entries.values());next.add(new Entry(id,style,List.of()));
        return new FactionTerritoryLedger(next);
    }
    public FactionTerritoryLedger style(String id,Style style){
        var entry=entries.get(id);if(entry==null)throw new IllegalArgumentException("Faction not registered");
        var next=new TreeMap<>(entries);next.put(id,new Entry(id,style,entry.chunks()));
        return new FactionTerritoryLedger(next.values());
    }
    public Entry entry(String id){return entries.get(id);}
    public FactionTerritoryLedger unregisterEmpty(String id){
        var entry=entries.get(id);
        if(entry==null)return this;
        if(!entry.chunks().isEmpty())throw new IllegalArgumentException("Faction still owns land");
        var next=new TreeMap<>(entries);next.remove(id);return new FactionTerritoryLedger(next.values());
    }
    public FactionTerritoryLedger replace(String id,Collection<CityPlanner.Point> chunks){
        var entry=entries.get(id);if(entry==null)throw new IllegalArgumentException("Faction not registered");
        var next=new TreeMap<>(entries);next.put(id,new Entry(id,entry.style(),List.copyOf(chunks)));
        return new FactionTerritoryLedger(next.values());
    }
    public FactionTerritoryLedger mutate(String id,CityPlanner.Point chunk,boolean claim){
        var entry=entries.get(id);if(entry==null)throw new IllegalArgumentException("Faction not registered");
        var next=new HashSet<>(entry.chunks());
        boolean changed=claim?next.add(chunk):next.remove(chunk);
        return changed?replace(id,next):this;
    }
}
