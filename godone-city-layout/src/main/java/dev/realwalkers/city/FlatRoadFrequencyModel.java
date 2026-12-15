package dev.realwalkers.city;

import java.util.*;
import dev.realwalkers.city.FlatRoadTrafficIntent.Mode;

/** Plans numbers of departures per fixed time window, not locations or live spawn counts. */
public final class FlatRoadFrequencyModel {
    private static final int MAX_CAP=256;
    private final long seed;
    private final int windowTicks,totalCap;
    private final EnumMap<Mode,Rate> rates;
    public record Rate(double mean,double deviation,int maximum,boolean enabled) {
        public Rate {
            if(!Double.isFinite(mean)||!Double.isFinite(deviation)||mean<0||deviation<0||
                mean>MAX_CAP||deviation>MAX_CAP||maximum<0||maximum>MAX_CAP)
                throw new IllegalArgumentException("invalid frequency limits");
        }
    }
    public record Window(long ordinal,Map<Mode,Integer> planned) {}
    public FlatRoadFrequencyModel(long seed,int windowTicks,int totalCap,Map<Mode,Rate> rates){
        if(windowTicks<=0||totalCap<0||totalCap>MAX_CAP)throw new IllegalArgumentException("invalid window bounds");
        this.seed=seed;this.windowTicks=windowTicks;this.totalCap=totalCap;
        this.rates=new EnumMap<>(Mode.class);this.rates.putAll(rates);
    }
    public Window at(long gameTick,Set<Mode> availableProviders){
        long window=Math.floorDiv(gameTick,windowTicks);
        var samples=new ArrayList<Mode>();
        for(var mode:Mode.values()){
            var r=rates.get(mode);
            if(r==null||!r.enabled||!availableProviders.contains(mode))continue;
            Random rng=new Random(mix(seed^mix(window)^mix(mode.ordinal()+1)));
            long count=Math.round(r.mean+r.deviation*rng.nextGaussian());
            int n=(int)Math.max(0,Math.min(r.maximum,count));
            for(int i=0;i<n;i++) samples.add(mode);
        }
        if(samples.size()>totalCap)Collections.shuffle(samples,new Random(mix(seed^window^0xbb67ae8584caa73bL)));
        var result=new EnumMap<Mode,Integer>(Mode.class);
        for(var mode:Mode.values())result.put(mode,0);
        for(int i=0;i<Math.min(samples.size(),totalCap);i++)result.merge(samples.get(i),1,Integer::sum);
        return new Window(window,Collections.unmodifiableMap(result));
    }
    /** Separate actual departures from attempted/planned counts at call sites. */
    public static void observe(Map<Mode,Map<Integer,Long>> histogram,Map<Mode,Integer> completedWindow){
        for(var kind:Mode.values()){
            int count=completedWindow.getOrDefault(kind,0);
            if(count<0)throw new IllegalArgumentException("invalid observed count");
            histogram.computeIfAbsent(kind,k->new TreeMap<>()).merge(count,1L,Long::sum);
        }
    }
    private static long mix(long bits){
        bits=(bits^(bits>>>30))*0xbf58476d1ce4e5b9L;
        bits=(bits^(bits>>>27))*0x94d049bb133111ebL;
        return bits^(bits>>>31);
    }
}
