package cn.furina.crystalmultiplier.client.event;

import cn.furina.crystalmultiplier.registry.ModRegistry;

import cn.furina.crystalmultiplier.CrystalMultiplierMod;
import mekanism.client.ClientRegistrationUtil;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import cn.furina.crystalmultiplier.client.screen.CraftingMachineScreen;

/** Registers the crafting machine screen. */
@EventBusSubscriber(modid = CrystalMultiplierMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CraftingMachineClient {

    private CraftingMachineClient() {
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        ClientRegistrationUtil.registerScreen(event, ModRegistry.CRAFTING_CONTAINER, CraftingMachineScreen::new);
    }
}
