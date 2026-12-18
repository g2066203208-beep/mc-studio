package dev.realwalkers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** These counters reference verified game records. A name or a photo alone never creates an accusation. */
@EventBusSubscriber(modid="realwalkers")
public final class JusticeDesk {
 private JusticeDesk(){}
 static boolean canSignHere(ServerLevel l,String town,BlockPos user){
    var pins=JusticePrecinct.generated(l,town);
    return pins==null||l.hasChunkAt(pins.notices())&&pins.notices().distSqr(user)<=25&&
        l.getBlockState(pins.notices()).is(Blocks.LECTERN);
 }
 static boolean report(ServerPlayer p,BlockPos at){
    var l=p.serverLevel();String town=WantedWarrants.location(l,at);
    var pins=JusticePrecinct.generated(l,town);
    if(pins==null||!pins.report().equals(at)||!l.getBlockState(at).is(Blocks.LECTERN))return false;
    var db=CitySafety.get(l);
    var held=p.getMainHandItem().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    if(held.hasUUID(CitySafety.PROPERTY)){
        var record=db.cases.get(held.getUUID(CitySafety.PROPERTY));
        if(record!=null&&record.stage()==CitySafety.Stage.UNKNOWN&&record.town().equals(town)&&
            (record.crime()==CitySafety.Crime.THEFT||record.crime()==CitySafety.Crime.ROBBERY)){
            db.put(record.resolve(CitySafety.Stage.REPORTED,record.recovered()));
            p.sendSystemMessage(Component.literal("【警务所】已登记与实物核对的案件，交本地警员处理。"));
            return true;
        }
        p.sendSystemMessage(Component.literal("【警务所】这件物品没有可新增的当地未报案件。"));
        return true;
    }
    if(!p.getMainHandItem().isEmpty())return false;
    long cases=db.cases.values().stream().filter(c->c.town().equals(town)&&c.open()).count();
    p.sendSystemMessage(Component.literal("【警务所】手持带有案号的证物右键报案。当前待办 "+cases+" 起。"));
    return true;
 }
 @SubscribeEvent public static void use(PlayerInteractEvent.RightClickBlock e){
    if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isSpectator())return;
    var l=p.serverLevel();var at=e.getPos();
    if(!l.getBlockState(at).is(Blocks.LECTERN))return;
    var town=WantedWarrants.location(l,at);var pins=JusticePrecinct.generated(l,town);
    if(pins==null)return;
    boolean done=report(p,at);
    if(!done&&pins.notices().equals(at)){
        if(p.getMainHandItem().is(WantedNotice.NOTICE))
            done=WantedPhotoEvidence.stampDraft(p,town);
        if(!done){
            p.sendSystemMessage(Component.literal("【通缉签发台】有权限的签发人，持有效通缉草稿在此盖章。"));
            done=true;
        }
    }
    if(done){e.setCancellationResult(InteractionResult.SUCCESS);e.setCanceled(true);}
 }
}
