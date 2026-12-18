package dev.realwalkers;

/** Pure inventory admission policy; moving stock or changing a ticket is the caller's responsibility. */
final class InnDemand {
    private InnDemand(){}
    static boolean fits(int[] available,int[] wanted,int fuel){
        if(available.length!=wanted.length||fuel<0)return false;
        int remaining=fuel;
        for(int i=0;i<wanted.length;i++){
            if(wanted[i]<0||wanted[i]>available[i]||wanted[i]>remaining)return false;
            remaining-=wanted[i];
        }
        return true;
    }
}
