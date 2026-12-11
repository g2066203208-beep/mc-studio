package dev.cloudwindow;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

import java.util.BitSet;
import java.util.UUID;

/** Read-only preflight for the Sable 2.0.6 vanilla-cargo subset. Never allocates, unloads or publishes a craft. */
public final class SablePlotDraft {
    public record Space(int originX,int originZ,int logSide,int logPlot,BitSet occupied){
        public Space{
            if(logSide<0||logSide>13||logPlot<0||logPlot>8)throw new IllegalArgumentException("unknown plot geometry");
            occupied=(BitSet)occupied.clone();
        }
        public boolean free(int x,int z){
            int side=1<<logSide;
            return x>=0&&z>=0&&x<side&&z<side&&!occupied.get(x+(z<<logSide));
        }
        int blockX(int x){return Math.multiplyExact(Math.addExact(originX,x),16<<logPlot);}
        int blockZ(int z){return Math.multiplyExact(Math.addExact(originZ,z),16<<logPlot);}
        @Override public BitSet occupied(){return (BitSet)occupied.clone();}
    }
    public record Draft(UUID craft,int targetPlotX,int targetPlotZ,int translatedBlockEntities,int translatedTicks,CompoundTag tag){
        public Draft{tag=tag.copy();}
        @Override public CompoundTag tag(){return tag.copy();}
        public boolean stillFree(Space live,boolean idAlreadyInDestination){
            return !idAlreadyInDestination&&live.free(targetPlotX,targetPlotZ);
        }
    }
    public static Draft prepare(CompoundTag current,Space source,Space target,boolean idAlreadyInDestination,
                                double worldDx,double worldDy,double worldDz){
        require(!idAlreadyInDestination,"duplicate craft identity in destination");
        require(current.hasUUID("uuid")&&source.logPlot==target.logPlot,"identity or plot format mismatch");
        Tag links=current.get("loading_dependencies");
        require(links==null||(links instanceof net.minecraft.nbt.ListTag list&&list.isEmpty()),"linked craft must transfer as one group");
        require(!current.contains("user_data")||current.getCompound("user_data").isEmpty(),"unverified custom craft data");
        require(Double.isFinite(worldDx)&&Double.isFinite(worldDy)&&Double.isFinite(worldDz),"nonfinite position");
        var draft=current.copy();
        var plot=draft.getCompound("plot");
        require(plot.contains("plot_x",Tag.TAG_INT)&&plot.contains("plot_z",Tag.TAG_INT)
            &&plot.getInt("log_size")==source.logPlot&&plot.getInt("data_version")==1,"unknown Sable format");
        int fromX=plot.getInt("plot_x"),fromZ=plot.getInt("plot_z");
        var sourceBits=source.occupied;
        int size=1<<source.logSide;
        require(fromX>=0&&fromZ>=0&&fromX<size&&fromZ<size&&sourceBits.get(fromX+(fromZ<<source.logSide)),
            "source craft plot not occupied");
        int slot=target.occupied.nextClearBit(0),span=1<<target.logSide;
        require(slot<span*span,"destination plots exhausted");
        int destX=slot&(span-1),destZ=slot>>target.logSide;
        int ox=source.blockX(fromX),oz=source.blockZ(fromZ);
        int dx=Math.subtractExact(target.blockX(destX),ox),dz=Math.subtractExact(target.blockZ(destZ),oz);
        int cells=16<<source.logPlot;
        var chunks=plot.getCompound("chunks");
        require(!chunks.isEmpty(),"empty craft plot");
        int blockEntities=0,ticks=0;
        for(String key:chunks.getAllKeys()){
            ChunkPos local=new ChunkPos(Long.parseLong(key));
            require(local.x>=0&&local.z>=0&&local.x<(1<<source.logPlot)&&local.z<(1<<source.logPlot),"chunk outside source plot");
            var chunk=chunks.getCompound(key);
            for(String unsupported:new String[]{"attachments","neoforge:attachments","ForgeCaps","entities","structures","Structures"}){
                var value=chunk.get(unsupported);
                require(value==null||value instanceof CompoundTag c&&c.isEmpty(),"unsupported chunk payload: "+unsupported);
            }
            for(String list:new String[]{"block_entities","block_ticks","fluid_ticks"}){
                if(chunk.contains(list))require(chunk.contains(list,Tag.TAG_LIST),"invalid plot list: "+list);
                var rows=chunk.getList(list,Tag.TAG_COMPOUND);
                for(int i=0;i<rows.size();i++){
                    var t=rows.getCompound(i);
                    require(t.contains("x",Tag.TAG_INT)&&t.contains("y",Tag.TAG_INT)&&t.contains("z",Tag.TAG_INT),
                        "plot member has no absolute block coordinates");
                    if(list.equals("block_entities")){
                        String id=t.getString("id");
                        require(id.equals("minecraft:barrel")||id.equals("minecraft:chest")||id.equals("minecraft:trapped_chest"),
                            "no relocation adapter for "+id);
                        blockEntities++;
                    }else ticks++;
                    int x=t.getInt("x"),z=t.getInt("z");
                    require(x>=ox&&x<(long)ox+cells&&z>=oz&&z<(long)oz+cells,"plot member belongs to another plot");
                    t.putInt("x",Math.addExact(x,dx));t.putInt("z",Math.addExact(z,dz));
                }
            }
        }
        plot.putInt("plot_x",destX);plot.putInt("plot_z",destZ);
        var pose=draft.getCompound("pose");
        offset(pose.getCompound("position"),worldDx,worldDy,worldDz,"x","y","z");
        offset(pose.getCompound("rotation_point"),dx,0,dz,"x","y","z");
        var bounds=draft.getCompound("world_bounds");
        offset(bounds,worldDx,worldDy,worldDz,"minX","minY","minZ");
        offset(bounds,worldDx,worldDy,worldDz,"maxX","maxY","maxZ");
        // Orientation, positions relative to the plot, block contents and explicit velocity tags are copied intact.
        return new Draft(draft.getUUID("uuid"),destX,destZ,blockEntities,ticks,draft);
    }
    private static void offset(CompoundTag t,double x,double y,double z,String a,String b,String c){
        for(String k:new String[]{a,b,c})require(t.contains(k,Tag.TAG_ANY_NUMERIC)&&Double.isFinite(t.getDouble(k)),"missing pose or bounds");
        t.putDouble(a,t.getDouble(a)+x);t.putDouble(b,t.getDouble(b)+y);t.putDouble(c,t.getDouble(c)+z);
    }
    private static void require(boolean allowed,String reason){if(!allowed)throw new IllegalArgumentException(reason);}
    private SablePlotDraft(){}
}
