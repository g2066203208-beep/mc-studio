package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.realwalkers.aquaticorchestra.piano.PianoFish;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT)
public final class SaxClient {
    private static final ResourceLocation TAGS=id("performance/cue-tags.png");
    private static final double LEAD=39, TRAVEL=.054, Z=2.38, RULER=.060;
    private static int tracedCue=-1;
    private static final boolean TRACE=Boolean.getBoolean("aquaticorchestra.saxTrace");
    private static boolean playing,manual,chart=true,waiting,released,spent;
    private static int voice=1,hits,cue=-1,lastMask,soundMask,soundMidi=-1;
    private static final SaxManualInput FINGERS=new SaxManualInput();
    private static long start;
    private static float yaw,pitch,hitYaw,hitPitch;
    private static Object level;
    private static Object instrument;
    private static Voice audio;
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath(AquaticOrchestra.ID,s);}
    static boolean held(ItemStack item){
        return BuiltInRegistries.ITEM.getKey(item.getItem()).equals(id("saxophone"));
    }
    static boolean manualInputActive(){
        var m=Minecraft.getInstance();
        return playing&&manual&&m.level!=null&&m.level==level&&m.player!=null&&m.screen==null&&m.isWindowActive()
                &&m.player.isAlive()&&!m.player.isSpectator()&&instrument==m.player.getMainHandItem();
    }
    static boolean manualFingerAvailable(int i){return i!=SaxFingering.Key.LOW_A.ordinal()||voice==3;}
    private static boolean recordingAvailable(Minecraft m,String recording) {
        var event=m.getSoundManager().getSoundEvent(id(recording));
        return event!=null&&event.getWeight()>0
            &&m.getResourceManager().getResource(id("sounds/sax/"+recording.substring("saxnote.".length())+".ogg")).isPresent();
    }
    private static boolean bankAvailable(Minecraft m,int bank) {
        String missing=SaxChart.firstMissing(bank,key->recordingAvailable(m,key));
        if(missing==null)return true;
        notice(m,SaxChart.LABELS[bank]+"萨克斯缺少实录音源："+missing.substring("saxnote.".length()));
        if(TRACE)System.out.println("AQUA_SAX bank-refused missing="+missing);
        return false;
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre e){
        var m=Minecraft.getInstance();
        if(m.player==null||m.level==null||m.screen!=null||m.player.isSpectator())return;
        if(playing&&level==m.level){
            if(e.getButton()<=1)e.setCanceled(true);
            if(e.getButton()==2&&e.getAction()==GLFW.GLFW_PRESS){e.setCanceled(true);close(m);}
        } else if(e.getButton()==1&&e.getAction()==GLFW.GLFW_PRESS&&held(m.player.getMainHandItem())&&
                m.hitResult!=null&&m.hitResult.getType()==HitResult.Type.MISS){
            e.setCanceled(true);
            if(!bankAvailable(m,voice))return;
            level=m.level;instrument=m.player.getMainHandItem();
            playing=true;manual=Screen.hasAltDown();chart=!manual&&!Screen.hasShiftDown();
            SaxKeyBindings.clear();FINGERS.reset();
            if(manual)KeyMapping.releaseAll();
            waiting=true;released=false;spent=false;lastMask=0;
            hits=0;cue=-1;tracedCue=-1; start=m.level.getGameTime();
            yaw=m.player.getYRot();pitch=m.player.getXRot();
            if(TRACE)System.out.println("AQUA_SAX open chart="+chart+" manual="+manual);
        }
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){
        var m=Minecraft.getInstance();
        if(!playing||m.screen!=null||e.getScrollDeltaY()==0)return;
        e.setCanceled(true);
        int candidate=SaxChart.wrap(voice+(e.getScrollDeltaY()>0?1:-1));
        if(!bankAvailable(m,candidate))return;
        voice=candidate;
        stopAudio(m);spent=true;cue=-1;
        if(manual){SaxKeyBindings.clear();FINGERS.reset();released=false;}
        if(TRACE)System.out.println("AQUA_SAX bank "+SaxChart.VOICES[voice]);
    }
    private static int mask(Minecraft m){
        long w=m.getWindow().getWindow();
        return (GLFW.glfwGetMouseButton(w,0)==GLFW.GLFW_PRESS?1:0)|
               (GLFW.glfwGetMouseButton(w,1)==GLFW.GLFW_PRESS?2:0);
    }
    private static void notice(Minecraft m,String text){
        if(m.player!=null)m.player.displayClientMessage(Component.literal(text),true);
    }
    private static void close(Minecraft m){
        stopAudio(m);playing=false;manual=false;level=null;instrument=null;cue=-1;
        SaxKeyBindings.clear();FINGERS.reset();
        if(TRACE)System.out.println("AQUA_SAX close hits="+hits);
    }
    private static void stopAudio(Minecraft m){
        if(audio!=null){m.getSoundManager().stop(audio);audio=null;soundMidi=-1;if(TRACE)System.out.println("AQUA_SAX release");}
    }
    private static boolean play(Minecraft m,int midi,boolean soft,int buttons){
        String key=SaxChart.sample(voice,soft,midi);
        if(!recordingAvailable(m,key))return false;
        soundMask=buttons;soundMidi=midi;
        audio=new Voice(m,key);m.getSoundManager().play(audio);
        hitYaw=m.player.getYRot();hitPitch=m.player.getXRot();
        if(TRACE)System.out.println("AQUA_SAX pitch="+midi+" bank="+SaxChart.VOICES[voice]+" soft="+soft);
        return true;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        if(!playing)return;
        var m=Minecraft.getInstance();
        if(m.level==null||m.level!=level||m.player==null||!m.player.isAlive()||
           m.player.isSpectator()||instrument!=m.player.getMainHandItem()){close(m);return;}
        if(m.screen!=null||!m.isWindowActive()){
            stopAudio(m);spent=true;
            if(manual){SaxKeyBindings.clear();FINGERS.reset();released=false;}
            return;
        }
        long age=m.level.getGameTime()-start;
        if(chart&&age>463){notice(m,"萨克斯 • "+hits+"/"+SaxChart.CUES.size());close(m);return;}
        int now=mask(m);
        if(!released){released=now==0;return;}
        boolean press=now!=0 && now!=lastMask;
        if(now==0)spent=false;
        int target= -1;
        if(manual){
            int fingerBits=SaxKeyBindings.fingers();
            int midi=FINGERS.select(voice,fingerBits);
            // Starting note must match the keys actually down now, not the
            // debounce state from the previous note while fingers relocate.
            if((now&1)==0||midi<0){stopAudio(m);}
            else if(soundMidi!=midi&&SaxFingering.keys(voice,midi)==fingerBits){
                stopAudio(m);play(m,midi,(now&2)!=0,now);
            }
        }else if(chart){
            for(int i=0;i<SaxChart.CUES.size();i++){
                SaxChart.Cue c=SaxChart.CUES.get(i);
                if(age>=c.at()-2&&age<=c.at()+3){
                    target=i;
                    if(TRACE&&tracedCue!=i){
                        tracedCue=i;
                        System.out.println("AQUA_SAX window="+i+" buttons="+c.buttons()+" midi="+c.midi()+" age="+age);
                    }
                    break;
                }
            }
            if(audio!=null&&(now & soundMask)!=soundMask)stopAudio(m);
            if(audio!=null&&cue>=0){
                var n=SaxChart.CUES.get(cue);
                if(age>n.at()+n.duration()+2){stopAudio(m);spent=true;}
                else audio.gesture(n.badge(),Mth.wrapDegrees(m.player.getYRot()-hitYaw),m.player.getXRot()-hitPitch);
            }
            if(press&&!spent&&target>cue&&target>=0&&SaxChart.CUES.get(target).buttons()==now){
                var n=SaxChart.CUES.get(target);
                stopAudio(m);spent=true;
                if(play(m,n.midi(),m.player.isShiftKeyDown(),now)){cue=target;hits++;}
            }
        }else{
            int midi=freeNote(m);
            if(now!=1){stopAudio(m);}
            else if(audio==null||!audio.key.endsWith("."+midi)){
                stopAudio(m);play(m,midi,m.player.isShiftKeyDown(),1);
            }
        }
        lastMask=now;
        // All playback state is shown beside the physical keycaps. A vanilla
        // action bar can overlap the three rows at large GUI scales.
        if(waiting){waiting=false;notice(m,"");}
    }
    private static int freeNote(Minecraft m){
        float aim=Mth.wrapDegrees(m.player.getYRot()-yaw);
        double pos=Mth.clamp((aim+53)/106d,0,1);
        return (int)Math.round(SaxChart.lo(voice)+pos*(SaxChart.hi(voice)-SaxChart.lo(voice)));
    }
    private static final class Voice extends AbstractTickableSoundInstance {
        final Minecraft mc; final String key;
        Voice(Minecraft mc,String key){
            super(SoundEvent.createVariableRangeEvent(id(key)),SoundSource.PLAYERS,RandomSource.create());
            this.key=key;this.mc=mc;relative=true;volume=.76f;pitch=1;
            attenuation=Attenuation.NONE;
        }
        @Override public void tick(){if(mc.player==null)stop();}
        void gesture(int badge,float dx,float dy){
            if(badge<0)return;
            if(badge%3==0)pitch=(float)Math.pow(2d,Mth.clamp(dx,-13,13)*.09/12);
            if(badge%3==1)volume=Mth.clamp(.76f-dy*.037f,.24f,1f);
            if(badge%3==2)pitch=(float)Math.pow(2d,Mth.clamp(dy,-12,12)*.055/12);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        var m=Minecraft.getInstance();
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS||!playing||m.level==null||m.level!=level||m.player==null)return;
        float dt=e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double age=m.level.getGameTime()-start+dt;
        var eye=e.getCamera().getPosition();
        var body=m.player.getPosition(dt);
        PoseStack p=new PoseStack();p.translate(body.x-eye.x,body.y-eye.y,body.z-eye.z);
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        var buf=m.renderBuffers().bufferSource();
        var v=buf.getBuffer(RenderType.debugQuads());
        if(chart){
            rect(p,v,0x95e4e5,-.008,1.25,.008,2.44,Z);
            for(var n:SaxChart.CUES){
                double time=n.at()-age, side=(SaxChart.CUES.indexOf(n)&1)==0?1:-1;
                double head=time*TRAVEL;
                double len=.076*n.duration();
                if(time>LEAD||head+len<=0)continue;
                double y=1.80+(n.midi()-62)*RULER;
                var frames=PianoFish.MESHES.get(n.fish());
                var boxes=frames.get(Math.floorMod((int)(age*.68),frames.size()));
                for(var b:boxes){
                    double x1=Math.max(0,head+b.y()*len),x2=head+b.Y()*len;
                    if(x2<=x1)continue;
                    double b1=Math.min(side*x1,side*x2),b2=Math.max(side*x1,side*x2);
                    box(p,v,b.color(),b1,y+b.x()*.215,Z+b.z()*.095,b2,y+b.X()*.215,Z+b.Z()*.095);
                }
            }
        }else if(!manual){
            int shown=freeNote(m);
            int lo=SaxChart.lo(voice),hi=SaxChart.hi(voice);
            for(int midi=lo;midi<=hi;midi++){
                double a=-53+106d*(midi-lo)/(hi-lo);
                p.pushPose();p.mulPose(Axis.YP.rotationDegrees(-(float)a));
                double width=midi==shown?.020:.008;
                rect(p,v,midi==shown?0xa0f2cc:0x4d777b,-width,1.45,width,1.84,Z);
                p.popPose();
            }
        }
        // Shadow and amber key faces are independent 3D caps, below the fish lanes.
        int boardNote=manual?SaxFingering.concertForKeys(voice,SaxKeyBindings.fingers()):chart?nextNote(age):freeNote(m);
        if(audio!=null){
            if(chart&&cue>=0)boardNote=SaxChart.CUES.get(cue).midi();
            else if(manual)boardNote=soundMidi;
            else if(!chart)boardNote=freeNote(m);
        }
        keyPads(p,v,boardNote,audio!=null);
        buf.endBatch(RenderType.debugQuads());
        keyLabels(m,p,buf,boardNote,audio!=null);
        if(!chart)return;
        RenderType badgeMat=RenderType.text(TAGS);
        var tex=buf.getBuffer(badgeMat);
        for(int i=0;i<SaxChart.CUES.size();i++){
            var n=SaxChart.CUES.get(i);
            double ahead=n.at()-age, side=(i&1)==0?1:-1;
            double x=side*ahead*TRAVEL,y=1.80+(n.midi()-62)*RULER;
            if(n.badge()<0||ahead>LEAD||Math.abs(x)<.12||ahead<0)continue;
            // One fixed, separate badge object just below the nose, same size for all fish.
            badge(p,tex,n.badge(),x,y-.079,Z-.015,.172,.125);
        }
        buf.endBatch(badgeMat);
    }
    private static int nextNote(double age){
        for(var n:SaxChart.CUES)if(n.at()+2>=age)return n.midi();
        return -1;
    }
    private static final int[][][] PAD_ROWS={
        {{0,1,2,3},{5,6,7,8,9},{4,10,11,12,21}},
        {{13,14,15},{16,17,18},{19,20}}
    };
    private static double padX(int hand,int len,int idx){
        return (hand==0?.62:-.62)+(len/2d-idx-.5)*.181;
    }
    // Keep the physical manual keyboard above the chat and hotbar. Do not shift
    // chart fingers into the moving note fish or change any input positions.
    private static final double MANUAL_LIFT=.39;
    private static double keyDeckY(double base){return base+(manual?MANUAL_LIFT:0);}
    private static double padY(int row){return keyDeckY(1.14-row*.115);}
    private static double bay(){return Z-.020;}
    private static void keyPads(PoseStack p,VertexConsumer v,int midi,boolean down){
        int bits=midi<0?0:SaxFingering.keys(voice,midi);
        for(int h=0;h<PAD_ROWS.length;h++){
            int[][] rows=PAD_ROWS[h];
            if(manual){
                double x=h==0?.62:-.62,z=bay();
                box(p,v,0x203142,x-.47,keyDeckY(.86),z+.043,x+.47,keyDeckY(1.285),z+.060);
            }
            for(int r=0;r<rows.length;r++)for(int j=0;j<rows[r].length;j++){
                int key=rows[r][j];if(key==9&&voice!=3)continue;
                double x=padX(h,rows[r].length,j),y=padY(r),z=bay();
                boolean aim=bits>=0&&(bits&(1<<key))!=0;
                boolean pressed=manual?(SaxKeyBindings.fingers()&(1<<key))!=0:aim&&down;
                // When active, the cap travels into its socket. No pressed state on hints.
                double depth=pressed?z-.005:z-.036, py=pressed?y-.017:y;
                int shell=pressed?0xd6a55c:aim?0xa3d9cb:0x506977;
                box(p,v,0x1b3c49,x-.076,y-.047,z,x+.076,y+.046,z+.038);
                box(p,v,shell,x-.064,py-.027,depth,x+.064,py+.034,z);
            }
        }
    }
    private static void nameAt(Minecraft m,PoseStack p,MultiBufferSource.BufferSource buf,
            String name,double x,double y,double z,float unit,int col){
        p.pushPose();p.translate(x,y,z);p.scale(-unit,-unit,unit);
        m.font.drawInBatch(name,-m.font.width(name)/2f,-3,col,false,p.last().pose(),buf,
                Font.DisplayMode.NORMAL,0,15728880);
        p.popPose();
    }
    private static void keyLabels(Minecraft m,PoseStack p,MultiBufferSource.BufferSource buf,int midi,boolean down){
        int bits=midi<0?0:SaxFingering.keys(voice,midi);
        for(int h=0;h<PAD_ROWS.length;h++){
            nameAt(m,p,buf,h==0?"左手":"右手",h==0?.62:-.62,keyDeckY(1.24),bay()-.041,.0085f,0xffd0eadf);
            int[][] rows=PAD_ROWS[h];
            for(int r=0;r<rows.length;r++)for(int j=0;j<rows[r].length;j++){
                int key=rows[r][j];if(key==9&&voice!=3)continue;
                var e=SaxFingering.Key.values()[key];
                boolean aim=bits>=0&&(bits&(1<<key))!=0,pressed=manual?(SaxKeyBindings.fingers()&(1<<key))!=0:down&&aim;
                nameAt(m,p,buf,manual?e.label+" "+SaxKeyBindings.display(key):e.label,padX(h,rows[r].length,j),padY(r)-(pressed?.017:0),
                    bay()-(pressed?.007:.038),manual?.0047f:.0057f,pressed||aim?0xff0c2430:0xffe2eee9);
            }
        }
        if(midi>=0)nameAt(m,p,buf,"指法 "+SaxFingering.noteName(SaxFingering.written(voice,midi))+
            "  实响 "+SaxFingering.noteName(midi),0,keyDeckY(.77),bay()-.041,.0066f,0xffd5ede4);
        nameAt(m,p,buf,SaxChart.LABELS[voice]+"萨克斯  ·  "+(manual?"手动指法 · 左键吹 / 双键轻吹":chart?hits+"/"+SaxChart.CUES.size()+"  ·  看鱼头纸签":"自由吹奏  ·  左键吹"),0,keyDeckY(.69),bay()-.041,.0062f,0xffd5ede4);
        if(manual&&midi<0)nameAt(m,p,buf,"此组合不发音",0,.77,bay()-.041,.0066f,0xffd5ede4);
        nameAt(m,p,buf,"滚轮换种  /  中键退出",0,.60,bay()-.041,.0058f,0xffb4cdc8);
        buf.endBatch();
    }
    private static void badge(PoseStack p,VertexConsumer v,int index,double x,double y,double z,double w,double h){
        float u=index%3/3f,t=index/3/3f,u1=u+1/3f,t1=t+1/3f;
        tex(p,v,x+w/2,y+h/2,z,u,t);tex(p,v,x-w/2,y+h/2,z,u1,t);
        tex(p,v,x-w/2,y-h/2,z,u1,t1);tex(p,v,x+w/2,y-h/2,z,u,t1);
    }
    private static void tex(PoseStack p,VertexConsumer v,double x,double y,double z,float u,float t){
        v.addVertex(p.last(),(float)x,(float)y,(float)z).setColor(255,255,255,255).setUv(u,t).setLight(15728880);
    }
    private static void quad(PoseStack p,VertexConsumer v,int c,double... pts){
        for(int i=0;i<12;i+=3)v.addVertex(p.last(),(float)pts[i],(float)pts[i+1],(float)pts[i+2])
            .setColor(c>>16&255,c>>8&255,c&255,255);
    }
    private static void rect(PoseStack p,VertexConsumer v,int c,double x,double y,double X,double Y,double z){
        quad(p,v,c,x,y,z,x,Y,z,X,Y,z,X,y,z);
        quad(p,v,c,X,y,z,X,Y,z,x,Y,z,x,y,z);
    }
    private static void box(PoseStack p,VertexConsumer v,int rgb,double x,double y,double z,double X,double Y,double Z){
        rect(p,v,rgb,x,y,X,Y,z);
        quad(p,v,rgb,X,y,Z,X,Y,Z,x,Y,Z,x,y,Z);
        quad(p,v,rgb,x,y,Z,x,Y,Z,x,Y,z,x,y,z);
        quad(p,v,rgb,X,y,z,X,Y,z,X,Y,Z,X,y,Z);
        quad(p,v,rgb,x,Y,z,x,Y,Z,X,Y,Z,X,Y,z);
        quad(p,v,rgb,x,y,Z,x,y,z,X,y,z,X,y,Z);
    }
    private SaxClient(){}
}
