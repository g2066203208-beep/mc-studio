package dev.realwalkers.worldgen;

import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Standard client walking and view input only; never assigns player positions. */
@EventBusSubscriber(modid="realwalkers", value=Dist.CLIENT)
public final class QichengWallCourseClient {
    private static int dest=1;
    private static boolean hadControl;
    private static final java.nio.file.Path CLIENT_TRACE=java.nio.file.Path.of("qicheng-wall-client.tsv");
    private static int samples;
    @SubscribeEvent public static void tick(ClientTickEvent.Pre event){
        if(!Boolean.getBoolean("realwalkers.qichengWallCourse"))return;
        var mc=Minecraft.getInstance();
        var p=mc.player;
        boolean active=p!=null&&mc.hasSingleplayerServer()&&mc.screen==null&&
            Files.isRegularFile(QichengWallCourse.START)&&!Files.exists(QichengWallCourse.COMPLETE)&&
            !Files.exists(QichengWallCourse.FAIL)&&QichengWallCourse.corners.size()==9&&dest<9;
        if(!active){if(hadControl){mc.options.keyUp.setDown(false);hadControl=false;}return;}
        // Local positions are observed each game tick. Server can legitimately process
        // several vanilla packets together after loading sections; this detects client jumps.
        try{
            var v=p.position();
            String row=(++samples)+"\t"+v.x+"\t"+v.y+"\t"+v.z+"\t"+p.onGround()+"\n";
            Files.writeString(CLIENT_TRACE,row,java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);
        }catch(java.io.IOException e){
            mc.options.keyUp.setDown(false);hadControl=false;return;
        }
        var q=QichengWallCourse.corners.get(dest);
        double dx=q.getX()+.5-p.getX(),dz=q.getZ()+.5-p.getZ();
        if(Math.hypot(dx,dz)<.57){
            if(++dest>=9){mc.options.keyUp.setDown(false);hadControl=false;return;}
            q=QichengWallCourse.corners.get(dest);
            dx=q.getX()+.5-p.getX();dz=q.getZ()+.5-p.getZ();
        }
        p.setYRot((float)(Math.toDegrees(Math.atan2(dz,dx))-90));
        p.setXRot(8);
        mc.options.keyUp.setDown(true);
        hadControl=true;
    }
}
