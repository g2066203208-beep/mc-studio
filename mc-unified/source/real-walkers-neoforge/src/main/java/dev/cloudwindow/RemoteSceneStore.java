package dev.cloudwindow;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Small render-thread cache of detached preview windows. Coordinates are never
 * global: the address contains the dimension, first chunk X/Z and anchor Y.
 * A cached model only returns when the fresh authoritative chunk bytes and
 * dimension metadata are identical. Adopted worlds must never be put here.
 */
final class RemoteSceneStore<T> {
    record Address(String dimension,int cx,int cz,int anchorY){}
    record Stamp(String dimensionType,long biomeSeed,boolean flat,int viewDistance){}
    private record Entry<T>(Object connection,Stamp stamp,Map<Long,byte[]> payloads,T scene,long expires){}
    private final LinkedHashMap<Address,Entry<T>> cached=new LinkedHashMap<>(4,.75f,true);
    private final int max;
    private final long ttl;
    private long nextExpiry;
    private boolean hasExpiry;
    private final Consumer<T> disposer;

    RemoteSceneStore(int max,long ttl,Consumer<T> disposer){
        this.max=max;this.ttl=ttl;this.disposer=disposer;
    }
    void retain(Address at,Object connection,Stamp stamp,Map<Long,byte[]> immutablePayloads,T scene,long now){
        long expiry=now+ttl;
        var previous=cached.put(at,new Entry<>(connection,stamp,Map.copyOf(immutablePayloads),scene,expiry));
        trackExpiry(expiry);
        if(previous!=null)disposer.accept(previous.scene);
        while(cached.size()>max){
            var oldest=cached.pollFirstEntry();
            disposer.accept(oldest.getValue().scene);
        }
    }
    T takeMatching(Address at,Object connection,Stamp stamp,Map<Long,byte[]> fresh,long now){
        expire(now);
        var previous=cached.remove(at);
        if(cached.isEmpty())hasExpiry=false;
        if(previous==null)return null;
        if(previous.connection==connection&&previous.stamp.equals(stamp)&&samePayloads(previous.payloads,fresh))
            return previous.scene;
        disposer.accept(previous.scene);
        return null;
    }
    void expire(long now){
        // Called from every render frame. A closed/empty gate or pending deadline visits no entries.
        if(!hasExpiry||now-nextExpiry<0)return;
        hasExpiry=false;
        Iterator<Entry<T>> it=cached.values().iterator();
        while(it.hasNext()){
            var entry=it.next();
            if(now-entry.expires>=0){
                it.remove();
                disposer.accept(entry.scene);
            }else trackExpiry(entry.expires);
        }
    }
    private void trackExpiry(long expiry){
        if(!hasExpiry||expiry-nextExpiry<0)nextExpiry=expiry;
        hasExpiry=true;
    }
    void clear(){
        for(var entry:cached.values())disposer.accept(entry.scene);
        cached.clear();
        hasExpiry=false;
    }
    private static boolean samePayloads(Map<Long,byte[]> a,Map<Long,byte[]> b){
        if(a.size()!=b.size())return false;
        for(var check:a.entrySet())if(!Arrays.equals(check.getValue(),b.get(check.getKey())))return false;
        return true;
    }
}
