package dev.realwalkers;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="realwalkers")
public final class RobotBody {
    static final String TAG="realwalkers_robot";
    static final double UNIT=.1875;
    private static final TagKey<Block> FRAME_LIGHT=frameTag("light"), FRAME_MEDIUM=frameTag("medium"), FRAME_HEAVY=frameTag("heavy");
    private static TagKey<Block> frameTag(String grade){
        return TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("realwalkers","robot_frame_"+grade));
    }
    private static int structuralHp(BlockState state){
        if(state.is(FRAME_HEAVY))return 4;
        if(state.is(FRAME_MEDIUM))return 3;
        return state.is(FRAME_LIGHT)?2:0;
    }
    private static final ResourceLocation HP_ID=ResourceLocation.fromNamespaceAndPath("realwalkers","robot_chest_hp");
    private static final Map<Player,Shape> SERVER=new WeakHashMap<>();
    private static final Map<UUID,Shape> CLIENT=new HashMap<>();
    // Experimental per-cell physics is opt-in. The lightweight default preserves
    // vanilla movement, stepping, and player bounds for occupied robot bodies.
    private static final boolean VOXEL_COLLISION=Boolean.getBoolean("realwalkers.robot.voxelCollision");
    private RobotBody(){}
    public static Shape shape(Entity e){
        if(!(e instanceof Player p))return null;
        if(p.level().isClientSide)return CLIENT.get(p.getUUID());
        return p.getTags().contains(TAG)?SERVER.get(p):null;
    }
    public static boolean active(Entity e){return shape(e)!=null;}
    public static boolean empty(Entity e){var p=shape(e);return p!=null&&p.boxes.isEmpty();}
    public record Shape(int[] states,List<AABB> boxes,int bottom,int top,int frameHealth,double width){
        static Shape of(int[] ids) {
            int[] states=ids.clone();
            int min=10,max=-1,frameHealth=0;double ext=0;
            for(int i=0;i<states.length;i++){
                var state=Block.stateById(states[i]);
                if(state.isAir())continue;
                var c=RobotAssembly.CELLS[i];
                min=Math.min(min,c.y());max=Math.max(max,c.y());
                if(c.part().equals("躯干"))frameHealth+=structuralHp(state);
                ext=Math.max(ext,Math.max(Math.max(Math.abs(c.x()-1),Math.abs(c.x())),Math.max(Math.abs(c.z()-.5),Math.abs(c.z()+.5))));
            }
            if(max<0)return new Shape(states,List.of(),0,0,0,0);
            var boxes=new ArrayList<AABB>();
            for(int y=min;y<=max;y++)for(int z=0;z<2;z++){
                int from=-2;
                for(int x=-1;x<=3;x++){
                    boolean occupied=false;
                    for(int i=0;i<states.length;i++){
                        var c=RobotAssembly.CELLS[i];
                        if(c.x()==x&&c.y()==y&&c.z()==z){occupied=!Block.stateById(states[i]).isAir();break;}
                    }
                    if(occupied&&from==-2)from=x;
                    if(!occupied&&from!=-2){
                        boxes.add(new AABB((from-1)*UNIT,(y-min)*UNIT,(z-.5)*UNIT,x*UNIT-UNIT,(y-min+1)*UNIT,(z+.5)*UNIT));
                        from=-2;
                    }
                }
            }
            return new Shape(states,List.copyOf(boxes),min,max+1,frameHealth,2*ext*UNIT);
        }
        double height(){return boxes.isEmpty()?0:(top-bottom)*UNIT;}
        float hp(){return Math.max(1,frameHealth);}
    }
    record Sync(UUID player,boolean active,int[] cells) implements CustomPacketPayload {
        static final Type<Sync> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","robot_body"));
        static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of(
            (b,m)->{b.writeUUID(m.player);b.writeBoolean(m.active);if(m.active)for(int c:m.cells)b.writeVarInt(c);},
            b->{UUID id=b.readUUID();boolean a=b.readBoolean();int[] cs=new int[RobotAssembly.CELLS.length];
                if(a)for(int i=0;i<cs.length;i++)cs[i]=b.readVarInt();return new Sync(id,a,cs);});
        public Type<Sync> type(){return TYPE;}
    }
    static void acceptClient(Player self,Sync data){
        if(data.active)CLIENT.put(data.player,Shape.of(data.cells));else CLIENT.remove(data.player);
        Player target=self.level().getPlayerByUUID(data.player);
        if(target!=null)target.refreshDimensions();
    }
    static void clearClient(){CLIENT.clear();}
    static void apply(ServerPlayer p,int[] states){
        var previous=SERVER.get(p);
        boolean lostLastPart=false;
        var attr=p.getAttribute(Attributes.MAX_HEALTH);
        if(attr!=null)attr.removeModifier(HP_ID);
        if(p.getTags().contains(TAG)){
            Shape s=Shape.of(states);SERVER.put(p,s);
            lostLastPart=previous!=null&&!previous.boxes.isEmpty()&&s.boxes.isEmpty();
            if(attr!=null)attr.addOrUpdateTransientModifier(new AttributeModifier(HP_ID,
                s.hp()-attr.getValue(),AttributeModifier.Operation.ADD_VALUE));
        }else SERVER.remove(p);
        p.refreshDimensions();if(p.getHealth()>p.getMaxHealth())p.setHealth(p.getMaxHealth());
        send(p,null);
        if(lostLastPart&&p.isAlive()&&!p.isCreative()&&!p.isSpectator())p.kill();
    }
    private static void send(ServerPlayer subject,ServerPlayer target){
        Shape s=SERVER.get(subject);
        Sync data=new Sync(subject.getUUID(),s!=null,s==null?null:s.states);
        if(target==null)PacketDistributor.sendToPlayersTrackingEntityAndSelf(subject,data);
        else PacketDistributor.sendToPlayer(target,data);
    }
    public static void leaveForAngel(ServerPlayer p){
        if(!p.removeTag(TAG))return;
        apply(p,new int[RobotAssembly.CELLS.length]);
    }
    static void hydrate(ServerPlayer p){
        if(p.getTags().contains(TAG)){var data=RobotAssembly.readBody(p);if(data!=null)apply(p,data);}
    }
    @SubscribeEvent public static void sizes(EntityEvent.Size e){
        var s=shape(e.getEntity());if(s==null||(!VOXEL_COLLISION&&!s.boxes.isEmpty()))return;
        float h=(float)s.height();
        e.setNewSize(EntityDimensions.scalable((float)s.width,h).withEyeHeight(Math.max(0,h-.09f)));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p)hydrate(p);
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e){
        if(e.getOriginal().getTags().contains(TAG))e.getEntity().addTag(TAG);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(e.getEntity() instanceof ServerPlayer p)hydrate(p);
    }
    @SubscribeEvent public static void watch(PlayerEvent.StartTracking e){
        if(e.getEntity() instanceof ServerPlayer observer&&e.getTarget() instanceof ServerPlayer p&&p.getTags().contains(TAG))send(p,observer);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var c=Commands.literal("robotform");
        for(String mode:new String[]{"on","off"}){
            c.then(Commands.literal(mode).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                var data=RobotAssembly.readBody(p);
                if(data==null)return 0;
                if(mode.equals("on"))p.addTag(TAG);else p.removeTag(TAG);
                apply(p,data);
                ctx.getSource().sendSuccess(()->Component.literal("机械试用: "+mode+"；占用件 "+(shape(p)==null?0:Arrays.stream(data).filter(i->!Block.stateById(i).isAir()).count())+"；最大生命 "+p.getMaxHealth()),false);
                return 1;
            }));
        }
        e.getDispatcher().register(c);
    }
    /** Sweep each occupied merged volume against actual world blocks. Empty modules are not shapes. */
    public static Vec3 move(Entity e,Vec3 input) {
        Shape s=shape(e);
        if(s==null||(!VOXEL_COLLISION&&!s.boxes.isEmpty()))return null;
        if(s.boxes.isEmpty()||input.lengthSqr()<1e-12)return input;
        AABB[] boxes=new AABB[s.boxes.size()];
        int yaw=Math.floorMod(Math.round(e.getYRot()/90f),4);
        for(int i=0;i<boxes.length;i++)boxes[i]=rotate(s.boxes.get(i),yaw).move(e.position());
        double dx=input.x,dy=input.y,dz=input.z;
        dy=axis(e,boxes,Direction.Axis.Y,dy,0,0,0);
        if(Math.abs(dx)>=Math.abs(dz)){
            dx=axis(e,boxes,Direction.Axis.X,dx,0,dy,0);
            dz=axis(e,boxes,Direction.Axis.Z,dz,dx,dy,0);
        }else{
            dz=axis(e,boxes,Direction.Axis.Z,dz,0,dy,0);
            dx=axis(e,boxes,Direction.Axis.X,dx,0,dy,dz);
        }
        return new Vec3(dx,dy,dz);
    }
    private static double axis(Entity e,AABB[] boxes,Direction.Axis axis,double n,double dx,double dy,double dz){
        if(Math.abs(n)<1e-7)return 0;
        for(AABB in:boxes){
            AABB b=in.move(dx,dy,dz);
            double x=axis==Direction.Axis.X?n:0,y=axis==Direction.Axis.Y?n:0,z=axis==Direction.Axis.Z?n:0;
            n=Shapes.collide(axis,b,e.level().getBlockCollisions(e,b.expandTowards(x,y,z)),n);
            if(Math.abs(n)<1e-7)return 0;
        }
        return n;
    }
    private static AABB rotate(AABB b,int r){
        return switch(r){
            case 1->new AABB(-b.maxZ,b.minY,b.minX,-b.minZ,b.maxY,b.maxX);
            case 2->new AABB(-b.maxX,b.minY,-b.maxZ,-b.minX,b.maxY,-b.minZ);
            case 3->new AABB(b.minZ,b.minY,-b.maxX,b.maxZ,b.maxY,-b.minX);
            default->b;
        };
    }
}
