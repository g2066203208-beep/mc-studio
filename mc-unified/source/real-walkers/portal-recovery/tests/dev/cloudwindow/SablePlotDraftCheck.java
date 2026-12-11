package dev.cloudwindow;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.ChunkPos;
import java.util.BitSet;
import java.util.UUID;
public final class SablePlotDraftCheck {
    static void require(boolean v){if(!v)throw new AssertionError();}
    static CompoundTag xyz(double x,double y,double z){var t=new CompoundTag();t.putDouble("x",x);t.putDouble("y",y);t.putDouble("z",z);return t;}
    public static void main(String... args){
        var srcBits=new BitSet();srcBits.set(0);var dstBits=new BitSet();dstBits.set(0);
        var src=new SablePlotDraft.Space(101,101,3,1,srcBits);
        var dst=new SablePlotDraft.Space(101,101,3,1,dstBits);
        var original=new CompoundTag();var id=UUID.randomUUID();original.putUUID("uuid",id);
        var plot=new CompoundTag();plot.putInt("plot_x",0);plot.putInt("plot_z",0);plot.putInt("log_size",1);plot.putInt("data_version",1);
        var chunks=new CompoundTag();var chunk=new CompoundTag();var key=Long.toString(ChunkPos.asLong(0,0));chunks.put(key,chunk);plot.put("chunks",chunks);
        var be=new CompoundTag();be.putInt("x",3235);be.putInt("y",122);be.putInt("z",3234);be.putString("id","minecraft:barrel");
        var items=new ListTag();var cargo=new CompoundTag();cargo.putString("id","minecraft:amethyst_shard");cargo.putInt("count",17);items.add(cargo);be.put("Items",items);
        var entries=new ListTag();entries.add(be);chunk.put("block_entities",entries);original.put("plot",plot);
        var pose=new CompoundTag();pose.put("position",xyz(21.5,121,21.5));pose.put("rotation_point",xyz(3234,121,3234));original.put("pose",pose);
        original.put("linear_velocity",xyz(.1,1.3,.2));original.put("angular_velocity",xyz(.1,.3,.2));
        var box=new CompoundTag();for(var s:new String[]{"minX","minY","minZ","maxX","maxY","maxZ"})box.putDouble(s,121);
        original.put("world_bounds",box);var snapshot=original.copy();
        var d=SablePlotDraft.prepare(original,src,dst,false,0,192,0);
        require(d.craft().equals(id)&&d.targetPlotX()==1&&d.targetPlotZ()==0&&d.translatedBlockEntities()==1);
        var t=d.tag();var carried=t.getCompound("plot").getCompound("chunks").getCompound(key).getList("block_entities",10).getCompound(0);
        require(carried.getInt("x")==3267&&carried.getInt("z")==3234&&carried.getInt("y")==122);
        require(carried.getList("Items",10).getCompound(0).getInt("count")==17);
        require(t.getCompound("pose").getCompound("rotation_point").getDouble("x")==3266);
        require(t.getCompound("pose").getCompound("position").getDouble("y")==313);
        require(t.getCompound("linear_velocity").equals(snapshot.getCompound("linear_velocity")));
        require(t.getCompound("angular_velocity").equals(snapshot.getCompound("angular_velocity")));
        require(original.equals(snapshot)&&d.stillFree(dst,false)&&!d.stillFree(dst,true));
        dstBits.set(1);require(!d.stillFree(new SablePlotDraft.Space(101,101,3,1,dstBits),false));
        try{SablePlotDraft.prepare(original,src,dst,true,0,192,0);throw new AssertionError();}catch(IllegalArgumentException expected){}
        be.putString("id","create_aeronautics:linked_unknown");
        try{SablePlotDraft.prepare(original,src,dst,false,0,192,0);throw new AssertionError();}catch(IllegalArgumentException expected){}
        System.out.println("SablePlotDraftCheck: occupied plot skipped, cargo/pose/velocities preserved, duplicate or unknown actor refused, source unchanged.");
    }
}
