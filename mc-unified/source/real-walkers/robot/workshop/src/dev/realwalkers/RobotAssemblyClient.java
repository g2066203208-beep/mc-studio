package dev.realwalkers;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.CameraType;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class RobotAssemblyClient {
    static final KeyMapping KEY=new KeyMapping("key.realwalkers.robot_assembly",InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_N,"key.categories.realwalkers");
    private RobotAssemblyClient(){}
    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){e.register(KEY);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var m=Minecraft.getInstance();
        if(m.player==null){RobotAssembly.delivered=null;RobotBody.clearClient();return;}
        if(m.screen==null){while(KEY.consumeClick())PacketDistributor.sendToServer(new RobotAssembly.Edit(-1,-1));}
        var v=RobotAssembly.delivered;
        if(v!=null){
            RobotAssembly.delivered=null;
            if(m.screen instanceof Editor x)x.view=v;
            else if(v.open()&&m.screen==null)m.setScreen(new Editor(v));
        }
    }
    static final class Editor extends Screen {
        private static final int HEAD=0xFFF1E8D2,INSET=0xEF132126,EDGE=0xFF5C8078,AMBER=0xFFF1B56C;
        RobotAssembly.View view;
        final Vector3f[] projected=new Vector3f[RobotAssembly.CELLS.length];
        int ix=-1,selected=-1,carried=-1;
        boolean carriedMoved,slim;
        CameraType previousCamera;
        float pointerX,pointerY;
        PlayerModel<AbstractClientPlayer> mannequin;
        final Vector3f[][] corners=new Vector3f[RobotAssembly.CELLS.length][8];
        final float[][] volumes=new float[RobotAssembly.CELLS.length][6];
        final org.joml.Matrix4f screenToAssembly=new org.joml.Matrix4f();
        boolean frameReady;
        net.minecraft.core.Direction pointedFace;
        private final Vector3f rayStart=new Vector3f(),rayEnd=new Vector3f();
        static final int[][] WIRES={{0,1},{1,3},{3,2},{2,0},{4,5},{5,7},{7,6},{6,4},{0,4},{1,5},{2,6},{3,7}};
        float yaw=0,pitch=6,zoom=1;
        boolean dragging=false;
        Editor(RobotAssembly.View v){super(Component.literal("机器躯体装配"));view=v;}
        @Override protected void init(){
            if(previousCamera==null){
                previousCamera=minecraft.options.getCameraType();
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            slim=minecraft.player.getSkin().model()==PlayerSkin.Model.SLIM;
            mannequin=new PlayerModel<>(minecraft.getEntityModels().bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim);
        }
        @Override public void removed(){
            if(previousCamera!=null)minecraft.options.setCameraType(previousCamera);
        }
        @Override public boolean isPauseScreen(){return false;}
        void drawBody(GuiGraphics g){
            var p=g.pose();p.pushPose();p.translate(.5,6,0);
            var vertex=g.bufferSource().getBuffer(RenderType.entityTranslucent(minecraft.player.getSkin().texture()));
            for(ModelPart part:new ModelPart[]{mannequin.head,mannequin.hat,mannequin.body,mannequin.jacket,
                mannequin.leftArm,mannequin.rightArm,mannequin.leftSleeve,mannequin.rightSleeve,
                mannequin.leftLeg,mannequin.rightLeg,mannequin.leftPants,mannequin.rightPants}){
                p.pushPose();p.scale(4,-4,-4);
                part.render(p,vertex,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,0x90FFFFFF);
                p.popPose();
            }
            g.flush();p.popPose();
        }
        static void line(GuiGraphics g,Vector3f a,Vector3f b,int color){
            float d=(float)Math.hypot(b.x-a.x,b.y-a.y);
            var p=g.pose();p.pushPose();p.translate(a.x,a.y,0);
            p.mulPose(Axis.ZP.rotation((float)Math.atan2(b.y-a.y,b.x-a.x)));
            g.fill(0,0,Math.max(1,Math.round(d)),1,color);
            p.popPose();
        }
        int inventoryX(){return width/2-81;} int inventoryY(){return height-69;}
        @Override public void render(GuiGraphics g,int mx,int my,float pt){
            g.fill(0,0,width,height,0x99101A20);
            g.fill(10,30,width-10,height-73,0x55162429);
            g.hLine(10,width-10,29,EDGE);g.hLine(10,width-10,height-73,EDGE);
            g.drawString(font,title,15,12,HEAD,false);
            g.drawString(font,Component.literal("拖动转身 · F 正面 · B 背面 · Esc 关闭"),width-190,12,0xFFCDD7D7,false);
            float unit=Math.min((height-108)/11.5f,(width-38)/10f)*zoom;
            var p=g.pose();p.pushPose();
            p.translate(width*.5,height-88,143);p.scale(unit,-unit,unit);
            p.mulPose(Axis.XP.rotationDegrees(pitch));p.mulPose(Axis.YP.rotationDegrees(yaw));
            screenToAssembly.set(p.last().pose()).invert();frameReady=true;
            Lighting.setupFor3DItems();
            if(!RobotBody.active(minecraft.player))drawBody(g);
            for(int i=0;i<projected.length;i++){
                var c=RobotAssembly.CELLS[i];
                var box=RobotBodyRender.bounds(c,slim);
                float w=box.width()*4,h=box.height()*4,d=box.depth()*4;
                float x=.5f+box.x()*4,y=6-(box.y()+box.height())*4,z=-(box.z()+box.depth())*4;
                var v=volumes[i];v[0]=x;v[1]=y;v[2]=z;v[3]=x+w;v[4]=y+h;v[5]=z+d;
                if(projected[i]==null)projected[i]=new Vector3f();
                p.last().pose().transformPosition(projected[i].set(x+w/2,y+h/2,z+d/2));
                for(int k=0;k<8;k++){
                    if(corners[i][k]==null)corners[i][k]=new Vector3f();
                    p.last().pose().transformPosition(corners[i][k].set(x+((k&1)==0?.01f:w-.01f),
                        y+((k&2)==0?.01f:h-.01f),z+((k&4)==0?.01f:d-.01f)));
                }
                var state=Block.stateById(view.blocks()[i]);
                if(!state.isAir()){
                    p.pushPose();p.translate(x,y,z);p.scale(w,h,d);
                    RobotBodyRender.renderCell(state,p,g.bufferSource(),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                    p.popPose();
                }
            }
            g.flush();p.popPose();Lighting.setupFor3DItems();
            int hover=pick(mx,my);
            p.pushPose();p.translate(0,0,344);
            for(int i=0;i<corners.length;i++){
                int color=i==hover||i==selected?AMBER:0x74F3F7F7;
                for(int[] edge:WIRES)line(g,corners[i][edge[0]],corners[i][edge[1]],color);
            }
            p.popPose();
            if(hover>=0||selected>=0){
                int cell=hover>=0?hover:selected;
                var c=RobotAssembly.CELLS[cell];
                var at=projected[cell];
                p.pushPose();p.translate(0,0,350);
                int x=Math.round(at.x),y=Math.round(at.y);
                g.renderOutline(x-4,y-4,9,9,AMBER);
                g.drawString(font,Component.literal(c.part()+"  "+c.x()+","+c.y()+","+c.z()),17,37,AMBER,false);
                p.popPose();
            }
            p.pushPose();p.translate(0,0,360);
            g.drawString(font,Component.literal(ix<0?"把背包里的方块拖到身体白框":"拖放方块 · R 转向 · Shift+右键拆"),ix<0?inventoryX()-44:inventoryX()-32,inventoryY()-10,HEAD,false);
            for(int i=0;i<36;i++){
                int x=inventoryX()+18*(i%9),y=inventoryY()+16*(i/9);
                g.fill(x,y,x+17,y+15,i==ix?0xFF725235:0xFF1D2B30);
                ItemStack stack=minecraft.player.getInventory().getItem(i);
                g.renderItem(stack,x,y);
                g.renderItemDecorations(font,stack,x,y);
            }
            p.popPose();
            int inv=inventory(mx,my);
            if(carried>=0&&carriedMoved){
                ItemStack held=minecraft.player.getInventory().getItem(carried);
                p.pushPose();p.translate(0,0,400);g.renderItem(held,mx-8,my-8);p.popPose();
            }else if(inv>=0){
                ItemStack held=minecraft.player.getInventory().getItem(inv);
                if(!held.isEmpty())g.renderTooltip(font,held,mx,my);
            }
        }
        int inventory(double x,double y){
            int c=(int)(x-inventoryX()),r=(int)(y-inventoryY());
            return x>=inventoryX()&&y>=inventoryY()&&c<162&&r<64?(r/16)*9+c/18:-1;
        }
        int pick(double x,double y){
            if(!frameReady||y<32||y>height-74)return -1;
            var from=screenToAssembly.transformPosition(rayStart.set((float)x,(float)y,4096f));
            var dir=screenToAssembly.transformPosition(rayEnd.set((float)x,(float)y,-4096f)).sub(from);
            int best=-1;float nearest=1;pointedFace=null;
            for(int i=0;i<volumes.length;i++){
                var v=volumes[i];float enter=0,leave=nearest;int side=-1;boolean positive=false;
                for(int axis=0;axis<3&&enter<=leave;axis++){
                    float at=from.get(axis),speed=dir.get(axis);
                    if(Math.abs(speed)<1e-6f){
                        if(at<v[axis]||at>v[axis+3]){enter=1;leave=0;}
                        continue;
                    }
                    float a=(v[axis]-at)/speed,b=(v[axis+3]-at)/speed;
                    float front=Math.min(a,b);
                    if(front>enter){enter=front;side=axis;positive=speed<0;}
                    leave=Math.min(leave,Math.max(a,b));
                }
                if(enter<=leave&&enter<nearest){
                    nearest=enter;best=i;
                    if(side>=0)pointedFace=net.minecraft.core.Direction.get(
                        positive?net.minecraft.core.Direction.AxisDirection.POSITIVE:net.minecraft.core.Direction.AxisDirection.NEGATIVE,
                        net.minecraft.core.Direction.Axis.values()[side]);
                }
            }
            return best;
        }
        @Override public boolean mouseClicked(double x,double y,int b){
            int inv=inventory(x,y);
            if(inv>=0&&b==0){
                var stack=minecraft.player.getInventory().getItem(inv);
                if(!stack.isEmpty()&&RobotAssembly.pickableItem(stack)){ix=inv;carried=inv;carriedMoved=false;}
                return true;
            }
            if(b==2){dragging=true;return true;}
            int cell=pick(x,y);
            if(cell<0&&b==0){dragging=true;return true;}
            if(cell<0)return false;
            selected=cell;
            boolean tool=ix>=0&&RobotAssembly.wrench(minecraft.player.getInventory().getItem(ix));
            if(tool&&b==0)PacketDistributor.sendToServer(new RobotAssembly.Edit(cell,-2-ix));
            else if(b==0&&ix>=0)PacketDistributor.sendToServer(new RobotAssembly.Edit(RobotAssembly.facingCell(cell,pointedFace),ix));
            else if(b==1&&hasShiftDown())PacketDistributor.sendToServer(new RobotAssembly.Edit(cell,-1));
            else if(b==1&&RobotAssembly.BODY_USE_ENABLED)
                PacketDistributor.sendToServer(new RobotAssembly.Edit(cell,RobotAssembly.USE_INSTALLED_BLOCK));
            return true;
        }
        @Override public boolean mouseReleased(double x,double y,int b){
            if(b==0&&carried>=0){
                int cell=pick(x,y);
                if(cell>=0&&carriedMoved&&!RobotAssembly.wrench(minecraft.player.getInventory().getItem(carried))){
                    selected=cell;PacketDistributor.sendToServer(new RobotAssembly.Edit(RobotAssembly.facingCell(cell,pointedFace),carried));
                }
                carried=-1;carriedMoved=false;
            }
            dragging=false;return true;
        }
        @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
            if(b==0&&carried>=0){carriedMoved=true;return true;}
            if(!dragging&&b!=2)return false;
            yaw+=(float)dx*.7f;pitch=Math.max(-89,Math.min(89,pitch+(float)dy*.55f));return true;
        }
        @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
            zoom=Math.max(.55f,Math.min(1.35f,zoom+(float)dy*.10f));return true;}
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(KEY.matches(key,scan)){onClose();return true;}
            if(key==GLFW.GLFW_KEY_F){yaw=0;pitch=6;return true;}
            if(key==GLFW.GLFW_KEY_B){yaw=180;pitch=6;return true;}
            if(key>=GLFW.GLFW_KEY_1&&key<=GLFW.GLFW_KEY_9){
                int j=key-GLFW.GLFW_KEY_1;
                if(RobotAssembly.pickableItem(minecraft.player.getInventory().getItem(j)))ix=j;
                return true;
            }
            if(key==GLFW.GLFW_KEY_TAB){
                selected=Math.floorMod(selected+(hasShiftDown()?-1:1),projected.length);return true;
            }
            if(key==GLFW.GLFW_KEY_ENTER&&selected>=0&&ix>=0){
                PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,ix));return true;
            }
            if(key==GLFW.GLFW_KEY_R&&selected>=0){
                PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,-65));return true;
            }
            if(key==GLFW.GLFW_KEY_U&&selected>=0&&RobotAssembly.BODY_USE_ENABLED){PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,RobotAssembly.USE_INSTALLED_BLOCK));return true;}
            if(key==GLFW.GLFW_KEY_DELETE&&selected>=0){
                PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,-1));return true;
            }
            return super.keyPressed(key,scan,mods);
        }
    }
}
