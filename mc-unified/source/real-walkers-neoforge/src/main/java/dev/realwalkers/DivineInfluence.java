package dev.realwalkers;

import java.util.*;
import net.minecraft.nbt.*;

/** World-owned inputs. Never derive a deity's strength from the proxy's inventory, fame, or player rank. */
final class DivineInfluence {
    static final int MAX=DivineGalleryAttendance.RANK_CAPACITY;
    record Assessment(int strength,int renown,int enactments){
        Assessment{strength=Math.clamp(strength,0,100);renown=Math.clamp(renown,0,100);enactments=Math.clamp(enactments,0,20);}
        long score(){return 30L*strength+50L*renown+100L*enactments;}
    }
    final Map<String,Assessment> registered=new TreeMap<>();
    DivineInfluence(){registered.put("angel",new Assessment(0,0,0));registered.put("dragon",new Assessment(0,0,0));}
    boolean active(String id){return registered.containsKey(id);}
    boolean assess(String id,int strength,int renown){
        if(!DivineMeeting.label(id)||id.equals("demon")||!registered.containsKey(id)&&registered.size()>=MAX)return false;
        var old=registered.get(id);registered.put(id,new Assessment(strength,renown,old==null?0:old.enactments));return true;
    }
    void enacted(String id){
        var a=registered.get(id);if(a!=null)registered.put(id,new Assessment(a.strength,a.renown,a.enactments+1));
    }
    Map<String,Long> scores(){
        var out=new TreeMap<String,Long>();registered.forEach((id,a)->out.put(id,a.score()));return out;
    }
    void load(CompoundTag parent){
        for(var raw:parent.getList("DivineInfluence",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)raw;String id=row.getString("Deity");
            if(!assess(id,row.getInt("Strength"),row.getInt("Renown")))continue;
            registered.put(id,new Assessment(row.getInt("Strength"),row.getInt("Renown"),row.getInt("Enacted")));
        }
    }
    void save(CompoundTag parent){
        var rows=new ListTag();
        registered.forEach((id,a)->{var n=new CompoundTag();n.putString("Deity",id);n.putInt("Strength",a.strength);
          n.putInt("Renown",a.renown);n.putInt("Enacted",a.enactments);rows.add(n);});
        parent.put("DivineInfluence",rows);
    }
}
