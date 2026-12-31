package cn.furina.crystalmultiplier.client.event;

import cn.furina.crystalmultiplier.registry.ModRegistry;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import mekanism.client.ClientRegistrationUtil;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import cn.furina.crystalmultiplier.client.screen.ProcessingMachineScreen;

/** Registers the processing machine screen next to the crystal multiplier screen. */
@Mod.EventBusSubscriber(modid = CrystalMultiplierMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ProcessingMachineClient {

    private ProcessingMachineClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ClientRegistrationUtil.registerScreen(
                ModRegistry.PROCESSING_CONTAINER, ProcessingMachineScreen::new));
    }
}
