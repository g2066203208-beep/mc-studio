import dev.realwalkers.transport.RoadCrowdPolicy;
import java.util.UUID;
import java.util.HashSet;
public class RoadCrowdPolicyCheck {
    public static void main(String[] args) {
        var seen=new HashSet<RoadCrowdPolicy.Gait>();
        for(int i=0;i<1000;i++){
            var id=new UUID(104,i);
            var g=RoadCrowdPolicy.gait(id);
            if(!g.equals(RoadCrowdPolicy.gait(id))||g.pace()<.76||g.pace()>.92||g.shoulder()<2.8||g.shoulder()>3.35||g.segment()<8||g.segment()>11||g.cooldown()<15||g.cooldown()>22)throw new AssertionError(g);
            seen.add(g);
        }
        if(seen.size()<950)throw new AssertionError(seen.size());
        var g=RoadCrowdPolicy.gait(new UUID(1,2));
        if(!RoadCrowdPolicy.paired(true,true,5)||RoadCrowdPolicy.paired(true,false,5)||RoadCrowdPolicy.paired(true,true,1.0)
            ||RoadCrowdPolicy.hop(g,2,true)!=0||RoadCrowdPolicy.hop(g,5,true)!=4
            ||!(RoadCrowdPolicy.pace(g,.83,false,2)<g.pace())||RoadCrowdPolicy.pace(g,.83,true,5)>.91)
            throw new AssertionError("formation or pacing");
        System.out.println("1,000 stable bounded gait profiles; transition and spacing checks passed");
    }
}
