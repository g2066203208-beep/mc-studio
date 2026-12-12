package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Run as a plain Java main: exercises expiry without Minecraft or graphics. */
public final class RemoteSceneExpiryCheck {
    private static void expect(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        var released=new ArrayList<String>();
        var store=new RemoteSceneStore<String>(2,10,released::add);
        var cacheData=Map.of(0L,new byte[]{1,2});
        var stamp=new RemoteSceneStore.Stamp("overworld",7L,false,6);
        var connection=new Object();
        var a=new RemoteSceneStore.Address("heaven",0,0,120);
        var b=new RemoteSceneStore.Address("overworld",0,0,120);
        store.expire(0);
        store.retain(a,connection,stamp,cacheData,"a",2);
        store.retain(b,connection,stamp,cacheData,"b",8);
        for (long now=8; now<12; ++now) store.expire(now);
        expect(released.isEmpty());
        store.expire(12);
        expect(released.equals(List.of("a")));
        expect("b".equals(store.takeMatching(b,connection,stamp,cacheData,17)));
        store.expire(18);
        expect(released.equals(List.of("a")));
        store.retain(a,connection,stamp,cacheData,"old",20);
        store.retain(a,connection,stamp,cacheData,"new",25);
        store.expire(30); // stale deadline must not destroy the replacement
        expect(released.equals(List.of("a","old")));
        store.expire(35);
        expect(released.equals(List.of("a","old","new")));
        store.retain(a,connection,stamp,cacheData,"overflow",Long.MAX_VALUE-2);
        store.expire(Long.MAX_VALUE);
        expect(released.size()==3);
        store.expire(Long.MIN_VALUE+7);
        expect(released.equals(List.of("a","old","new","overflow")));
        store.clear();
        store.expire(Long.MIN_VALUE+8);
        expect(released.size()==4);
        System.out.println("RemoteSceneExpiryCheck passed");
    }
}
