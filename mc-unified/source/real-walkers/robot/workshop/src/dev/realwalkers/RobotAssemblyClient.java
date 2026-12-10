package dev.realwalkers;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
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
        if(m.player==null){RobotAssembly.delivered=null;return;}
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
        int ix=-1,selected=-1;
        float yaw=-32,pitch=18,zoom=1;
        boolean dragging=false;
        Editor(RobotAssembly.View v){super(Component.literal("机器躯体装配"));view=v;}
        @Override public boolean isPauseScreen(){return false;}
        int inventoryX(){return width/2-81;} int inventoryY(){return height-69;}
        @Override public void render(GuiGraphics g,int mx,int my,float pt){
            g.fill(0,0,width,height,0xE50C161A);
            g.fill(10,30,width-10,height-73,INSET);
            g.hLine(10,width-10,29,EDGE);g.hLine(10,width-10,height-73,EDGE);
            g.drawString(font,title,15,12,HEAD,false);
            g.drawString(font,Component.literal("拖动旋转 · Tab 选格 · Esc 关闭"),width-160,12,0xFF9BABAA,false);
            float unit=Math.min((height-119)/12f,(width-38)/11f)*zoom;
            var p=g.pose();p.pushPose();
            p.translate(width*.5,height-96,143);p.scale(unit,-unit,unit);
            p.mulPose(Axis.XP.rotationDegrees(pitch));p.mulPose(Axis.YP.rotationDegrees(yaw));
            Lighting.setupFor3DItems();
            for(int i=0;i<projected.length;i++){
                var c=RobotAssembly.CELLS[i];
                projected[i]=p.last().pose().transformPosition(new Vector3f(c.x(),c.y()+.5f,c.z()));
                var state=Block.stateById(view.blocks()[i]);
                boolean ghost=state.isAir();
                if(ghost)state=Blocks.LIGHT_GRAY_STAINED_GLASS.defaultBlockState();
                p.pushPose();
                p.translate(c.x()-.5,c.y(),c.z()-.5);
                if(ghost){p.translate(.06,.06,.06);p.scale(.88f,.88f,.88f);}
                minecraft.getBlockRenderer().renderSingleBlock(state,p,g.bufferSource(),LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                p.popPose();
            }
            g.flush();p.popPose();Lighting.setupFor3DItems();
            int hover=pick(mx,my);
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
            g.drawString(font,Component.literal(ix<0?"先选背包方块，再点模型格":"左键安装 · 右键拆下"),ix<0?inventoryX()-44:inventoryX()-32,inventoryY()-10,HEAD,false);
            for(int i=0;i<36;i++){
                int x=inventoryX()+18*(i%9),y=inventoryY()+16*(i/9);
                g.fill(x,y,x+17,y+15,i==ix?0xFF725235:0xFF1D2B30);
                ItemStack stack=minecraft.player.getInventory().getItem(i);
                g.renderItem(stack,x,y);
                g.renderItemDecorations(font,stack,x,y);
            }
            p.popPose();
            int inv=inventory(mx,my);
            if(inv>=0){
                ItemStack held=minecraft.player.getInventory().getItem(inv);
                if(!held.isEmpty())g.renderTooltip(font,held,mx,my);
            }
        }
        int inventory(double x,double y){
            int c=(int)(x-inventoryX()),r=(int)(y-inventoryY());
            return x>=inventoryX()&&y>=inventoryY()&&c<162&&r<64?(r/16)*9+c/18:-1;
        }
        int pick(double x,double y){
            if(y<32||y>height-74)return -1;
            double d=12*12;int best=-1;
            for(int i=0;i<projected.length;i++){
                var q=projected[i];if(q==null)continue;
                double v=(q.x-x)*(q.x-x)+(q.y-y)*(q.y-y);
                if(v<d-.04||(Math.abs(v-d)<.04&&best>=0&&q.z>projected[best].z)){d=v;best=i;}
            }
            return best;
        }
        @Override public boolean mouseClicked(double x,double y,int b){
            int inv=inventory(x,y);
            if(inv>=0&&b==0){
                var stack=minecraft.player.getInventory().getItem(inv);
                if(!stack.isEmpty()&&stack.getItem() instanceof BlockItem)ix=inv;
                return true;
            }
            if(b==2){dragging=true;return true;}
            int cell=pick(x,y);
            if(cell<0&&b==0){dragging=true;return true;}
            if(cell<0)return false;
            selected=cell;
            if(b==1||b==0&&ix>=0)PacketDistributor.sendToServer(new RobotAssembly.Edit(cell,b==1?-1:ix));
            return true;
        }
        @Override public boolean mouseReleased(double x,double y,int b){dragging=false;return true;}
        @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
            if(!dragging&&b!=2)return false;
            yaw+=(float)dx*.7f;pitch=Math.max(-65,Math.min(65,pitch+(float)dy*.55f));return true;
        }
        @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
            zoom=Math.max(.55f,Math.min(1.35f,zoom+(float)dy*.10f));return true;}
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(KEY.matches(key,scan)){onClose();return true;}
            if(key>=GLFW.GLFW_KEY_1&&key<=GLFW.GLFW_KEY_9){
                int j=key-GLFW.GLFW_KEY_1;
                if(minecraft.player.getInventory().getItem(j).getItem() instanceof BlockItem)ix=j;
                return true;
            }
            if(key==GLFW.GLFW_KEY_TAB){
                selected=Math.floorMod(selected+(hasShiftDown()?-1:1),projected.length);return true;
            }
            if(key==GLFW.GLFW_KEY_ENTER&&selected>=0&&ix>=0){
                PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,ix));return true;
            }
            if(key==GLFW.GLFW_KEY_DELETE&&selected>=0){
                PacketDistributor.sendToServer(new RobotAssembly.Edit(selected,-1));return true;
            }
            return super.keyPressed(key,scan,mods);
        }
    }
}
