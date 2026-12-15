package dev.realwalkers.city;

import java.util.*;

/** Immutable, read-only city layout. All horizontal coordinates represent chunks. */
public final class CityPlanner {
    private CityPlanner() {}
    public record Point(int x, int z) {}
    /** Sampler must omit unavailable/unreliable cells rather than guessing dry terrain. */
    public record Tile(int x, int z, int y, boolean water, boolean wooded) {
        public Point point() { return new Point(x,z); }
        private boolean protectedGround() { return water || wooded; }
    }
    public record Request(String id, int centerX, int centerZ, int chunkCount) {
        public Request {
            if (id == null || !id.matches("[a-z0-9_:-]{1,96}") || chunkCount < 1 || chunkCount > 1024
                    || Math.abs((long)centerX) > 2_000_000 || Math.abs((long)centerZ) > 2_000_000)
                throw new IllegalArgumentException("invalid city request");
        }
        private Point center() { return new Point(centerX,centerZ); }
    }
    public enum Use { CIVIC, RESIDENTIAL, AGRICULTURE, PASTURE, WOODLAND_RESERVE, WATER_RESERVE }
    public enum Side { NORTH(0,-1), EAST(1,0), SOUTH(0,1), WEST(-1,0);
        final int x,z; Side(int x,int z) { this.x=x; this.z=z; }
        Point from(Point p) { return new Point(p.x+x,p.z+z); }
    }
    public record Cell(Point point, int elevation, Use use) {}
    public record Edge(Point point, Side side, boolean surveyRequired) {}
    public record Bounds(int minX,int minZ,int maxX,int maxZ) {}
    public record City(String id, Point anchor, List<Cell> cells, List<Edge> enclosure, Edge gate, Bounds bounds) {
        public City { cells=List.copyOf(cells); enclosure=List.copyOf(enclosure); }
    }
    public record Plan(long seed, List<City> cities, List<String> deferred) {
        public Plan { cities=List.copyOf(cities); deferred=List.copyOf(deferred); }
    }
    private static final Comparator<Point> POINT = Comparator.comparingInt(Point::x).thenComparingInt(Point::z);
    private static long dist(Point a,Point b) {
        return Math.abs((long)a.x-b.x)+Math.abs((long)a.z-b.z);
    }
    private static long jitter(long seed, Point p) {
        long h=seed ^ (p.x*0x9E3779B97F4A7C15L) ^ (p.z*0xC2B2AE3D27D4EB4FL);
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        return (h^(h>>>27))&7;
    }
    public static Plan plan(long seed, Collection<Request> requests, Collection<Tile> terrain) {
        Map<Point,Tile> tiles=new HashMap<>();
        for(Tile t:terrain)
            if(Math.abs((long)t.x)>2_000_000 || Math.abs((long)t.z)>2_000_000
                || Math.abs((long)t.y)>4096 || tiles.putIfAbsent(t.point(),t)!=null)
                throw new IllegalArgumentException("invalid or duplicate terrain tile");
        TreeMap<String,Request> ordered=new TreeMap<>();
        for(Request r:requests) if(ordered.putIfAbsent(r.id,r)!=null)
            throw new IllegalArgumentException("duplicate city id");
        Set<Point> claimed=new HashSet<>();
        Set<Point> approach=new HashSet<>();
        List<City> cities=new ArrayList<>();
        List<String> deferred=new ArrayList<>();
        for(Request r:ordered.values()) {
            Point center=r.center();
            long citySeed=seed ^ r.id.hashCode();
            int radius=Math.min(64,Math.max(6,(int)Math.ceil(Math.sqrt(r.chunkCount))*3));
            Map<Point,Tile> local=new HashMap<>();
            // Request-local window: cost is independent of the size of a remote terrain archive.
            for(int x=center.x-radius; x<=center.x+radius; x++)
                for(int z=center.z-radius; z<=center.z+radius; z++) {
                    Point p=new Point(x,z); Tile t=tiles.get(p);
                    if(t!=null && !claimed.contains(p) && !approach.contains(p)) local.put(p,t);
                }
            Point anchor=local.values().stream().filter(t->!t.protectedGround()).map(Tile::point)
                .min(Comparator.<Point>comparingLong(p->dist(p,center)*32+jitter(citySeed,p)).thenComparing(POINT))
                .orElse(null);
            if(anchor==null) { deferred.add(r.id); continue; }
            int height=local.get(anchor).y();
            Set<Point> footprint=new HashSet<>();
            Set<Point> visited=new HashSet<>();
            Comparator<Point> priority=Comparator.<Point>comparingLong(p->{
                Tile t=local.get(p);
                return (t.protectedGround()?24:0)+dist(p,anchor)*24+Math.abs(t.y-height)*6L+jitter(citySeed,p);
            }).thenComparing(POINT);
            PriorityQueue<Point> frontier=new PriorityQueue<>(priority);
            frontier.add(anchor); visited.add(anchor);
            int dryCount=0;
            while(!frontier.isEmpty() && footprint.size()<r.chunkCount) {
                Point p=frontier.remove();
                footprint.add(p);
                if(!local.get(p).protectedGround()) dryCount++;
                for(Side s:Side.values()) {
                    Point n=s.from(p);
                    if(local.containsKey(n) && visited.add(n)) frontier.add(n);
                }
            }
            // Fail closed: no partial footprints, and no claimed area that is mostly protected.
            if(footprint.size()!=r.chunkCount || dryCount*2<r.chunkCount) { deferred.add(r.id); continue; }
            List<Cell> cells=new ArrayList<>();
            List<Edge> edges=new ArrayList<>();
            List<Point> sorted=new ArrayList<>(footprint); sorted.sort(POINT);
            int civicRadius=Math.max(1,(int)Math.sqrt(r.chunkCount)/5);
            for(Point p:sorted) {
                Tile t=local.get(p);
                Use use=t.water?Use.WATER_RESERVE:t.wooded?Use.WOODLAND_RESERVE
                    :dist(p,anchor)<civicRadius?Use.CIVIC
                    :t.y>=height+3?Use.RESIDENTIAL
                    :t.y<=height?Use.AGRICULTURE:Use.PASTURE;
                cells.add(new Cell(p,t.y,use));
                for(Side side:Side.values()) {
                    Point n=side.from(p);
                    if(footprint.contains(n)) continue;
                    Tile outside=tiles.get(n);
                    boolean needsSurvey=t.protectedGround() || outside==null || outside.protectedGround()
                        || claimed.contains(n) || approach.contains(n) || Math.abs(t.y-outside.y)>3;
                    edges.add(new Edge(p,side,needsSurvey));
                }
            }
            Edge gate=edges.stream().filter(e->!e.surveyRequired)
                .min(Comparator.<Edge>comparingLong(e->dist(e.point,anchor)*24
                      +Math.abs(local.get(e.point).y-height)*8L+jitter(citySeed,e.side.from(e.point)))
                     .thenComparing(Edge::point,POINT).thenComparing(Edge::side))
                .orElse(null);
            if(gate==null) { deferred.add(r.id); continue; }
            cities.add(new City(r.id,anchor,cells,edges,gate,bounds(sorted)));
            claimed.addAll(footprint);
            approach.add(gate.side.from(gate.point));
        }
        return new Plan(seed,cities,deferred);
    }
    static Bounds bounds(List<Point> points) {
        int minX=Integer.MAX_VALUE, minZ=Integer.MAX_VALUE, maxX=Integer.MIN_VALUE, maxZ=Integer.MIN_VALUE;
        for(Point p:points) { minX=Math.min(minX,p.x); minZ=Math.min(minZ,p.z);
                             maxX=Math.max(maxX,p.x); maxZ=Math.max(maxZ,p.z); }
        return new Bounds(minX,minZ,maxX,maxZ);
    }
}
