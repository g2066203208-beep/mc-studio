package dev.realwalkers;

import java.util.*;
import net.minecraft.nbt.*;

final class DivineOffices {
    static final int COUNT=36,ANGEL=0,DRAGON=1,DEMON=2;
    static final String ANGEL_ID="angel",DRAGON_ID="dragon",DEMON_ID="demon";
    static final String[] DISPLAY={"天使神","龙神"};
    final TreeMap<Integer,String> ids=new TreeMap<>(Map.of(ANGEL,ANGEL_ID,DRAGON,DRAGON_ID,DEMON,DEMON_ID));
    int index(String deity){
        if(deity!=null)for(var e:ids.entrySet())if(deity.equals(e.getValue()))return e.getKey();
        return -1;
    }
    boolean assign(int index,String deity){
        if(index<=DEMON||index>=COUNT||!DivineMeeting.label(deity)||ids.containsKey(index)||index(deity)>=0)return false;
        ids.put(index,deity);return true; // Once assigned, a seat's stable ID can never be renumbered.
    }
    int usable(String deity){int i=index(deity);return i==DEMON?-1:i;}
    void load(CompoundTag n){
        for(var raw:n.getList("Offices",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)raw;assign(row.getInt("Seat"),row.getString("Deity"));
        }
    }
    void save(CompoundTag n){
        var list=new ListTag();
        ids.forEach((i,id)->{if(i<=DEMON)return;var t=new CompoundTag();t.putInt("Seat",i);t.putString("Deity",id);list.add(t);});
        n.put("Offices",list);
    }
}
