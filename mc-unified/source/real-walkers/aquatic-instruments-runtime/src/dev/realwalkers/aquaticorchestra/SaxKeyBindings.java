package dev.realwalkers.aquaticorchestra;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=AquaticOrchestra.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class SaxKeyBindings {
    private static final String CATEGORY="key.categories.aquaticorchestra.sax";
    private static final int[] DEFAULTS={
        GLFW.GLFW_KEY_Q,GLFW.GLFW_KEY_W,GLFW.GLFW_KEY_E,GLFW.GLFW_KEY_SPACE,
        GLFW.GLFW_KEY_T,GLFW.GLFW_KEY_R,GLFW.GLFW_KEY_F,GLFW.GLFW_KEY_D,
        GLFW.GLFW_KEY_S,GLFW.GLFW_KEY_A,GLFW.GLFW_KEY_1,GLFW.GLFW_KEY_2,GLFW.GLFW_KEY_3,
        GLFW.GLFW_KEY_Z,GLFW.GLFW_KEY_X,GLFW.GLFW_KEY_C,GLFW.GLFW_KEY_V,
        GLFW.GLFW_KEY_B,GLFW.GLFW_KEY_G,GLFW.GLFW_KEY_4,GLFW.GLFW_KEY_5,GLFW.GLFW_KEY_6
    };
    private static final IKeyConflictContext CONTEXT=new IKeyConflictContext(){
        @Override public boolean isActive(){return SaxClient.manualInputActive();}
        // Main-game binds are handled by Minecraft outside this mode, and
        // intercepted before dispatch only for the selected sax keys inside it.
        @Override public boolean conflicts(IKeyConflictContext other){return other==this||other==KeyConflictContext.UNIVERSAL;}
    };
    private static final KeyMapping[] MAPPINGS=new KeyMapping[DEFAULTS.length];
    private static int down;
    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event){
        for(var key:SaxFingering.Key.values()){
            int i=key.ordinal();
            var binding=new KeyMapping("key.aquaticorchestra.sax."+key.name().toLowerCase(java.util.Locale.ROOT),CONTEXT,
                    InputConstants.Type.KEYSYM,DEFAULTS[i],CATEGORY);
            MAPPINGS[i]=binding;event.register(binding);
        }
    }
    static int fingers(){return down;}
    static void clear(){down=0;}
    static String display(int i){
        var mapping=MAPPINGS[i];
        return mapping==null||mapping.isUnbound()?"–":mapping.getTranslatedKeyMessage().getString();
    }
    public static boolean handle(long window,int key,int scancode,int action){
        if(!SaxClient.manualInputActive()||key==GLFW.GLFW_KEY_ESCAPE||
                key==GLFW.GLFW_KEY_F3||window!=Minecraft.getInstance().getWindow().getWindow())return false;
        var physical=InputConstants.getKey(key,scancode);
        boolean consume=false;
        for(int i=0;i<MAPPINGS.length;i++){
            if(!SaxClient.manualFingerAvailable(i))continue;
            var mapping=MAPPINGS[i];
            if(mapping==null||mapping.isUnbound()||!mapping.getKey().equals(physical))continue;
            int bit=1<<i;
            if(action==GLFW.GLFW_RELEASE){down&=~bit;consume=true;}
            else if(action==GLFW.GLFW_PRESS&&mapping.getKeyModifier().isActive(CONTEXT)){
                down|=bit;consume=true;
            }else if((down&bit)!=0)consume=true;
        }
        return consume;
    }
    private SaxKeyBindings(){}
}
