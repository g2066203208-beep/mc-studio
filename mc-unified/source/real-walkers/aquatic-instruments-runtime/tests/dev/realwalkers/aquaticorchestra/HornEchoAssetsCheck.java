package dev.realwalkers.aquaticorchestra;

import java.util.ArrayList;
import java.util.List;

public final class HornEchoAssetsCheck {
    public static void main(String[] args) {
        var visited=new ArrayList<Integer>();
        if(HornEchoAssets.firstUnavailable(midi->{visited.add(midi);return true;})!=-1
            ||visited.size()!=44||visited.getFirst()!=34||visited.getLast()!=77)
            throw new AssertionError("complete recording set did not pass");
        for(int missing:List.of(34,53,77)) {
            visited.clear();
            int found=HornEchoAssets.firstUnavailable(midi->{visited.add(midi);return midi!=missing;});
            if(found!=missing||visited.getLast()!=missing)
                throw new AssertionError("missing individual recording not rejected: "+missing);
        }
        System.out.println("Horn assets: complete 44-note range accepted; missing first, middle and last notes rejected.");
    }
}
