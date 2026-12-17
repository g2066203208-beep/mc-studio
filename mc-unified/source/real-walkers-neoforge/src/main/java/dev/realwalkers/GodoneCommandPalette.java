package dev.realwalkers;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** Live catalogue of commands the connected server actually grants this client. No synthetic privilege elevation. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class GodoneCommandPalette {
    private static final KeyMapping OPEN=new KeyMapping("key.realwalkers.command_palette",InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F9,"key.categories.misc");
    @EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Keys {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent e){e.register(OPEN);}
    }
    @SubscribeEvent public static void input(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();
        while(OPEN.consumeClick())if(mc.getConnection()!=null&&mc.screen==null)mc.setScreen(new Palette());
    }
    static int count(CommandNode<SharedSuggestionProvider> node){
        var seen=Collections.newSetFromMap(new IdentityHashMap<CommandNode<SharedSuggestionProvider>,Boolean>());
        var queue=new ArrayDeque<CommandNode<SharedSuggestionProvider>>();queue.add(node);
        while(!queue.isEmpty()){
            var item=queue.remove();if(!seen.add(item))continue;
            queue.addAll(item.getChildren());if(item.getRedirect()!=null)queue.add(item.getRedirect());
        }
        return Math.max(0,seen.size()-1);
    }
    private record Part(CommandNode<SharedSuggestionProvider> node,String value){}
    public static final class Palette extends Screen {
        private static final int INK=0xffe4edf6, ACCENT=0xffffdc94, MUTED=0xffaabdd0;
        private static final Map<String,String> LABELS=Map.ofEntries(
            Map.entry("gamerule","游戏规则"),Map.entry("gamemode","游戏模式"),Map.entry("weather","天气"),
            Map.entry("time","时间"),Map.entry("summon","生成实体"),Map.entry("tp","传送"),
            Map.entry("teleport","传送"),Map.entry("locate","寻找地点"),Map.entry("effect","状态效果"),
            Map.entry("give","给予物品"),Map.entry("fill","填充区域"),Map.entry("setblock","放置方块"),
            Map.entry("council_law","世界律法"),Map.entry("godone_meeting","神明会议"),
            Map.entry("set","设置"),Map.entry("add","添加"),Map.entry("query","查询"),
            Map.entry("clear","清除"),Map.entry("day","白昼"),Map.entry("night","夜晚"));
        private final ArrayList<Part> selected=new ArrayList<>();
        private ArgumentCommandNode<SharedSuggestionProvider,?> argument;
        private List<String> suggestions=List.of();
        private int page, request, W,left,top,rows, registeredCount;
        private CommandNode<SharedSuggestionProvider> countedRoot;
        private boolean confirm, searchTyping;
        private String filter="",param="",notice="";
        private EditBox edit;
        public Palette(){super(Component.literal("Godone · 可视化命令台"));}
        private net.minecraft.client.multiplayer.ClientPacketListener network(){return Minecraft.getInstance().getConnection();}
        private static String l(String s){var name=LABELS.get(s);return name==null?s:name+"  ·  "+s;}
        private String prefix(){return String.join(" ",selected.stream().map(Part::value).toList());}
        private String label(ArgumentCommandNode<SharedSuggestionProvider,?> a){
            String t=a.getType().getClass().getSimpleName().replace("ArgumentType","").replace("Argument","");
            return a.getName()+"  ·  "+t;
        }
        private CommandNode<SharedSuggestionProvider> current(){
            var latest=selected.isEmpty()?network().getCommands().getRoot():selected.getLast().node;
            return latest.getRedirect()!=null?latest.getRedirect():latest;
        }
        private void back(){
            confirm=false;notice="";page=0;filter="";
            if(argument!=null){argument=null;param="";suggestions=List.of();request++;}
            else if(!selected.isEmpty())selected.removeLast();
            rebuildWidgets();
        }
        private void button(String title,int x,int y,int w,Runnable click){
            addRenderableWidget(Button.builder(Component.literal(title),b->click.run()).bounds(x,y,w,19).build());
        }
        private void validValue(String value){
            value=value.strip();
            if(value.isEmpty()||value.length()>180||value.codePoints().anyMatch(Character::isISOControl)){notice="参数为空或不符合格式。";return;}
            try { var reader=new StringReader(value);argument.getType().parse(reader);
                reader.skipWhitespace();if(reader.canRead()){notice="这个选项包含额外内容。";return;}
            }catch(Exception ex){notice="参数不符合当前选项："+label(argument);return;}
            selected.add(new Part(argument,value));argument=null;param="";suggestions=List.of();request++;filter="";page=0;notice="";rebuildWidgets();
        }
        private boolean complete(){
            if(network()==null||argument!=null||selected.isEmpty()||prefix().length()>256)return false;
            var parsed=network().getCommands().parse(prefix(),network().getSuggestionsProvider());
            if(parsed.getReader().canRead())return false;
            CommandContextBuilder<SharedSuggestionProvider> last=parsed.getContext();
            while(last.getChild()!=null)last=last.getChild();
            return last.getCommand()!=null;
        }
        private void askSuggestions(){
            if(network()==null||argument==null)return;
            var input=prefix()+(selected.isEmpty()?"":" ")+param;
            var dispatcher=network().getCommands();var parsed=dispatcher.parse(input,network().getSuggestionsProvider());
            int token=++request;
            dispatcher.getCompletionSuggestions(parsed).whenComplete((result,error)->Minecraft.getInstance().execute(()->{
                if(token!=request||Minecraft.getInstance().screen!=this||argument==null)return;
                if(error==null&&result!=null){
                    int start=prefix().length()+(selected.isEmpty()?0:1);
                    suggestions=result.getList().stream().map(s->s.apply(input))
                        .filter(s->s.length()>=start).map(s->s.substring(start)).distinct().toList();
                }
                page=0;rebuildWidgets();
            }));
        }
        private List<String> options(){
            var result=new LinkedHashSet<String>();var t=argument.getType();
            if(t instanceof BoolArgumentType){result.add("true");result.add("false");}
            if(t instanceof IntegerArgumentType i){
                for(int n:new int[]{0,1,5,10,20,30,60,100,1000})if(n>=i.getMinimum()&&n<=i.getMaximum())result.add(Integer.toString(n));
            }else if(t instanceof DoubleArgumentType||t instanceof FloatArgumentType||t instanceof LongArgumentType){
                result.addAll(List.of("0","0.5","1","2","5","10","20","100"));
            }
            String name=t.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            if(name.contains("entity")||name.contains("profile"))result.addAll(List.of("@s","@p","@a","@e","@r"));
            if(name.contains("position")||name.contains("blockpos")||name.contains("vec3")){
                result.add("~ ~ ~");
                var player=Minecraft.getInstance().player;if(player!=null){var p=player.blockPosition();result.add(p.getX()+" "+p.getY()+" "+p.getZ());}
            }
            result.addAll(suggestions);
            return List.copyOf(result);
        }
        @Override protected void init(){
            if(network()==null){onClose();return;}
            if(countedRoot!=network().getCommands().getRoot()){countedRoot=network().getCommands().getRoot();registeredCount=count(countedRoot);}
            W=Math.min(width-24,590);left=(width-W)/2;top=Math.max(8,(height-Math.min(height-16,350))/2);
            rows=Math.max(2,(height-top-111)/22);int half=(W-8)/2;
            button("返回",left,top+34,48,this::back);
            button("会议提案",left+54,top+34,72,()->{
                if(network()!=null){network().sendCommand("council_law panel");onClose();}
            });
            button("关闭",left+W-48,top+34,48,this::onClose);
            if(confirm){
                button("取消",left,top+76,half,()->{confirm=false;rebuildWidgets();});
                button("确认发送",left+half+8,top+76,half,()->{
                    if(complete()){network().sendCommand(prefix());onClose();}
                    else{confirm=false;notice="指令不完整或连接已变化。";rebuildWidgets();}
                });
                return;
            }
            if(argument!=null){
                edit=new EditBox(font,left,top+58,W-156,19,Component.literal("自定义参数"));
                edit.setMaxLength(180);edit.setValue(param);edit.setHint(Component.literal("仅无预设值时填这个参数"));edit.setResponder(v->param=v);addRenderableWidget(edit);
                button("取服务器选项",left+W-150,top+58,78,this::askSuggestions);
                button("选此参数",left+W-68,top+58,68,()->validValue(param));
                var o=options();grid(o.size(),i->o.get(i),i->validValue(o.get(i)),left,top+84,half);
                return;
            }
            edit=new EditBox(font,left,top+58,W-93,19,Component.literal("筛选动作"));
            edit.setHint(Component.literal("筛选当前动作（中英文）"));edit.setValue(filter);edit.setResponder(v->{filter=v;searchTyping=true;});addRenderableWidget(edit);
            button("筛选",left+W-88,top+58,40,()->{page=0;searchTyping=false;rebuildWidgets();});
            if(complete())button("预览",left+W-44,top+58,44,()->{confirm=true;rebuildWidgets();});
            var children=current().getChildren().stream()
                .filter(x->filter.isBlank()||l(x.getName()).toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT)))
                .sorted(Comparator.<CommandNode<SharedSuggestionProvider>,Boolean>comparing(x->x instanceof ArgumentCommandNode<?,?>)
                    .thenComparing(CommandNode::getName)).toList();
            grid(children.size(),i->{var x=children.get(i);return x instanceof ArgumentCommandNode<SharedSuggestionProvider,?> a?label(a):l(x.getName());},
                i->{var child=children.get(i);filter="";page=0;notice="";
                    if(child instanceof LiteralCommandNode<SharedSuggestionProvider>)selected.add(new Part(child,child.getName()));
                    else if(child instanceof ArgumentCommandNode<SharedSuggestionProvider,?> a){argument=a;param="";suggestions=List.of();}
                    rebuildWidgets();if(argument!=null)askSuggestions();
                },left,top+84,half);
        }
        private void grid(int size,java.util.function.IntFunction<String> title,java.util.function.IntConsumer click,int x,int y,int half){
            int per=rows*2;int last=Math.max(0,(size-1)/per);page=Math.clamp(page,0,last);
            for(int index=page*per;index<Math.min(size,(page+1)*per);index++){
                final int i=index;int pos=index-page*per;
                button(title.apply(i),x+(pos%2)*(half+8),y+(pos/2)*22,half,()->click.accept(i));
            }
            int controls=Math.min(height-23,y+rows*22);
            if(page>0)button("上一页",x,controls,65,()->{page--;rebuildWidgets();});
            if(page<last)button("下一页",x+W-65,controls,65,()->{page++;rebuildWidgets();});
            if(size==0&&notice.isEmpty())notice=argument==null?"当前没有匹配分支。":"此参数没有服务器枚举；可选已知预设或填具体值。";
        }
        @Override public boolean isPauseScreen(){return false;}
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(key==GLFW.GLFW_KEY_ENTER){
                if(argument!=null){validValue(param);return true;}
                if(searchTyping){page=0;searchTyping=false;rebuildWidgets();return true;}
            }
            return super.keyPressed(key,scan,mods);
        }
        @Override public void render(GuiGraphics g,int x,int y,float pt){
            g.fill(0,0,width,height,0xcf0b1725);
            g.fill(left-7,top-5,left+W+7,height-4,0xe31b2839);
            g.fill(left-7,top-5,left+W+7,top-3,0xffc8a875);
            super.render(g,x,y,pt);
            g.drawString(font,"Godone  ·  可视化命令台",left,top,ACCENT,false);
            String detail=confirm?"确认发送：使用当前账号权限；这不是会议表决。":
                argument!=null?"选择参数 · "+label(argument):
                selected.isEmpty()?"服务器已同步 "+registeredCount+" 个指令节点 · F9":"/"+prefix();
            g.drawString(font,font.plainSubstrByWidth(detail,W),left,top+15,INK,false);
            if(confirm)g.drawString(font,font.plainSubstrByWidth("/"+prefix(),W),left,top+56,MUTED,false);
            else if(!notice.isEmpty())g.drawCenteredString(font,Component.literal(notice),width/2,height-14,MUTED);
        }
    }
}
