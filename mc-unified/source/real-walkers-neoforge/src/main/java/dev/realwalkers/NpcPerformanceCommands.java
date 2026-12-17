package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import static net.minecraft.commands.Commands.*;

@EventBusSubscriber(modid="realwalkers")
public final class NpcPerformanceCommands {
 private static final String SCORE="GodoneNpcPoseScore";
 @SubscribeEvent public static void command(RegisterCommandsEvent event){
  var action=argument("action",StringArgumentType.word())
   .suggests((c,b)->SharedSuggestionProvider.suggest(ids(NpcPerformance.Action.values()),b))
   .then(argument("mood",StringArgumentType.word())
    .suggests((c,b)->SharedSuggestionProvider.suggest(ids(NpcPerformance.Mood.values()),b))
    .then(argument("rhythm",IntegerArgumentType.integer(0,9))
      .executes(c->stage(c,0))
      .then(argument("delay",IntegerArgumentType.integer(0,80)).executes(c->stage(c,IntegerArgumentType.getInteger(c,"delay"))))));
  var target=argument("npc",EntityArgument.entity())
   .then(literal("play").executes(NpcPerformanceCommands::play))
   .then(literal("clear").executes(NpcPerformanceCommands::clear))
   .then(literal("set").then(argument("part",StringArgumentType.word())
    .suggests((c,b)->SharedSuggestionProvider.suggest(ids(NpcPerformance.Part.values()),b)).then(action)));
  event.getDispatcher().register(literal("godonepose").requires(s->s.hasPermission(2)).then(target));
 }
 private static java.util.List<String> ids(Enum<?>[] values){return Arrays.stream(values).map(v->v.name().toLowerCase(Locale.ROOT)).toList();}
 private static Walker target(CommandContext<CommandSourceStack> c) throws CommandSyntaxException{
  var e=EntityArgument.getEntity(c,"npc");if(e instanceof Walker w&&w.isAlive())return w;
  c.getSource().sendFailure(Component.literal("请选择一个活着的 Godone NPC。"));return null;
 }
 private static int stage(CommandContext<CommandSourceStack> c,int delay) throws CommandSyntaxException {
  var w=target(c);if(w==null)return 0;
  try{
   var part=NpcPerformance.Part.valueOf(StringArgumentType.getString(c,"part").toUpperCase(Locale.ROOT));
   var a=NpcPerformance.Action.valueOf(StringArgumentType.getString(c,"action").toUpperCase(Locale.ROOT));
   var mood=NpcPerformance.Mood.valueOf(StringArgumentType.getString(c,"mood").toUpperCase(Locale.ROOT));
   var d=w.getPersistentData();var score=d.getCompound(SCORE);var token=new CompoundTag();
   token.putInt("Code",NpcPerformance.code(a,mood,IntegerArgumentType.getInteger(c,"rhythm")));token.putInt("Delay",delay);
   score.put(part.name(),token);d.put(SCORE,score);
   c.getSource().sendSuccess(()->Component.literal(part.name()+" 已编排，输入 play 同时播放所有已编排轨道。"),false);return 1;
  }catch(IllegalArgumentException bad){c.getSource().sendFailure(Component.literal("轨道、动作或情绪无效。用 Tab 查看可填选项。"));return 0;}
 }
 private static int play(CommandContext<CommandSourceStack> c) throws CommandSyntaxException{
  var w=target(c);if(w==null)return 0;
  var score=w.getPersistentData().getCompound(SCORE);if(score.isEmpty()){c.getSource().sendFailure(Component.literal("先用 set 添加至少一条轨道。"));return 0;}
  w.setNpcPerformance(0);
  for(var p:NpcPerformance.Part.values()){
   var t=score.getCompound(p.name());int action=t.getInt("Code");long delay=Math.clamp(t.getInt("Delay"),0,80);
   w.setNpcPerformancePart(p,NpcPerformance.pack(action,w.level().getGameTime()+delay));
  }
  c.getSource().sendSuccess(()->Component.literal("正在同步播放 NPC 分部动作。"),false);return 1;
 }
 private static int clear(CommandContext<CommandSourceStack> c) throws CommandSyntaxException{
  var w=target(c);if(w==null)return 0;
  w.getPersistentData().remove(SCORE);w.setNpcPerformance(0);
  for(var p:NpcPerformance.Part.values())w.setNpcPerformancePart(p,0);
  c.getSource().sendSuccess(()->Component.literal("分部编排已清空，恢复场景动作。"),false);return 1;
 }
}
