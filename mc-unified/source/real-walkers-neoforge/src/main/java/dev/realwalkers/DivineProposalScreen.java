package dev.realwalkers;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class DivineProposalScreen extends Screen {
    private static final String[] ENT={"猪","牛","羊","鸡"},EID={"minecraft:pig","minecraft:cow","minecraft:sheep","minecraft:chicken"};
    private static final String[] MOD={"只限制新增","移除现有并限制新增","解除限制"},MID={"prevent","purge","restore"};
    private int entity=-1,action=-1,scopePage,widthPanel,left,top;private String scope="";
    private String reply="",reviewed="";private boolean allowed;
    DivineProposalScreen(){super(Component.literal("神明会议 · 组合法令"));}
    static void receive(DivineProposalPacket p){
        var mc=Minecraft.getInstance();
        if(p.key().isEmpty()){mc.setScreen(new DivineProposalScreen());return;}
        if(mc.screen instanceof DivineProposalScreen sc&&p.key().equals(sc.key())){
            sc.reply=p.detail();sc.reviewed=p.key();sc.allowed=p.admissible();sc.rebuildWidgets();
        }
    }
    private String key(){return entity<0||action<0||scope.isEmpty()?"":EID[entity]+" "+MID[action]+" "+scope;}
    private String args(){return MID[action]+" "+EID[entity]+" "+scope;}
    private void change(){reply="";reviewed="";allowed=false;rebuildWidgets();}
    private void button(String title,int x,int y,int w,Runnable f){
        addRenderableWidget(Button.builder(Component.literal(title),b->f.run()).bounds(x,y,w,18).build());
    }
    @Override public boolean isPauseScreen(){return false;}
    protected void init(){
        var conn=Minecraft.getInstance().getConnection();if(conn==null){onClose();return;}
        widthPanel=Math.min(540,width-22);left=(width-widthPanel)/2;top=10;
        for(int i=0;i<ENT.length;i++){final int v=i;button((i==entity?"✓ ":"")+ENT[i],left+i*(widthPanel/4),top+29,widthPanel/4-3,()->{entity=v;change();});}
        for(int i=0;i<MOD.length;i++){final int v=i;button((i==action?"✓ ":"")+MOD[i],left+i*(widthPanel/3),top+65,widthPanel/3-3,()->{action=v;change();});}
        var scopes=new ArrayList<String>();scopes.add("godone:all");
        conn.levels().stream().map(x->x.location().toString()).sorted().forEach(scopes::add);
        int maxPage=Math.max(0,(scopes.size()-1)/4);scopePage=Math.clamp(scopePage,0,maxPage);
        for(int i=scopePage*4;i<Math.min(scopes.size(),scopePage*4+4);i++){
            var id=scopes.get(i);int slot=i-scopePage*4;
            button((id.equals(scope)?"✓ ":"")+label(id),left+slot*(widthPanel/4),top+101,widthPanel/4-3,()->{scope=id;change();});
        }
        if(scopePage>0)button("上页",left,top+121,42,()->{scopePage--;rebuildWidgets();});
        if(scopePage<maxPage)button("下页",left+widthPanel-42,top+121,42,()->{scopePage++;rebuildWidgets();});
        button("关闭",left,height-28,46,this::onClose);
        if(!key().isEmpty())button("查看影响和 NPC 意见",left+54,height-28,Math.min(130,widthPanel-100),
            ()->{reply="正在核对……";allowed=false;reviewed="";conn.sendCommand("council_law review "+args());rebuildWidgets();});
        if(allowed&&reviewed.equals(key()))button("送交表决",left+widthPanel-68,height-28,68,
            ()->{conn.sendCommand("council_law population "+args());onClose();});
    }
    private static String label(String id){return switch(id){
        case "godone:all"->"全部维度";case "minecraft:overworld"->"主世界";case "minecraft:the_nether"->"下界";
        case "minecraft:the_end"->"末地";case "angel_cloud_gate:heaven"->"天界";default->id;};}
    @Override public void render(GuiGraphics g,int x,int y,float pt){
        g.fill(0,0,width,height,0xde0b1421);g.fill(left-5,4,left+widthPanel+5,height-4,0xfa253346);
        g.fill(left-5,4,left+widthPanel+5,6,0xffd8b47a);super.render(g,x,y,pt);
        g.drawString(font,"组合法令",left,top,0xffffdf9d,false);
        g.drawString(font,"1  对象",left,top+18,0xffe1edf7,false);
        g.drawString(font,"2  动作",left,top+54,0xffe1edf7,false);
        g.drawString(font,"3  范围",left,top+90,0xffe1edf7,false);
        var lines=font.split(Component.literal(reply.isBlank()?"先点选三项。送交表决前先看清后果。":reply),widthPanel);
        int yy=top+144;for(var line:lines){if(yy>height-40)break;g.drawString(font,line,left,yy,0xffdce8f1,false);yy+=11;}
    }
}
