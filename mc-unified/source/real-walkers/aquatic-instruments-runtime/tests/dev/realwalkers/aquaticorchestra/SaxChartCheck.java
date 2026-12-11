package dev.realwalkers.aquaticorchestra;

import java.util.HashSet;
public final class SaxChartCheck {
    public static void main(String[] args) {
        var ids=new HashSet<String>();
        for(int i=0;i<4;i++)for(int midi=SaxChart.lo(i);midi<=SaxChart.hi(i);midi++)
            for(boolean soft:new boolean[]{false,true}) if(!ids.add(SaxChart.sample(i,soft,midi)))
                throw new AssertionError("duplicate sound key");
        if(ids.size()!=266)throw new AssertionError("sample map "+ids.size());
        if(SaxChart.wrap(-1)!=3||SaxChart.wrap(4)!=0)throw new AssertionError("bank rotation");
        for(int bank=0;bank<4;bank++){
            if(SaxChart.firstMissing(bank,ids::contains)!=null)throw new AssertionError("complete bank rejected");
            final String missing=SaxChart.sample(bank,true,SaxChart.hi(bank));
            if(!missing.equals(SaxChart.firstMissing(bank,n->!n.equals(missing))))
                throw new AssertionError("missing final soft sample accepted: "+missing);
        }
        if(!"saxnote.bar.m.36".equals(SaxChart.firstMissing(3,n->!n.equals("saxnote.bar.m.36"))))
            throw new AssertionError("missing independent low A accepted");
        int end=0;var tags=new HashSet<Integer>(); var fish=new HashSet<Integer>();
        for(var cue:SaxChart.CUES){
            if(cue.at()<end||cue.duration()<1||cue.fish()<0||cue.fish()>6||cue.badge()>8||cue.buttons()<1||cue.buttons()>3)
                throw new AssertionError(cue);
            if(cue.fish()>=4&&cue.badge()!=-1)throw new AssertionError("no sub-eighth badges");
            for(int i=0;i<4;i++)if(cue.midi()<SaxChart.lo(i)||cue.midi()>SaxChart.hi(i))
                throw new AssertionError("out of shared register");
            fish.add(cue.fish());if(cue.badge()>=0)tags.add(cue.badge());end=cue.at()+cue.duration();
        }
        if(tags.size()!=9||fish.size()!=7)throw new AssertionError("incomplete gesture board");
        System.out.println("Sax: 266 distinct resource IDs, four banks, nine badges, seven fish, all chart notes inside all four banks.");
    }
}
