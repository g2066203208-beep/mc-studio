package dev.realwalkers.worldgen;

import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** A small graph of town gates, a market focus and neighborhood lanes, not an axis grid. */
final class OldTownRoadPlan {
    private record Pt(int x,int z){
        Pt plus(int x,int z){return new Pt(this.x+x,this.z+z);}
    }
    private record Memo(Claim claim,long seed,int faction,boolean civic,boolean worship,boolean justice,boolean trade,boolean scenic,boolean mature,OldTownRoadPlan plan){}
    private static final ThreadLocal<Memo> CACHE=new ThreadLocal<>();
    private final Set<Pt> streets=new HashSet<>();
    private final Map<Pt,Integer> artery=new HashMap<>(), collector=new HashMap<>();
    private final Claim claim;
    private final long salt;
    final SpringLandscape landscape;
    private ForestryYard.Site timberSite;
    private boolean timberPlanned;
    ForestryYard.Site forestryYard(){
        if(!timberPlanned){timberSite=ForestryYard.find(landscape,this);timberPlanned=true;}
        return timberSite;
    }
    boolean scenery(int x,int z){return landscape!=null&&landscape.occupies(x,z);}
    final CivicHallSite hall,chapel,precinct,market,inn;
    private FoodDistrict.District food,wideFood;
    FoodDistrict.District food(long seed,int faction){
        if(food==null)food=FoodDistrict.plan(claim,this,seed,faction);
        return food;
    }
    FoodDistrict.District food(long seed,int faction,boolean wide){
        if(!wide||!claim.id().equals("realm_001"))return food(seed,faction);
        if(wideFood==null)wideFood=landscape!=null?FoodDistrict.scenic(claim,this,seed,faction):FoodDistrict.expand(claim,this,food(seed,faction));
        return wideFood;
    }

    private SpringFieldTracks springTracks, quietSpringTracks;
    SpringFieldTracks fieldTracks(long seed,int faction){
        return fieldTracks(seed,faction,false);
    }
    SpringFieldTracks fieldTracks(long seed,int faction,boolean quiet){
        if(quiet){
            if(quietSpringTracks==null)quietSpringTracks=new SpringFieldTracks(food(seed,faction,true),this,seed,true);
            return quietSpringTracks;
        }
        if(springTracks==null)springTracks=new SpringFieldTracks(food(seed,faction,true),this,seed);
        return springTracks;
    }

