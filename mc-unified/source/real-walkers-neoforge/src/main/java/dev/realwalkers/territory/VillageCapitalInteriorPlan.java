package dev.realwalkers.territory;

import java.util.*;
import java.util.function.Predicate;

/** Pure capital plan. Survey eligibility is explicit; unknown cells and protected blocks are never writes. */
public final class VillageCapitalInteriorPlan {
    public enum Use { VACANT, OLD_STREET, PLAZA, PROTECTED }
    public enum Place { HOUSING, SHOPHOUSE, WORKSHOP, INN, PUBLIC_COURT, MARKET, TOWN_HALL, GUARDHOUSE, PRISON, FARM, WAREHOUSE, SCHOOL, BATH, BARRACKS, SHRINE }
    public enum Status { READY, MISSING_ANCHORS, GATE_DISCONNECTED, CIVIC_INCOMPLETE, UNDER_COVERAGE }
    public enum Side {
        NORTH(0,-1),EAST(1,0),SOUTH(0,1),WEST(-1,0);
        final int dx,dz;Side(int x,int z){dx=x;dz=z;}
        public Side opposite(){return values()[(ordinal()+2)%4];}
    }
    public record Cell(int x,int z) implements Comparable<Cell> {
        public Cell move(Side s){return new Cell(x+s.dx,z+s.dz);}
        @Override public int compareTo(Cell b){int n=Integer.compare(x,b.x);return n==0?Integer.compare(z,b.z):n;}
    }
    /** Street ports and gate ingress must be physically surveyed at matching block positions. */
    public record Survey(Cell cell,Use use,int floorY,Set<Side> ports) {
        public Survey {Objects.requireNonNull(cell);Objects.requireNonNull(use);ports=Set.copyOf(ports);}
    }
    /** Input cell is the first complete interior street cell, not the wall/gate chunk. */
    public record Gate(String id,Cell innerApron) {
        public Gate {Objects.requireNonNull(id);Objects.requireNonNull(innerApron);}
    }
    public record Road(Cell cell,int floorY,Set<Side> joins,boolean preserveExisting,int clearWidth) {
        public Road{joins=Set.copyOf(joins);}
    }
    /** Chunk-local bounds inclusive. Door lies on the chosen side of this rectangle. */
    public record Lot(Cell cell,Place place,int minX,int minZ,int maxX,int maxZ,Side facing,int doorX,int doorZ,int clearAccessWidth,int floors){}
    public record Plan(Status status,Map<Cell,Road> roads,Map<Cell,Lot> lots,Set<Cell> keptOpen,
                       Map<String,List<Cell>> gatePaths,int surveyedUsable,int minimumLots,int maximumLots){
        public Plan {
            roads=Collections.unmodifiableMap(new TreeMap<>(roads));lots=Collections.unmodifiableMap(new TreeMap<>(lots));
            keptOpen=Collections.unmodifiableSet(new TreeSet<>(keptOpen));
            gatePaths=Collections.unmodifiableMap(new TreeMap<>(gatePaths));
        }
    }
    public static Set<Place> requiredPlaces(){return EnumSet.allOf(Place.class);}
    private VillageCapitalInteriorPlan(){}
    private static final int MAX_CELLS=2048;
    public static Plan plan(long seed,Collection<Survey> survey,Cell plaza,Collection<Gate> gates,Predicate<Cell> insideCurtain){
        return plan(seed,survey,plaza,gates,insideCurtain,null);
    }
    public static Plan plan(long seed,Collection<Survey> survey,Cell plaza,Collection<Gate> gates,
                       Predicate<Cell> insideCurtain,CapitalOrganicStreets.RoyalSite palace){
        return plan(seed,survey,plaza,gates,insideCurtain,palace,GodoneCityProfile.LEGACY_VILLAGE);
    }
    public static Plan plan(long seed,Collection<Survey> survey,Cell plaza,Collection<Gate> gates,
                       Predicate<Cell> insideCurtain,CapitalOrganicStreets.RoyalSite palace,GodoneCityProfile.Layout rules){
        Objects.requireNonNull(rules);
        Objects.requireNonNull(plaza);Objects.requireNonNull(insideCurtain);
        if(survey.size()>MAX_CELLS||gates.size()>24)throw new IllegalArgumentException("capital survey budget");
        var map=new TreeMap<Cell,Survey>();
        var inputCells=new HashSet<Cell>();
        for(var row:survey){
            if(!inputCells.add(row.cell()))throw new IllegalArgumentException("duplicate survey cell");
            if(row.use()!=Use.PROTECTED&&insideCurtain.test(row.cell())&&(palace==null||!palace.grounds().contains(row.cell())))map.put(row.cell(),row);
        }
        int usable=map.size(),min=(usable*rules.minBuiltPermille()+999)/1000,max=usable*rules.maxBuiltPermille()/1000;
        var lots=new TreeMap<Cell,Lot>();var roads=new TreeMap<Cell,Road>();
        var open=new TreeSet<Cell>();var paths=new TreeMap<String,List<Cell>>();
        if(gates.isEmpty()||!map.containsKey(plaza)||map.get(plaza).use()!=Use.PLAZA)
            return new Plan(Status.MISSING_ANCHORS,roads,lots,open,paths,usable,min,max);
        var network=new TreeSet<Cell>();network.add(plaza);
        for(Gate gate:gates.stream().sorted(Comparator.comparing(Gate::id)).toList()){
            if(paths.containsKey(gate.id()))throw new IllegalArgumentException("duplicate gate id");
            var apron=map.get(gate.innerApron());
            if(apron==null||(apron.use()!=Use.OLD_STREET&&apron.use()!=Use.PLAZA))
                return new Plan(Status.MISSING_ANCHORS,Map.of(),Map.of(),Set.of(),Map.of(),usable,min,max);
            var route=path(plaza,gate.innerApron(),map);
            if(route.isEmpty())return new Plan(Status.GATE_DISCONNECTED,Map.of(),Map.of(),Set.of(),Map.of(),usable,min,max);
            paths.put(gate.id(),route);network.addAll(route);
        }
        if(palace!=null||rules.organic()){
            network.addAll(CapitalOrganicStreets.grow(seed,map,plaza,gates,network,palace));
        }else{
        // V1 layout retained only for safe migration of previously generated geometry.
        var options=new TreeSet<Cell>();
        for(Cell c:map.keySet()){
            if(Math.floorMod(c.x()-plaza.x(),3)==0||Math.floorMod(c.z()-plaza.z(),3)==0)options.add(c);
            if(map.get(c).use()!=Use.VACANT)options.add(c);
        }
        var frontier=new ArrayDeque<Cell>(network);
        while(!frontier.isEmpty()){
            var c=frontier.removeFirst();
            for(Side s:Side.values()){
                var next=c.move(s);
                if(options.contains(next)&&connect(map,c,s)&&network.add(next))frontier.addLast(next);
            }
        }
        }
        Set<Cell> main=new HashSet<>();paths.values().forEach(main::addAll);
        if(palace!=null)main.addAll(CapitalOrganicStreets.route(map,palace.approach(),Set.of(plaza),Set.of(),seed,true));
        for(var c:network){
            var row=map.get(c);var joins=EnumSet.noneOf(Side.class);
            for(var s:Side.values())if(network.contains(c.move(s))&&connect(map,c,s))joins.add(s);
            boolean old=row.use()==Use.OLD_STREET||row.use()==Use.PLAZA;
            roads.put(c,new Road(c,row.floorY(),joins,old,palace==null&&!rules.organic()||main.contains(c)?rules.vehicleWidth():rules.pedestrianWidth()));
        }
        var candidates=new ArrayList<Cell>();
        for(var c:map.keySet())if(!network.contains(c)&&map.get(c).use()==Use.VACANT&&frontOf(c,map,network,seed)!=null)
            candidates.add(c);
        candidates.sort(Comparator.comparingInt((Cell c)->distance(c,plaza)).thenComparingLong(c->score(c,seed)).thenComparing(Comparator.naturalOrder()));
        var reserved=new TreeMap<Cell,Place>();
        var outer=gates.stream().map(Gate::innerApron).toList();
        int outerRing=Math.max(4, candidates.stream().mapToInt(c->distance(c,plaza)).max().orElse(0)-3);
        // Reserve the civic anchors first, before small private parcels can consume them.
        pick(reserved,candidates,Place.MARKET,c->distance(c,plaza)<=3,c->distance(c,plaza),seed);
        pick(reserved,candidates,Place.TOWN_HALL,c->distance(c,plaza)<=4,c->distance(c,plaza),seed);
        pick(reserved,candidates,Place.PUBLIC_COURT,c->distance(c,plaza)<=4,c->distance(c,plaza),seed);
        pick(reserved,candidates,Place.INN,c->gateDistance(c,outer)<=4,c->gateDistance(c,outer),seed);
        pick(reserved,candidates,Place.FARM,c->distance(c,plaza)>=outerRing,c->-distance(c,plaza),seed);
        pick(reserved,candidates,Place.WAREHOUSE,c->distance(c,plaza)>=outerRing&&gateDistance(c,outer)<=7,
            c->gateDistance(c,outer)*2-distance(c,plaza),seed);
        // A real paired security court, not two unrelated template names anywhere on the map.
        Cell guard=null,prison=null;
        int pairScore=Integer.MAX_VALUE;
        for(Cell a:candidates)if(!reserved.containsKey(a)&&distance(a,plaza)>=3)
            for(Side s:Side.values()){
                Cell b=a.move(s);
                if(!candidates.contains(b)||reserved.containsKey(b)||!connect(map,a,s))continue;
                int rank=gateDistance(a,outer)*4+distance(a,plaza);
                if(rank<pairScore){pairScore=rank;guard=a;prison=b;}
            }
        if(guard!=null){reserved.put(guard,Place.GUARDHOUSE);reserved.put(prison,Place.PRISON);}
        final Cell security=guard;
        pick(reserved,candidates,Place.BARRACKS,c->security!=null&&distance(c,security)<=5&&distance(c,plaza)>=3,
            c->distance(c,security),seed);
        pick(reserved,candidates,Place.SCHOOL,c->distance(c,plaza)>=2&&distance(c,plaza)<=6,c->Math.abs(distance(c,plaza)-4),seed);
        pick(reserved,candidates,Place.BATH,c->distance(c,plaza)>=2&&distance(c,plaza)<=6,c->Math.abs(distance(c,plaza)-3),seed);
        pick(reserved,candidates,Place.SHRINE,c->distance(c,plaza)<=6,c->Math.abs(distance(c,plaza)-4),seed);
        pick(reserved,candidates,Place.WORKSHOP,c->distance(c,plaza)>=4&&gateDistance(c,outer)<=8,c->gateDistance(c,outer),seed);
        for(int i=0;i<rules.minimumShops();i++)pick(reserved,candidates,Place.SHOPHOUSE,c->distance(c,plaza)<=4,c->distance(c,plaza),seed);
        pick(reserved,candidates,Place.HOUSING,c->distance(c,plaza)>=2&&distance(c,plaza)<=6,c->distance(c,plaza),seed);
        // Fixed distance rings are preferences only. An existing large plaza can occupy most inner ring lots.
        for(var type:requiredPlaces()){
            if(type==Place.GUARDHOUSE||type==Place.PRISON||type==Place.SHOPHOUSE||reserved.containsValue(type))continue;
            pick(reserved,candidates,type,c->true,c->switch(type){
                case MARKET,TOWN_HALL,PUBLIC_COURT,HOUSING->distance(c,plaza);
                case INN,WORKSHOP->gateDistance(c,outer);
                case FARM->-distance(c,plaza);
                case WAREHOUSE->gateDistance(c,outer)*2-distance(c,plaza);
                case BARRACKS->security==null?gateDistance(c,outer):distance(c,security);
                case SCHOOL,BATH,SHRINE->Math.abs(distance(c,plaza)-4);
                default->distance(c,plaza);
            },seed);
        }
        long shops=reserved.values().stream().filter(p->p==Place.SHOPHOUSE).count();
        for(long i=shops;i<rules.minimumShops();i++)pick(reserved,candidates,Place.SHOPHOUSE,c->true,c->distance(c,plaza),seed);
        long workshops=reserved.values().stream().filter(p->p==Place.WORKSHOP).count();
        for(long i=workshops;i<rules.minimumWorkshops();i++)pick(reserved,candidates,Place.WORKSHOP,
            c->distance(c,plaza)>=3,c->gateDistance(c,outer)*3-distance(c,plaza),seed);
        int builds=0,housing=0,civicShops=0;
        for(var lot:reserved.entrySet()){
            var c=lot.getKey();var place=lot.getValue();
            lots.put(c,footprint(c,place,frontOf(c,map,network,seed),score(c,seed)));
            if(place!=Place.PUBLIC_COURT&&place!=Place.FARM)builds++;
            if(place==Place.HOUSING)housing++;
            if(place==Place.SHOPHOUSE)civicShops++;
        }
        int housingMinimum=(usable*rules.minHousingPermille()+999)/1000;
        for(var c:candidates){
            if(reserved.containsKey(c)||builds>=max)continue;
            long hash=score(c,seed);
            var place=housing<housingMinimum?Place.HOUSING:place(c,plaza,hash);
            lots.put(c,footprint(c,place,frontOf(c,map,network,seed),hash));
            builds++;if(place==Place.HOUSING)housing++;
        }
        for(var c:map.keySet())if(!roads.containsKey(c)&&(!lots.containsKey(c)||lots.get(c).place()==Place.PUBLIC_COURT))open.add(c);
        boolean civic=requiredPlaces().stream().allMatch(place->lots.values().stream().anyMatch(l->l.place()==place))&&civicShops>=rules.minimumShops()&&
            lots.values().stream().filter(l->l.place()==Place.WORKSHOP).count()>=rules.minimumWorkshops();
        Status status=!civic?Status.CIVIC_INCOMPLETE:builds>=min&&builds<=max&&housing>=housingMinimum?Status.READY:Status.UNDER_COVERAGE;
        return new Plan(status,roads,lots,open,paths,usable,min,max);
    }
    private static int gateDistance(Cell c,List<Cell> gates){
        return gates.stream().mapToInt(g->distance(c,g)).min().orElse(Integer.MAX_VALUE);
    }
    private static void pick(Map<Cell,Place> used,List<Cell> pool,Place type,Predicate<Cell> valid,
            java.util.function.ToIntFunction<Cell> preference,long seed){
        pool.stream().filter(c->!used.containsKey(c)&&valid.test(c))
            .min(Comparator.comparingInt(preference).thenComparingLong(c->score(c,seed^(long)type.ordinal()<<32))
                .thenComparing(Comparator.naturalOrder())).ifPresent(c->used.put(c,type));
    }
    private static boolean connect(Map<Cell,Survey> m,Cell a,Side s){
        var u=m.get(a);var v=m.get(a.move(s));
        // Never infer a ramp. Caller supplies flat, walkable seam cells; geometry must be preflighted again.
        return u!=null&&v!=null&&u.floorY()==v.floorY()&&u.ports().contains(s)&&v.ports().contains(s.opposite());
    }
    private static Side frontOf(Cell c,Map<Cell,Survey> m,Set<Cell> roads,long seed){
        var possible=Arrays.stream(Side.values()).filter(s->roads.contains(c.move(s))&&connect(m,c,s)).toList();
        return possible.isEmpty()?null:possible.get(Math.floorMod(score(c,seed),possible.size()));
    }
    private static List<Cell> path(Cell start,Cell end,Map<Cell,Survey> m){
        var queue=new ArrayDeque<Cell>();var from=new HashMap<Cell,Cell>();queue.add(start);from.put(start,start);
        while(!queue.isEmpty()){
            var p=queue.removeFirst();
            if(p.equals(end)){
                var nodes=new ArrayList<Cell>();for(Cell n=end;!n.equals(start);n=from.get(n))nodes.add(n);
                nodes.add(start);Collections.reverse(nodes);return List.copyOf(nodes);
            }
            for(var s:Side.values()){var q=p.move(s);if(connect(m,p,s)&&!from.containsKey(q)){from.put(q,p);queue.addLast(q);}}
        }
        return List.of();
    }
    private static int distance(Cell a,Cell b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
    private static long score(Cell c,long seed){
        long x=seed^c.x()*0x9E3779B97F4A7C15L^c.z()*0xD1B54A32D192ED03L;
        x=(x^(x>>>30))*0xBF58476D1CE4E5B9L;x=(x^(x>>>27))*0x94D049BB133111EBL;return x^(x>>>31);
    }
    private static Place place(Cell c,Cell hub,long score){
        int d=distance(c,hub), roll=Math.floorMod(score,12);
        if(d<=4)return roll<=5?Place.SHOPHOUSE:roll==6?Place.INN:Place.HOUSING;
        return roll<=1?Place.WORKSHOP:roll==2?Place.SHOPHOUSE:Place.HOUSING;
    }
    private static Lot footprint(Cell c,Place p,Side front,long rand){
        int a=2+Math.floorMod(rand>>>8,2),b=2+Math.floorMod(rand>>>10,2);
        int x0=a,z0=b,x1=15-a,z1=15-b;
        int dx=switch(front){case WEST->x0;case EAST->x1;default->8;};
        int dz=switch(front){case SOUTH->z1;case NORTH->z0;default->8;};
        int floors=p==Place.PUBLIC_COURT||p==Place.FARM?0:p==Place.WORKSHOP||p==Place.WAREHOUSE?1:2+(Math.floorMod(rand>>>14,7)==0?1:0);
        return new Lot(c,p,x0,z0,x1,z1,front,dx,dz,3,floors);
    }
}
