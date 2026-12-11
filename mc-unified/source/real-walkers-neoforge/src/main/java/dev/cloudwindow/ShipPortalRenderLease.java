package dev.cloudwindow;

import java.util.Objects;
import java.util.function.Function;

/** Single visible crossing, render-thread-only. No uploads or allocation until the first accepted draw. */
final class ShipPortalRenderLease<K,T> {
    private final Function<K,T> open;
    private final java.util.function.Consumer<T> close;
    private K key;
    private T held;
    private long frame,lastUsed;
    ShipPortalRenderLease(Function<K,T> open,java.util.function.Consumer<T> close){
        this.open=Objects.requireNonNull(open); this.close=Objects.requireNonNull(close);
    }
    void nextFrame(){
        frame++;
        // Tolerate one frame without a draw; discard immediately after a second idle frame.
        if(held!=null&&frame-lastUsed>2)clear();
    }
    T use(K requested){
        Objects.requireNonNull(requested);
        if(held!=null&&!requested.equals(key))clear();
        if(held==null){
            held=Objects.requireNonNull(open.apply(requested));key=requested;
        }
        lastUsed=frame;
        return held;
    }
    void clear(){
        T previous=held;held=null;key=null;
        if(previous!=null)close.accept(previous);
    }
}
