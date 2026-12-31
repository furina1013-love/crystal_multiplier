package cn.furina.crystalmultiplier.mixin;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import cn.furina.crystalmultiplier.machine.multiplier.CrystalMultiplierBlockEntity;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.TileComponentEjector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes the ejector of a machine push its finished products out of the output slots every tick.
 *
 * <p>Mekanism 10.7's {@link TileComponentEjector} still keeps the item eject interval in a private
 * {@code tickDelay} counter: {@code tickServer()} drops it by one each tick and only runs
 * {@code outputItems()} when it hits zero, after which the counter is re-armed with 10. There is no
 * public hook to change that interval (the rate suppliers in the constructors only size the amount
 * per ejection for chemicals/fluids/energy), so a mixin is required for the "every tick" feature.
 * Zeroing the counter at the head of the tick makes the machine eject on every single tick.</p>
 *
 * <p>Only our own Crystal Multiplier is affected, and only when {@code machine.ejectEveryTick}
 * (on by default) is on. Every other Mekanism machine - the vanilla machines, factories and addon
 * machines - keeps its default 10 tick interval; this mixin never touches them. Non item
 * transmission types never used the counter in the first place.</p>
 *
 * <p>1.21.1 note: this needs a mixin config; the build has to register it (the mods.toml
 * {@code [[mixins]]} block plus the moddev/mixin gradle wiring) - see the accompanying
 * {@code crystal_multiplier.mixins.json}.</p>
 */
@Mixin(TileComponentEjector.class)
public abstract class EjectorMixin {

    @Shadow
    private TileEntityMekanism tile;

    @Shadow
    private int tickDelay;

    @Inject(method = "tickServer", at = @At("HEAD"), remap = false)
    private void crystal$ejectEveryTick(CallbackInfo ci) {
        // 只动本模组的水晶增殖机：其它 Mekanism 机器（本体 / 工厂 / 附属）保持默认 10 tick 间隔。
        if (this.tile instanceof CrystalMultiplierBlockEntity && CrystalMultiplierConfig.ejectEveryTick()) {
            this.tickDelay = 0;
        }
    }
}
