package dev.realwalkers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.phys.Vec3;

final class PixelDialogue {
    private static final ResourceLocation FONT=ResourceLocation.fromNamespaceAndPath("realwalkers","dialogue");
    private static final Style ART=Style.EMPTY.withFont(FONT);
    private PixelDialogue(){}
    static Component frame(String line,int ink){
        int width=line.codePoints().map(c->c==' '?4:c<128?6:9).sum();
        int skin=width<=61?0:width<=107?1:width<=153?2:3;
        int[] panel={76,122,168,214};
        int w=panel[skin], inset=Math.max(6,(w-width)/2);
        return Component.literal(Character.toString(0xe100+skin)).setStyle(ART)
            .append(space(inset-w-1)).append(Component.literal(line).setStyle(Style.EMPTY.withFont(ResourceLocation.withDefaultNamespace("default")).withColor(ink)))
            .append(space(Math.max(0,w-inset-width)));
    }
    private static MutableComponent space(int shift){
        var out=Component.empty().setStyle(ART);
        int n=Math.abs(shift), bit=0, base=shift<0?0xe120:0xe130;
        while(n!=0){if((n&1)!=0)out.append(Component.literal(Character.toString(base+bit)).setStyle(ART));n>>=1;bit++;}
        return out;
    }
    static Display.TextDisplay make(ServerLevel level,String line,int ink,Vec3 at){
        var text=EntityType.TEXT_DISPLAY.create(level);if(text==null)return null;
        var n=new CompoundTag();
        n.putString("text",Component.Serializer.toJson(frame(line,ink),level.registryAccess()));
        n.putString("billboard","center");n.putInt("background",0);
        n.putBoolean("shadow",true);n.putInt("line_width",280);n.putFloat("view_range",.34f);
        var light=new CompoundTag();light.putInt("block",15);light.putInt("sky",15);n.put("brightness",light);
        var transform=new CompoundTag();
        var scale=new net.minecraft.nbt.ListTag();
        for(int i=0;i<3;i++)scale.add(net.minecraft.nbt.FloatTag.valueOf(.60f));
        transform.put("scale",scale);
        var move=new net.minecraft.nbt.ListTag();for(int i=0;i<3;i++)move.add(net.minecraft.nbt.FloatTag.valueOf(0));
        transform.put("translation",move);
        for(String k:new String[]{"left_rotation","right_rotation"}){
            var rot=new net.minecraft.nbt.ListTag();for(int i=0;i<4;i++)rot.add(net.minecraft.nbt.FloatTag.valueOf(i==3?1:0));transform.put(k,rot);
        }
        n.put("transformation",transform);
        text.load(n);text.addTag("godone_ephemeral_camp_seat");text.setPos(at.x,at.y,at.z);
        return level.addFreshEntity(text)?text:null;
    }
    record Choice(Interaction hit,Display.TextDisplay text,boolean allow){
        void discard(){hit.discard();text.discard();}
        void place(Vec3 at){hit.setPos(at.x,at.y+.025,at.z);text.setPos(at.x,at.y+.10,at.z);}
    }
    static List<Choice> controls(ServerLevel level,Vec3 center,Vec3 right){
        List<Choice> list=new ArrayList<>(2);
        for(var allowed:new boolean[]{true,false}){
            var hit=EntityType.INTERACTION.create(level);if(hit==null)continue;
            var n=new CompoundTag();n.putFloat("width",.85f);n.putFloat("height",.48f);n.putBoolean("response",true);
            hit.load(n);hit.addTag("godone_ephemeral_camp_seat");
            var at=center.add(right.scale(allowed?-.57:.57));
            hit.setPos(at.x,at.y+.025,at.z);
            var t=make(level,allowed?"允许":"拒绝",allowed?0xc9ed8f:0xffb2a4,at.add(0,.1,0));
            if(t!=null&&level.addFreshEntity(hit))list.add(new Choice(hit,t,allowed));
            else if(t!=null)t.discard();
        }
        return list;
    }
}
