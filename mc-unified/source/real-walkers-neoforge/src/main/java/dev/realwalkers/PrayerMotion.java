package dev.realwalkers;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Shared prayer pose for the vanilla humanoid rig, independent of optional animation packs. */
public final class PrayerMotion {
    private static final KeyMapping PRAY=new KeyMapping("祈祷动作",InputConstants.Type.KEYSYM,75,"Real Walkers");
    private static LocalPlayer praying;
    private static long started;
    private PrayerMotion(){}

    private static float ease(float t){
        float a=Math.max(0f,Math.min(1f,t));
        return a*a*(3f-2f*a);
    }
    static void apply(HumanoidModel<?> model,float t){
        float hands=ease(t/10f)*ease((54f-t)/12f);
        float bow=ease((t-8f)/12f)*ease((48f-t)/10f);
        float breath=(float)Math.sin((t-18f)*.21f)*.022f*bow;
        model.rightArm.xRot=(-1.14f+breath)*hands;
        model.leftArm.xRot=(-1.14f+breath)*hands;
        model.rightArm.yRot=-.47f*hands;
        model.leftArm.yRot=.47f*hands;
        model.rightArm.zRot=-.04f*hands;
        model.leftArm.zRot=.04f*hands;
        model.head.xRot=.54f*bow+breath;
        model.head.yRot*=1f-bow;
        model.body.xRot=.10f*bow;
    }
    public static void applyPlayer(HumanoidModel<?> model,LocalPlayer player,float partial){
        if(player!=praying)return;
        var age=player.level().getGameTime()-started;
        if(age>=0&&age<SocialGesture.PRAY.ticks)apply(model,age+partial);
    }
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent event){event.register(PRAY);}
    }
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
    public static final class Input {
        @SubscribeEvent public static void tick(ClientTickEvent.Post event){
            var mc=Minecraft.getInstance();var p=mc.player;
            if(praying!=p||p!=null&&(!eligible(p)||p.level().getGameTime()-started>=SocialGesture.PRAY.ticks))praying=null;
            while(PRAY.consumeClick()){
                if(mc.screen==null&&p!=null&&eligible(p)&&praying==null){
                    praying=p;started=p.level().getGameTime();
                }
            }
        }
    }
    private static boolean eligible(LocalPlayer p){
        return p.isAlive()&&p.onGround()&&!p.isPassenger()&&!p.isSpectator()&&
            !p.isUsingItem()&&!p.swinging&&Math.abs(p.input.forwardImpulse)+Math.abs(p.input.leftImpulse)<.01f;
    }
}
