package dev.realwalkers.currency;

import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class AngelWalletScreen {
    private static final ResourceLocation SLOT=ResourceLocation.withDefaultNamespace("container/slot");
    @SubscribeEvent public static void render(ScreenEvent.Render.Post e) {
        if(!(e.getScreen() instanceof InventoryScreen inventory))return;
        var mc=Minecraft.getInstance();
        if(mc.player==null)return;
        var wallet=AngelWallet.equipped(mc.player);
        if(wallet.isEmpty())return;
        int x=inventory.getGuiLeft()+178,y=inventory.getGuiTop()+7;
        if(x+18>inventory.width)x=inventory.getGuiLeft()+2;
        var gui=e.getGuiGraphics();
        long units=AngelWallet.balance(wallet);
        int tier=AngelCoinValue.TIERS;
        while(tier>1&&AngelCoinValue.count(units,tier)==0)tier--;
        gui.blitSprite(SLOT,x,y,18,18);
        var coin=new ItemStack(BuiltInRegistries.ITEM.get(AngelCoins.id(tier)));
        gui.renderItem(units>0?coin:wallet,x+1,y+1);
        if(units>0) {
            long n=AngelCoinValue.count(units,tier);
            gui.renderItemDecorations(mc.font,coin,x+1,y+1,n>99?"99+":Long.toString(n));
        }
        if(e.getMouseX()>=x&&e.getMouseX()<x+18&&e.getMouseY()>=y&&e.getMouseY()<y+18){
            var lines=new ArrayList<Component>();
            lines.add(wallet.getHoverName());
            for(int i=AngelCoinValue.TIERS;i>=1;i--){
                long n=AngelCoinValue.count(units,i);
                if(n>0)lines.add(Component.translatable(BuiltInRegistries.ITEM.get(AngelCoins.id(i)).getDescriptionId()).append(" × "+n));
            }
            if(units==0)lines.add(Component.translatableWithFallback("item.realwalkers.angel_wallet.empty","Empty"));
            gui.renderComponentTooltip(mc.font,lines,e.getMouseX(),e.getMouseY());
        }
    }
    private AngelWalletScreen(){}
}
