package cn.furina.crystalmultiplier;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import cn.furina.crystalmultiplier.recipe.auto.AutoCrystalRecipes;
import cn.furina.crystalmultiplier.recipe.auto.AutoProcessingRecipes;
import cn.furina.crystalmultiplier.registry.ModRegistry;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * 模组入口（NeoForge 1.21.1），只做装配三件事：
 * <ol>
 *   <li>注册 common 配置（{@link CrystalMultiplierConfig}）；</li>
 *   <li>让 {@link ModRegistry} 把方块 / 方块实体 / 菜单 / 配方类型 / 创造模式分页挂到 mod 事件总线；</li>
 *   <li>挂世界事件监听：数据包重载时注入自动配方（{@link AutoCrystalRecipes} /
 *       {@link AutoProcessingRecipes}）。</li>
 * </ol>
 * 机器逻辑在 machine 包，配方在 recipe 包，客户端在 client 包，可选模组兼容在 compat 包。
 */
@Mod(CrystalMultiplierMod.MODID)
public class CrystalMultiplierMod {

    /** 模组 id，同时是所有注册表命名空间与语言键前缀。 */
    public static final String MODID = "crystal_multiplier";

    public CrystalMultiplierMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CrystalMultiplierConfig.SPEC);
        ModRegistry.register(modBus);
        // Addon crystals (lattra / redstone) have no datapack json: the recipe is generated at
        // reload time whenever the addon mod and its item are actually present.
        NeoForge.EVENT_BUS.addListener(CrystalMultiplierMod::onAddReloadListeners);
    }

    private static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AutoCrystalRecipes(event.getServerResources().getRecipeManager()));
        event.addListener(new AutoProcessingRecipes(event.getServerResources().getRecipeManager()));
    }
}
