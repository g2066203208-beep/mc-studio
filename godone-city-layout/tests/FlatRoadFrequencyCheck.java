find: ‘/tmp/codex-daemon-1000’: Permission denied
import dev.realwalkers.city.*;
import static dev.realwalkers.city.FlatRoadTrafficIntent.Mode.*;
import java.util.*;
class FlatRoadFrequencyCheck {
 public static void main(String[] a) {
    long seed=4872031L;int ticks=1200,n=10000;
    var rate=new FlatRoadFrequencyModel.Rate(6,1.4,12,true);
    var model=new FlatRoadFrequencyModel(seed,ticks,12,Map.of(WALK,rate,HANDCART_PUSH,rate));
    var cap=new FlatRoadFrequencyModel(seed,ticks,3,Map.of(WALK,rate,HANDCART_PUSH,rate));
    var hist=new EnumMap<FlatRoadTrafficIntent.Mode,Map<Integer,Long>>(FlatRoadTrafficIntent.Mode.class);
    long sum=0,squares=0;
    for(int i=0;i<n;i++){
      long tick=i*(long)ticks;
      var w=model.at(tick,Set.of(WALK));
      assert model.at(tick+ticks-1,Set.of(WALK)).equals(w);
      int x=w.planned().get(WALK);
      assert x>=0&&x<=12&&w.planned().get(HANDCART_PUSH)==0;
      assert cap.at(tick,Set.of(WALK,HANDCART_PUSH)).planned().values().stream().mapToInt(Integer::intValue).sum()<=3;
      sum+=x;squares+=x*x;
      FlatRoadFrequencyModel.observe(hist,w.planned());
    }
    double mean=sum/(double)n, deviation=Math.sqrt(squares/(double)n-mean*mean);
    assert Math.abs(mean-6)<.06;
    assert Math.abs(deviation-1.4)<.12;
    assert hist.get(HANDCART_PUSH).get(0)==10000L;
    System.out.printf("seed=%d windows=%d mean=%.4f sigma=%.4f WALK hist=%s PUSH(unsupported)=%s%n",seed,n,mean,deviation,hist.get(WALK),hist.get(HANDCART_PUSH));
 }
}
