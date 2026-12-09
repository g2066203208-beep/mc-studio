package io.github.mcstudio.handsonchest;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** Resolve the actual registered Property instance; a new equal-looking
 * BooleanProperty is not a valid StateHolder transition key. */
final class NativeProperties {
    private NativeProperties(){}
    static BooleanProperty bool(BlockState state,String name){
        for(var property:state.getProperties())
            if(property instanceof BooleanProperty b&&b.getName().equals(name))return b;
        return null;
    }
    static boolean value(BlockState state,String name){
        var p=bool(state,name);
        return p!=null&&state.getValue(p);
    }
}
