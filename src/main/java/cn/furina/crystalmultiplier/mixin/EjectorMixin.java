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
 * <p>Mekanism's {@link TileComponentEjector} does not eject items every tick: {@code tickServer()}
 * keeps a private {@code tickDelay} counter, drops it by one each tick and only runs
 * {@code outputItems()} when it reaches zero, after which {@code outputItems()} arms it again with
 * {@code tickDelay = 10}. That is the 10 tick (0.5 s) item eject interval every Mekanism machine has.
 * Zeroing the counter at the start of the tick makes the machine eject on every single tick.</p>
 *
 * <p>Only our own Crystal Multiplier is affected, and only when {@code machine.ejectEveryTick}
 * (on by default) is on. Every other Mekanism machine - the vanilla machines, factories and addon
 * machines - keeps its default 10 tick interval; this mixin never touches them. Non item
 * transmission types (gas, fluid, energy) never used the counter in the first place.</p>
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
