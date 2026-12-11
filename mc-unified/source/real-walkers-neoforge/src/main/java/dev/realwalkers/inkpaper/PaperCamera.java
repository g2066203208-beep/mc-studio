package dev.realwalkers.inkpaper;

import java.util.Objects;

/** Scoped override: save once on entry and restore the user's exact previous mode on detach. */
final class PaperCamera<T> {
    private final T thirdPerson;
    private T previous;
    PaperCamera(T thirdPerson){this.thirdPerson=Objects.requireNonNull(thirdPerson);}
    T enter(T current){
        if(previous!=null)return null;
        previous=Objects.requireNonNull(current);
        return thirdPerson;
    }
    T leave(){
        var mode=previous;
        previous=null;
        return mode;
    }
}
