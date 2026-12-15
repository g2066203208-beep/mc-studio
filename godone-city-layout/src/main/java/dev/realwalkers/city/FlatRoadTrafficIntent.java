package dev.realwalkers.city;

import java.util.Objects;

/**
 * Road dispatcher/provider contract. An intent is not a spawned entity:
 * the handcart/horse-cart provider must claim both operator and vehicle before
 * dispatch accepts it. A missing provider never turns into additional walkers.
 */
public final class FlatRoadTrafficIntent {
    private FlatRoadTrafficIntent(){}
    public enum Mode { WALK, HANDCART_PUSH, HANDCART_PULL, HORSE_RIDE, HORSE_CART }
    public record Intent(String origin, String destination, Mode mode, int cargoUnits) {
        public Intent {
            if(origin==null||origin.isBlank()||destination==null||destination.isBlank()||origin.equals(destination))
                throw new IllegalArgumentException("distinct settlements required");
            Objects.requireNonNull(mode);
            if(cargoUnits<0||(mode==Mode.WALK&&cargoUnits!=0))
                throw new IllegalArgumentException("incompatible cargo");
        }
    }
    /** Capacity is based on a player's local scene, never on the entire unloaded road. */
    public enum Admission { READY, NO_PROVIDER, OUT_OF_VIEW, LOCAL_BUDGET }
    public static Admission admission(Intent trip, boolean providerAvailable,
        boolean loadedDepartureNearPlayer, int walkersNearby, int cartsNearby) {
        Objects.requireNonNull(trip);
        if(walkersNearby<0||cartsNearby<0)throw new IllegalArgumentException("negative counts");
        if(!loadedDepartureNearPlayer)return Admission.OUT_OF_VIEW;
        if(trip.mode()!=Mode.WALK&&!providerAvailable)return Admission.NO_PROVIDER;
        if(walkersNearby+cartsNearby>=4||trip.mode()!=Mode.WALK&&cartsNearby>=1)
            return Admission.LOCAL_BUDGET;
        return Admission.READY;
    }
}