    static OldTownRoadPlan forClaim(Claim c,long seed,int faction){return forClaim(c,seed,faction,false);}
    static OldTownRoadPlan forClaim(Claim c,long seed,int faction,boolean civic){
        return forClaim(c,seed,faction,civic,false);
    }
    static OldTownRoadPlan forClaim(Claim c,long seed,int faction,boolean civic,boolean worship){
        return forClaim(c,seed,faction,civic,worship,false);
    }
    static OldTownRoadPlan forClaim(Claim c,long seed,int faction,boolean civic,boolean worship,boolean justice){
        return forClaim(c,seed,faction,civic,worship,justice,false);
    }
    static OldTownRoadPlan forClaim(Claim c,long seed,int faction,boolean civic,boolean worship,boolean justice,boolean trade){
        return forClaim(c,seed,faction,civic,worship,justice,trade,23);
    }
    static OldTownRoadPlan forClaim(Claim c,long seed,int faction,boolean civic,boolean worship,boolean justice,boolean trade,int revision){
        boolean scenic=revision>=24&&c.id().equals("realm_001")&&c.size()>=350;
        Memo m=CACHE.get();
        if(m!=null&&m.claim==c&&m.seed==seed&&m.faction==faction&&m.civic==civic&&m.worship==worship&&m.justice==justice&&m.trade==trade&&m.scenic==scenic&&m.mature==(revision>=25))return m.plan;
        var p=new OldTownRoadPlan(c,seed,faction,civic,worship,justice,trade,scenic,revision>=25);
        CACHE.set(new Memo(c,seed,faction,civic,worship,justice,trade,scenic,revision>=25,p));
        return p;
    }
    boolean road(int x,int z){return streets.contains(new Pt(x,z));}
    boolean trunk(int x,int z,int face){return (artery.getOrDefault(new Pt(x,z),0)&face)!=0;}
    int streetRank(int x,int z,int face){
        var pt=new Pt(x,z);
        if((artery.getOrDefault(pt,0)&face)!=0)return 4;
        return (collector.getOrDefault(pt,0)&face)!=0?3:2;
    }
    private OldTownRoadPlan(Claim c,long seed,int faction,boolean civic,boolean worship,boolean justice,boolean trade,boolean scenic,boolean mature){
        claim=c;salt=style(seed,c.centerX(),c.centerZ(),faction);
        Pt plaza=new Pt(c.centerX()>>4,c.centerZ()>>4);
        Pt[] ends={new Pt(c.minX(),plaza.z),new Pt(c.maxX(),plaza.z),
            new Pt(plaza.x,c.minZ()),new Pt(plaza.x,c.maxZ())};
        int[] faces={WEST,EAST,NORTH,SOUTH};
        int side=(int)(salt&3);
        List<List<Pt>> mains=new ArrayList<>(Arrays.asList(null,null,null,null));
        streets.add(plaza);
        for(int i=0;i<4;i++){
            if(i==side)continue;
            var path=axisPath(plaza,ends[i],i);
            if(!valid(path))path=stroke(List.of(plaza,ends[i]));
            lay(path,true);
            mains.set(i,path);
        }
        int neighbor=side<2?2+(int)(salt>>>4&1):(int)(salt>>>4&1);
        var other=mains.get(neighbor);
        Pt joint=other.get(Math.min(other.size()-3,Math.max(3,other.size()/2)));
        Pt gate=ends[side],inside=switch(faces[side]){
            case WEST->gate.plus(2,0);case EAST->gate.plus(-2,0);
            case NORTH->gate.plus(0,2);default->gate.plus(0,-2);
        };
        Pt hinge=new Pt((inside.x+joint.x)/2,(inside.z+joint.z)/2);
        var path=stroke(List.of(joint,hinge,inside,gate));
        if(!valid(path)){
            path=axisPath(plaza,gate,side);
            if(!valid(path))path=stroke(List.of(plaza,gate));
        }
        lay(path,true);
        mains.set(side,path);
        landscape=scenic?new SpringLandscape(c,seed,(x,z)->artery.containsKey(new Pt(x,z)),mature):null;
        // Short links and cul-de-sacs leave large uncut blocks for yards, groves and gardens.
        for(int ix=0;ix<2;ix++)for(int iz=2;iz<4;iz++){
            var a=mains.get(ix);var b=mains.get(iz);
            int sx=ix==0?-1:1,sz=iz==2?-1:1;
            int extentX=Math.abs(ends[ix].x-plaza.x), extentZ=Math.abs(ends[iz].z-plaza.z);
            for(int band=0;band<(scenic?2:3);band++){
                long variation=mix(salt+(ix*11+iz*7+band*31)*0x9e3779b97f4a7c15L);
                double portion=.30+.22*band;
                Pt aa=around(a,plaza.x+sx*(int)Math.round(extentX*portion),plaza.z);
                Pt bb=around(b,plaza.x,plaza.z+sz*(int)Math.round(extentZ*(portion+.04*(variation&3))));
                int ux=Math.max(2,Math.abs(aa.x-plaza.x)), vz=Math.max(2,Math.abs(bb.z-plaza.z));
                int x=plaza.x+sx*Math.min(extentX-2,ux+1+(int)(variation>>>4&1));
                int z=plaza.z+sz*Math.min(extentZ-2,vz-1+(int)(variation>>>7&3));
                Pt turn=new Pt(x,z);
                boolean through=scenic?band==0&&(variation>>>9&3)==0:(variation>>>9&3)!=0;
                List<Pt> lane=through?stroke(List.of(aa,turn,bb)):stroke(List.of(aa,turn));
                if(valid(lane)&&lane.stream().noneMatch(p->scenery(p.x,p.z))){
                    lay(lane,false);
                    if(through)tag(lane,collector);
                }
            }
        }
        hall=civic?CivicHallSite.find(c,(x,z)->scenery(x,z)||artery.containsKey(new Pt(x,z))||plaza.equals(new Pt(x,z)),
            (x,z)->streets.contains(new Pt(x,z)),salt):null;
        chapel=worship?CivicHallSite.find(c,(x,z)->scenery(x,z)||artery.containsKey(new Pt(x,z))||
            plaza.equals(new Pt(x,z))||hall!=null&&hall.owns(x,z),(x,z)->streets.contains(new Pt(x,z))&&
            (hall==null||!hall.owns(x,z)),salt^0x70fcd06a1L,3):null;
        precinct=justice?CivicHallSite.find(c,(x,z)->scenery(x,z)||artery.containsKey(new Pt(x,z))||
            plaza.equals(new Pt(x,z))||hall!=null&&hall.owns(x,z)||chapel!=null&&chapel.owns(x,z),
            (x,z)->streets.contains(new Pt(x,z))&&(hall==null||!hall.owns(x,z))&&
                (chapel==null||!chapel.owns(x,z)),salt^0x32ea785L,4):null;
        market=trade?CivicHallSite.find(c,(x,z)->scenery(x,z)||artery.containsKey(new Pt(x,z))||
            plaza.equals(new Pt(x,z))||hall!=null&&hall.owns(x,z)||chapel!=null&&chapel.owns(x,z)||
            precinct!=null&&precinct.owns(x,z),(x,z)->artery.containsKey(new Pt(x,z)),
            salt^0x20e5ba51L,c.size()>=400?4:3):null;
        if(hall!=null||chapel!=null||precinct!=null||market!=null){
            streets.removeIf(p->hall!=null&&hall.owns(p.x,p.z)||chapel!=null&&chapel.owns(p.x,p.z)||
                precinct!=null&&PrecinctBuilding.covers(precinct,p.x,p.z)||market!=null&&market.owns(p.x,p.z));
            var seen=new HashSet<Pt>();
            var queue=new ArrayDeque<Pt>();
            seen.add(plaza);queue.add(plaza);
            while(!queue.isEmpty()){
                Pt p=queue.remove();
                for(Pt n:new Pt[]{p.plus(-1,0),p.plus(1,0),p.plus(0,-1),p.plus(0,1)})
                    if(streets.contains(n)&&seen.add(n))queue.add(n);
            }
            streets.retainAll(seen);
        }
        inn=trade?CityInn.find(c,this,seed,faction):null;
    }
    private Pt around(List<Pt> path,int x,int z){
        Pt best=path.get(0);int md=Integer.MAX_VALUE;
        for(Pt p:path){
            if(edge(claim,p.x,p.z)!=0)continue;
            int d=Math.abs(p.x-x)+Math.abs(p.z-z);
            if(d<md){md=d;best=p;}
        }
        return best;
    }
    private List<Pt> axisPath(Pt center,Pt gate,int arm){
        boolean dx=center.z==gate.z;
        int distance=dx?Math.abs(gate.x-center.x):Math.abs(gate.z-center.z);
        int sign=dx?Integer.signum(gate.x-center.x):Integer.signum(gate.z-center.z);
        int polarity=((salt>>>arm)&1)==0?-1:1;
        List<Pt> points=new ArrayList<>();
        for(int r=0;r<=distance;r++){
            double t=(r-2.0)/Math.max(1,distance-4);
            double wave=t<=0||t>=1?0:Math.sin(Math.PI*t)*(0.23*distance+0.5*Math.sin(2*Math.PI*t));
            int w=(int)Math.round(polarity*wave);
            points.add(dx?center.plus(sign*r,w):center.plus(w,sign*r));
        }
        return stroke(points);
    }
    private List<Pt> stroke(List<Pt> anchors){
        var out=new ArrayList<Pt>();
        Pt now=anchors.getFirst();out.add(now);
        for(Pt to:anchors){
            Pt from=now;
            int nx=Math.abs(to.x-from.x), nz=Math.abs(to.z-from.z), ix=0,iz=0;
            while(ix<nx||iz<nz){
                if(iz==nz||ix<nx&&(ix+.5)*nz<=(iz+.5)*nx){now=now.plus(Integer.signum(to.x-from.x),0);ix++;}
                else{now=now.plus(0,Integer.signum(to.z-from.z));iz++;}
                out.add(now);
            }
        }
        return out;
    }
    private boolean valid(List<Pt> path){
        int cx=claim.centerX()>>4,cz=claim.centerZ()>>4;
        for(Pt p:path){
            if(!claim.owns(p.x,p.z)||edge(claim,p.x,p.z)!=0&&gate(claim,p.x,p.z)==0)return false;
            if(Math.abs(p.x-cx)==1&&p.z-cz==1)return false; // town hall and market keep their addresses
        }
        return true;
    }
    private static int face(Pt a,Pt b){
        return b.x<a.x?WEST:b.x>a.x?EAST:b.z<a.z?NORTH:SOUTH;
    }
    private void lay(List<Pt> path,boolean main){
        streets.addAll(path);
        if(main)tag(path,artery);
    }
    private static void tag(List<Pt> path,Map<Pt,Integer> mask){
        for(int i=1;i<path.size();i++){
            Pt a=path.get(i-1),b=path.get(i);
            mask.merge(a,face(a,b),(x,y)->x|y);
            mask.merge(b,face(b,a),(x,y)->x|y);
        }
    }
}
