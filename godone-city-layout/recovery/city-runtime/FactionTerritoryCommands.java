package dev.realwalkers.city;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.*;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid="aeroprobe")
public final class FactionTerritoryCommands {
    private FactionTerritoryCommands(){}
    @SubscribeEvent public static void register(RegisterCommandsEvent event){
        var root=Commands.literal("godoneclaim").requires(s->s.hasPermission(2));
        for(boolean claim:new boolean[]{true,false}){
            var last=number("z2");
            last.executes(c->apply(c,claim,null));
            if(claim)last.then(Commands.argument("item",ResourceLocationArgument.id())
                .executes(c->apply(c,true,ResourceLocationArgument.getId(c,"item"))));
            root.then(Commands.literal(claim?"claim":"revoke")
                .then(Commands.argument("faction",StringArgumentType.word())
                    .then(number("x1").then(number("z1").then(number("x2").then(last))))));
        }
        var faction=Commands.argument("faction",StringArgumentType.word())
            .executes(c->style(c,null))
            .then(Commands.argument("item",ResourceLocationArgument.id())
                .executes(c->style(c,ResourceLocationArgument.getId(c,"item"))));
        root.then(Commands.literal("style").then(faction));
        event.getDispatcher().register(root);
    }
    private static RequiredArgumentBuilder<CommandSourceStack,Integer> number(String name){
        return Commands.argument(name,IntegerArgumentType.integer(-1_875_000,1_875_000));
    }
    static List<CityPlanner.Point> area(int x1,int z1,int x2,int z2){
        int loX=Math.min(x1,x2),loZ=Math.min(z1,z2),hiX=Math.max(x1,x2),hiZ=Math.max(z1,z2);
        if((long)(hiX-loX+1)*(hiZ-loZ+1)>4096||hiX-loX>255||hiZ-loZ>255)
            throw new IllegalArgumentException("Region too large (max 4096 chunks, extent 256)");
        var result=new ArrayList<CityPlanner.Point>();
        for(int x=loX;x<=hiX;x++)for(int z=loZ;z<=hiZ;z++)result.add(new CityPlanner.Point(x,z));
        return List.copyOf(result);
    }
    private static FactionTerritoryLedger.Style selected(CommandSourceStack s,ResourceLocation item){
        if(item==null&&s.getEntity() instanceof ServerPlayer player&&!player.getMainHandItem().isEmpty())
            item=BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem());
        if(item==null||!BuiltInRegistries.ITEM.containsKey(item)||BuiltInRegistries.ITEM.get(item)==Items.AIR)
            throw new IllegalArgumentException("Use a registered, non-air item ID or hold its item in main hand");
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient()&&!MechanicalBoundaryRenderer.hasNativeModel(item))
            throw new IllegalArgumentException("Active resource pack has no model for this item");
        String id=item.toString();
        // No faction-specific whitelist. A stable soft accent; exact motif pixels come from the native item model.
        int h=id.hashCode();
        int tint=(88+(h&63))<<16|(88+((h>>>6)&63))<<8|(88+((h>>>12)&63));
        return new FactionTerritoryLedger.Style(id,"AUTO",tint);
    }
    private static int apply(CommandContext<CommandSourceStack> c,boolean claim,ResourceLocation item){
        try{
            var source=c.getSource();var id=StringArgumentType.getString(c,"faction");
            var chosen=claim?selected(source,item):null;
            var points=area(IntegerArgumentType.getInteger(c,"x1"),IntegerArgumentType.getInteger(c,"z1"),
                IntegerArgumentType.getInteger(c,"x2"),IntegerArgumentType.getInteger(c,"z2"));
            int n=FactionTerritoryRuntime.changeRegion(source,id,points,claim,chosen);
            source.sendSuccess(()->Component.literal(id+": "+(claim?"claimed ":"revoked ")+n+" chunk(s)"),true);
            return n;
        }catch(Exception ex){c.getSource().sendFailure(Component.literal(ex.getMessage()));return 0;}
    }
    private static int style(CommandContext<CommandSourceStack> c,ResourceLocation item){
        try{
            var s=c.getSource();var id=StringArgumentType.getString(c,"faction");var which=selected(s,item);
            FactionTerritoryRuntime.setStyle(s,id,which);
            s.sendSuccess(()->Component.literal(id+" emblem changed to "+which.item()),true);return 1;
        }catch(Exception ex){c.getSource().sendFailure(Component.literal(ex.getMessage()));return 0;}
    }
}
