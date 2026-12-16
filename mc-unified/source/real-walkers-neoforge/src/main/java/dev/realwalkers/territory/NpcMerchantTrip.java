package dev.realwalkers.territory;

import java.util.*;

/** Common city-to-city trade lifecycle. Only native observations/receipts advance jobs. */
public final class NpcMerchantTrip {
    private NpcMerchantTrip(){}
    public enum Phase { RESERVE_SOURCE, LOAD_OUTBOUND, LEAVE_SOURCE_DOCK, DRIVE_TO_RECEIVER_STAGING, RESERVE_RECEIVER,
        DRIVE_TO_RECEIVER_DOCK, UNLOAD, LOAD_BACKHAUL, LEAVE_RECEIVER_DOCK, RETURN_TO_SOURCE_STAGING,
        RESERVE_HOME_DOCK, DRIVE_HOME_DOCK, UNLOAD_BACKHAUL, PARK_HOME, DISPATCH_COMPLETE, HOLD_OFF_ROAD }
    public enum Action { CLAIM, LOAD, DRIVE, UNLOAD, RELEASE, AWAIT, FINISHED }
    public record Hub(String city,String warehouse,String dock,String offRoadStaging,String outbound){
        public Hub{
            var s=List.of(city,warehouse,dock,offRoadStaging,outbound);
            if(s.stream().anyMatch(String::isBlank)||Set.of(dock,offRoadStaging,outbound).size()!=3)
                throw new IllegalArgumentException("terminal needs separate dock, staging and egress");
        }
    }
    public record Consignment(String item,int count){
        public Consignment{if(item==null||!item.matches("[a-z0-9_]+:[a-z0-9_./-]+")||count<1||count>512)
            throw new IllegalArgumentException("invalid cargo");}
    }
    public record Route(UUID id,UUID wagon,UUID driver,Hub source,Hub receiver,Consignment outbound,Consignment backhaul){
        public Route{
            Objects.requireNonNull(id);Objects.requireNonNull(wagon);Objects.requireNonNull(driver);
            Objects.requireNonNull(outbound);Objects.requireNonNull(source);Objects.requireNonNull(receiver);
            if(source.city.equals(receiver.city))throw new IllegalArgumentException("two distinct cities required");
        }
    }
    /** Persist phase and revision; a repeated old native receipt cannot advance a later phase. */
    public record State(Phase phase,long revision,boolean backhaulLoaded){
        public State {Objects.requireNonNull(phase);if(revision<0)throw new IllegalArgumentException("revision");}
        public static State start(){return new State(Phase.RESERVE_SOURCE,0,false);}
    }
    public record Testimony(UUID trip,UUID wagon,UUID driver,long revision,String physicalPlace,
        boolean stationary,boolean offCarriageway,boolean mountedDriver,boolean safeDistinctExit,
        boolean ownsDock,boolean noReturnStock,Receipt transferred){
        public Testimony{
            Objects.requireNonNull(trip);Objects.requireNonNull(wagon);Objects.requireNonNull(driver);
            Objects.requireNonNull(physicalPlace);
        }
    }
    public record Receipt(UUID trip,long revision,String warehouse,Action action,Consignment actual){
        public Receipt {Objects.requireNonNull(trip);Objects.requireNonNull(warehouse);Objects.requireNonNull(actual);
            if(action!=Action.LOAD&&action!=Action.UNLOAD)throw new IllegalArgumentException("not a transfer");}
    }
    public record Decision(State state,Action action,String target,Consignment goods){}
    public static Decision next(Route r,State s,Testimony t){
        boolean same=t!=null&&r.id.equals(t.trip)&&r.wagon.equals(t.wagon)&&r.driver.equals(t.driver)&&s.revision==t.revision;
        var home=r.source;var away=r.receiver;
        return switch(s.phase){
            case RESERVE_SOURCE -> same&&t.ownsDock ? advance(s,Phase.LOAD_OUTBOUND,Action.LOAD,home.warehouse,r.outbound)
                        : stay(s,Action.CLAIM,home.dock,null);
            case LOAD_OUTBOUND -> atDock(same,t,home)&&verify(r,s,t,home,r.outbound,Action.LOAD)
                        ? advance(s,Phase.LEAVE_SOURCE_DOCK,Action.DRIVE,home.outbound,null)
                        : stay(s,Action.LOAD,home.warehouse,r.outbound);
            case LEAVE_SOURCE_DOCK -> same&&t.mountedDriver&&t.physicalPlace.equals(home.outbound)&&t.safeDistinctExit
                        ? advance(s,Phase.DRIVE_TO_RECEIVER_STAGING,Action.RELEASE,home.dock,null)
                        : stay(s,Action.DRIVE,home.outbound,null);
            case DRIVE_TO_RECEIVER_STAGING -> atStaging(same,t,away)
                        ? advance(s,Phase.RESERVE_RECEIVER,Action.CLAIM,away.dock,null)
                        : stay(s,Action.DRIVE,away.offRoadStaging,null);
            case RESERVE_RECEIVER -> atStaging(same,t,away)&&t.ownsDock&&t.safeDistinctExit
                        ? advance(s,Phase.DRIVE_TO_RECEIVER_DOCK,Action.DRIVE,away.dock,null)
                        : stay(s,Action.CLAIM,away.dock,null);
            case DRIVE_TO_RECEIVER_DOCK -> atDock(same,t,away)
                        ? advance(s,Phase.UNLOAD,Action.UNLOAD,away.warehouse,r.outbound)
                        : stay(s,Action.DRIVE,away.dock,null);
            case UNLOAD -> atDock(same,t,away)&&verify(r,s,t,away,r.outbound,Action.UNLOAD)
                        ? advance(s,Phase.LOAD_BACKHAUL,Action.LOAD,away.warehouse,r.backhaul)
                        : stay(s,Action.UNLOAD,away.warehouse,r.outbound);
            case LOAD_BACKHAUL -> {
                if(!atDock(same,t,away))yield stay(s,Action.AWAIT,away.dock,null);
                if(r.backhaul==null||t.noReturnStock)
                    yield advance(s,Phase.LEAVE_RECEIVER_DOCK,Action.DRIVE,away.outbound,null);
                if(verify(r,s,t,away,r.backhaul,Action.LOAD))
                    yield advance(new State(s.phase,s.revision,true),Phase.LEAVE_RECEIVER_DOCK,Action.DRIVE,away.outbound,null);
                yield stay(s,Action.LOAD,away.warehouse,r.backhaul);
            }
            case LEAVE_RECEIVER_DOCK -> same&&t.mountedDriver&&t.physicalPlace.equals(away.outbound)&&t.safeDistinctExit
                        ? advance(s,Phase.RETURN_TO_SOURCE_STAGING,Action.RELEASE,away.dock,null)
                        : stay(s,Action.DRIVE,away.outbound,null);
            case RETURN_TO_SOURCE_STAGING -> atStaging(same,t,home)
                        ? advance(s,Phase.RESERVE_HOME_DOCK,Action.CLAIM,home.dock,null)
                        : stay(s,Action.DRIVE,home.offRoadStaging,null);
            case RESERVE_HOME_DOCK -> atStaging(same,t,home)&&t.ownsDock&&t.safeDistinctExit
                        ? advance(s,Phase.DRIVE_HOME_DOCK,Action.DRIVE,home.dock,null)
                        : stay(s,Action.CLAIM,home.dock,null);
            case DRIVE_HOME_DOCK -> atDock(same,t,home)
                        ? advance(s,s.backhaulLoaded?Phase.UNLOAD_BACKHAUL:Phase.PARK_HOME,
                            s.backhaulLoaded?Action.UNLOAD:Action.DRIVE,s.backhaulLoaded?home.warehouse:home.offRoadStaging,s.backhaulLoaded?r.backhaul:null)
                        : stay(s,Action.DRIVE,home.dock,null);
            case UNLOAD_BACKHAUL -> atDock(same,t,home)&&verify(r,s,t,home,r.backhaul,Action.UNLOAD)
                        ? advance(s,Phase.PARK_HOME,Action.DRIVE,home.offRoadStaging,null)
                        : stay(s,Action.UNLOAD,home.warehouse,r.backhaul);
            case PARK_HOME -> atStaging(same,t,home)?advance(s,Phase.DISPATCH_COMPLETE,Action.RELEASE,home.dock,null)
                        : stay(s,Action.DRIVE,home.offRoadStaging,null);
            case DISPATCH_COMPLETE -> stay(s,Action.FINISHED,home.city,null);
            case HOLD_OFF_ROAD -> stay(s,Action.AWAIT,away.offRoadStaging,null);
        };
    }
    private static boolean atDock(boolean id,Testimony t,Hub h){
        return id&&t.stationary&&t.offCarriageway&&t.mountedDriver&&t.ownsDock&&t.physicalPlace.equals(h.dock);
    }
    private static boolean atStaging(boolean id,Testimony t,Hub h){
        return id&&t.stationary&&t.offCarriageway&&t.mountedDriver&&t.physicalPlace.equals(h.offRoadStaging);
    }
    private static boolean verify(Route r,State s,Testimony t,Hub h,Consignment c,Action a){
        var v=t.transferred;
        return c!=null&&v!=null&&r.id.equals(v.trip)&&s.revision==v.revision&&h.warehouse.equals(v.warehouse)&&a==v.action&&c.equals(v.actual);
    }
    private static Decision stay(State s,Action a,String dst,Consignment c){return new Decision(s,a,dst,c);}
    private static Decision advance(State s,Phase p,Action a,String dst,Consignment c){
        return new Decision(new State(p,Math.addExact(s.revision,1),s.backhaulLoaded),a,dst,c);
    }
}
