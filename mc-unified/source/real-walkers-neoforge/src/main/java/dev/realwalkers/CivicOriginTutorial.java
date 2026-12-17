package dev.realwalkers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Independent life backgrounds, with persistent NPC roles and a real first delivery. */
@EventBusSubscriber(modid="realwalkers")
public final class CivicOriginTutorial {
    static final String KEY="GodoneCivicOrigin",OWNER="GodoneCivicGuideOf";
    private static final int HOME=0,WALK=1,DELIVER=2,DONE=3;
    private record Story(String mentor,String peer,String intro,String go,String request,String deliver,String finish,Item parcel,Item reward){}
    private static Story forRole(String id){
        return switch(id){
            case "ORPHANAGE" -> new Story("玛塔修女","厨房帮工","醒啦？把这份面包送到厨房，别的小孩待会儿就起来了。","去厨房","正等这份面包呢，放到我手上就好。","交给厨房","谢谢，你的位置给你留着，饿了就回来。",Items.BREAD,Items.APPLE);
            case "SEWER" -> new Story("老芦 · 同住的流民","水道值夜人","渠水涨了，鞋穿好。把昨晚留下的火把交给值夜人，他知道哪段能走。","沿干道走","火把来得正好。这一段我能点亮，记得沿干侧往上走。","交火把","这里有口吃的。睡觉的铺位和走出去的楼梯都在干侧。",Items.TORCH,Items.BREAD);
            case "NOBLE" -> new Story("管家","家主","家主在等你。这本家录别拿反，带到会客厅。","去见家主","把家录给我。今日先认清家里的人，再去城里办事。","递上家录","家录留我这里。你可以先在宅邸四处看看。",Items.BOOK,Items.COOKED_BEEF);
            case "APPRENTICE" -> new Story("带教师傅","工坊修理匠","工坊刚开门。带这块铁料给修理匠，先学会交件。","去工坊","坏件我已经拆下。把铁料递来，这单算你帮着交了。","交铁料","收好了。这个工具给你，下一单你可以自己试。",Items.IRON_INGOT,Items.STONE_PICKAXE);
            case "MERCHANT" -> new Story("店主家人","早市客人","开摊了。拿个苹果过去，今天第一笔你自己做。","去开摊","我正要一个苹果。你递货，我把货款给你。","卖出苹果","给你钱。下回路过还来你家摊。",Items.APPLE,Items.EMERALD);
            case "GUARD" -> new Story("领队老兵","岗亭值守","天刚亮，岗亭该换班了。拿着这张换班单，跟我走第一段巡路。","去岗亭","我核一下换班单。第一段路走熟了，以后别漏了这个转角。","交换班单","换班登记好了。先把盾带上，等下再跟队。",Items.PAPER,Items.SHIELD);
            case "COURIER" -> new Story("驿站值事","收信人","第一封信没多远。拿好纸封，跟我认人，别只把信搁在门口。","送第一封信","这是给我的？递给我，我给你回一张收条。","当面交信","收到了，这张纸给你带回驿站。",Items.PAPER,Items.MAP);
            case "HEALER" -> new Story("医馆师傅","来访的病人","先帮我把这卷干净绷带送到接诊处，别急着下药。","去接诊处","绷带正好用完了。请交给我，诊断还得等你师傅。","交绷带","多谢。你帮我把要用的东西准备好了。",Items.WHITE_WOOL,Items.BREAD);
            case "TRAVELER" -> new Story("同行的旅人","客栈掌柜","路到这儿就分开了。拿着暖石旅店的木牌，跟我去问一间通铺。","去找住处","你拿着路牌来的？交给我登记，先留一张床给你。","登记住处","住处登记好了。等你想找活，再去城门边的告示栏。",Items.OAK_SIGN,Items.BREAD);
            default -> null;
        };
    }
    private CivicOriginTutorial(){}
    static boolean custom(GodoneOrigin.Choice c){return forRole(c.background().name())!=null;}
    static CompoundTag read(ServerPlayer p){return p.getPersistentData().getCompound("PlayerPersisted").getCompound(KEY);}
    private static void save(ServerPlayer p,CompoundTag n){
        var d=p.getPersistentData();var book=d.getCompound("PlayerPersisted");book.put(KEY,n);d.put("PlayerPersisted",book);
    }
    static void enroll(ServerPlayer p,GodoneOrigin.Choice c,String town,OriginDistricts.Site site){
        if(read(p).contains("Role"))return;
        var n=new CompoundTag();n.putString("Role",c.background().name());n.putString("Town",town);n.putString("Faith",c.god());
        n.putLong("Born",site.born().asLong());n.putLong("MentorAt",site.mentor().asLong());n.putLong("Destination",site.destination().asLong());
        save(p,n);
    }
    public static boolean guides(Walker w){return w.getPersistentData().hasUUID(OWNER);}
    private static Walker actor(ServerLevel l,CompoundTag n,String tag){
        return n.hasUUID(tag)&&l.getEntity(n.getUUID(tag)) instanceof Walker w&&w.isAlive()?w:null;
    }
    private static Walker spawn(ServerPlayer p,CompoundTag n,String key,String name,BlockPos at){
        var l=p.serverLevel();if(n.hasUUID(key)||!GodoneOriginSpawn.safe(l,at))return null;
        var t=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("realwalkers","walker"));
        if(!(t.create(l) instanceof Walker a))return null;
        a.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);a.assignSocial(n.getString("Town"),key.equals("Mentor")?"guide":"civic");
        a.setCustomName(Component.literal(name));a.setCustomNameVisible(false);a.setPersistenceRequired();a.ensureCatalogSkin();
        a.getPersistentData().putUUID(OWNER,p.getUUID());if(!l.addFreshEntity(a))return null;
        n.putUUID(key,a.getUUID());save(p,n);return a;
    }
    private static void roomMate(ServerPlayer p,Walker mentor,CompoundTag n){
        if(!"ORPHANAGE".equals(n.getString("Role"))||n.hasUUID("Roommate"))return;
        var l=p.serverLevel();var bed=BlockPos.of(n.getLong("Born"));var peer=mentor.blockPosition();
        for(int z=-3;z<=3;z++)for(int x=-3;x<=3;x++){
            var at=bed.offset(x,0,z);
            if(at.distSqr(peer)<4||at.closerToCenterThan(p.position(),1.65)||
                !GodoneOriginSpawn.safe(l,at)||!GodoneOriginSpawn.underRoof(l,at)||!at.closerThan(bed,4))continue;
            var w=spawn(p,n,"Roommate","米拉 · 同寝伙伴",at);
            if(w!=null){OriginBodySize.apply(w,true);w.getLookControl().setLookAt(p,40,25);return;}
        }
    }
    private static void offer(ServerPlayer p,Walker a,CompoundTag n,Story story){
        if(!OriginSpeech.pending(p,a))OriginSpeech.show(p,a,story.intro,story.go,1,v->{
            var live=read(v);if(live.getInt("Stage")!=HOME||!v.closerThan(a,4))return;
            var nav=a.getNavigation();if(nav instanceof GroundPathNavigation g){g.setCanOpenDoors(true);g.setCanPassDoors(true);}
            var goal=BlockPos.of(live.getLong("Destination"));
            var path=nav.createPath(goal,1);if(path==null||!path.canReach())return;
            var parcel=new ItemStack(story.parcel,1);var tag=new CompoundTag();
            tag.putUUID("GodoneOriginBearer",v.getUUID());tag.putString("GodoneOriginParcel",live.getString("Role"));
            parcel.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
            parcel.set(DataComponents.CUSTOM_NAME,Component.literal(switch(live.getString("Role")){
                case "ORPHANAGE"->"寝室的晨间面包";case "SEWER"->"给值夜人的火把";case "NOBLE"->"家族早会名册";
                case "APPRENTICE"->"首单修理用铁料";case "MERCHANT"->"早市第一份苹果";case "GUARD"->"今日换班单";
                case "COURIER"->"第一封驿信";case "HEALER"->"干净的绷带";default->"暖石旅店路牌";
            }));
            if(!v.getInventory().add(parcel))return;
            live.putInt("Stage",WALK);save(v,live);nav.moveTo(path,.74);a.swing(InteractionHand.MAIN_HAND,true);
            OriginSpeech.show(v,a,"往这边走，我在前头。","",1,null);
        });
    }
    @SubscribeEvent static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()%10!=0)return;
        for(var p:s.overworld().players()){
            var n=read(p);int now=n.getInt("Stage");var story=forRole(n.getString("Role"));
            if(story==null||now==DONE||!p.isAlive()||p.isSpectator())continue;
            var l=p.serverLevel();
            if(now==HOME){
                var a=actor(l,n,"Mentor");
                if(a==null&&BlockPos.of(n.getLong("Born")).closerToCenterThan(p.position(),6))
                    a=spawn(p,n,"Mentor",story.mentor,BlockPos.of(n.getLong("MentorAt")));
                if(a!=null&&p.closerThan(a,9)){
                    roomMate(p,a,n);
                    a.getLookControl().setLookAt(p,50,35);
                    offer(p,a,n,story);
                }
            }else if(now==WALK){
                var a=actor(l,n,"Mentor");if(a==null)continue;
                var goal=BlockPos.of(n.getLong("Destination"));
                if(p.distanceToSqr(a)>49){a.getNavigation().stop();continue;}
                if(goal.closerToCenterThan(a.position(),2.1)&&goal.closerToCenterThan(p.position(),4)){
                    a.getNavigation().stop();var b=actor(l,n,"Recipient");
                    if(b==null)b=spawn(p,n,"Recipient",story.peer,goal);
                    if(b==null)continue;
                    n.putInt("Stage",DELIVER);save(p,n);confirm(p,b,story);continue;
                }
                if(a.getNavigation().isDone()){
                    var path=a.getNavigation().createPath(goal,1);if(path!=null&&path.canReach())a.getNavigation().moveTo(path,.74);
                }
            }else if(now==DELIVER){
                var b=actor(l,n,"Recipient");if(b!=null&&p.closerThan(b,8))confirm(p,b,story);
            }
        }
    }
    private static void confirm(ServerPlayer p,Walker b,Story story){
        if(OriginSpeech.pending(p,b))return;
        OriginSpeech.show(p,b,story.request,story.deliver,1,v->{
            var n=read(v);
            if(n.getInt("Stage")!=DELIVER||!v.closerThan(b,6))return;
            var inv=v.getInventory();
            for(int i=0;i<inv.getContainerSize();i++){
                var stack=inv.getItem(i);if(!stack.is(story.parcel))continue;
                var raw=stack.get(DataComponents.CUSTOM_DATA);if(raw==null)continue;
                var mark=raw.copyTag();
                if(!mark.hasUUID("GodoneOriginBearer")||!mark.getUUID("GodoneOriginBearer").equals(v.getUUID())||
                    !mark.getString("GodoneOriginParcel").equals(n.getString("Role")))continue;
                var hand=inv.removeItem(i,1);if(hand.isEmpty())continue;
                b.setItemInHand(InteractionHand.MAIN_HAND,hand);b.swing(InteractionHand.MAIN_HAND,true);
                var reward=new ItemStack(story.reward,1);
                if("APPRENTICE".equals(n.getString("Role")))reward.set(DataComponents.CUSTOM_NAME,Component.literal("修好的第一把镐"));
                if(!inv.add(reward))v.drop(reward,false);
                n.putInt("Stage",DONE);save(v,n);
                OriginSpeech.show(v,b,story.finish,"",1,null);
                var a=actor(v.serverLevel(),n,"Mentor");if(a!=null)a.getPersistentData().remove(OWNER);
                var friend=actor(v.serverLevel(),n,"Roommate");if(friend!=null)friend.getPersistentData().remove(OWNER);
                b.getPersistentData().remove(OWNER);return;
            }
            if(Boolean.getBoolean("godone.qa.originBatch"))
                System.out.println("ORIGINS_MISSING_PARCEL role="+n.getString("Role")+" speakerDistance="+Math.sqrt(v.distanceToSqr(b)));
            OriginSpeech.show(v,b,"东西还没交到我手里。找到以后再来。","",1,null);
        });
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) static void clickActor(PlayerInteractEvent.EntityInteract e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||!(e.getTarget() instanceof Walker w)||
           !guides(w)||!p.getUUID().equals(w.getPersistentData().getUUID(OWNER)))return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
    }
}
