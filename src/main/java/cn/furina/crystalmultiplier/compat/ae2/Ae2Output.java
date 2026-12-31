package cn.furina.crystalmultiplier.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import cn.furina.crystalmultiplier.compat.ae2.AeOutputCapable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Pushes the produced items straight into the ME network of the cable / interface that touches
 * the machine (the "产物回网" behaviour of Productive Bees Genesis, reduced to what this machine
 * needs).
 *
 * <p>The machine is not an AE2 grid node itself, so a cable next to it is still enough: every tick
 * the six neighbours are asked for their {@link IInWorldGridNodeHost} node, and every neighbour
 * that is booted on a grid with a storage service is collected (de-duplicated per grid). When one
 * network is full the next one is tried, so a machine touching two networks does not stall while
 * the other has room. Nothing is cached on purpose - a cached {@link MEStorage} would keep
 * accepting items after the player cuts the cable, which would silently void the output. When
 * there is no network the method returns 0 and the normal Mekanism ejector keeps handling the
 * slots.</p>
 *
 * <p>Written against {@link AeOutputCapable}, so both the crystal multiplier and the processing
 * machine use it. Only loaded when AE2 is present; see {@link Ae2Compat}.</p>
 */
final class Ae2Output {

    private static final IActionSource SOURCE = IActionSource.empty();

    private Ae2Output() {
    }

    /**
     * Inserts {@code amount} of {@code stack} into an adjacent ME network right away, without the
     * item ever touching the output slots.
     *
     * @param simulate {@code true} to only ask the network whether it would take the items
     * @return how many items the network accepted (all of them when {@code simulate} is set)
     */
    static int insert(AeOutputCapable machine, ItemStack stack, int amount, boolean simulate) {
        if (amount <= 0 || stack.isEmpty()) {
            return 0;
        }
        Level level = machine.getLevel();
        if (level == null || level.isClientSide) {
            return 0;
        }
        List<MEStorage> storages = findStorages(level, machine.getBlockPos(), machine);
        if (storages.isEmpty()) {
            return 0;
        }
        AEItemKey key = AEItemKey.of(stack);
        if (key == null) {
            return 0;
        }
        // 机器可能同时贴着多个 ME 网络：按顺序累加，第一个满了还能落到下一个。
        int remaining = amount;
        for (MEStorage storage : storages) {
            if (remaining <= 0) {
                break;
            }
            long accepted = storage.insert(key, remaining, simulate ? Actionable.SIMULATE : Actionable.MODULATE, SOURCE);
            if (accepted > 0L) {
                remaining -= (int) Math.min(accepted, (long) remaining);
            }
        }
        return amount - remaining;
    }

    static int drain(AeOutputCapable machine) {
        Level level = machine.getLevel();
        if (level == null || level.isClientSide) {
            return 0;
        }
        if (machine.aeStoredCount() <= 0) {
            // Idle machine: do not even walk the six neighbours, this runs every tick.
            return 0;
        }
        List<MEStorage> storages = findStorages(level, machine.getBlockPos(), machine);
        if (storages.isEmpty()) {
            return 0;
        }
        int drained = 0;
        // Products may be spread over several output slots, so every one of them is offered.
        for (var output : machine.getOutputSlots()) {
            ItemStack stack = output.getStack();
            if (stack.isEmpty()) {
                continue;
            }
            AEItemKey key = AEItemKey.of(stack);
            if (key == null) {
                continue;
            }
            // 用槽位的总存量而不是可见栈数量：1.21.1 的 CrystalSlot 把超出物品堆叠上限的部分藏在
            // extra 里，getCount() 才是真实总量（1.20.1 两者相同），否则每 tick 只能搬走 64 个。
            int remaining = output.getCount();
            for (MEStorage storage : storages) {
                if (remaining <= 0) {
                    break;
                }
                long accepted = storage.insert(key, remaining, Actionable.MODULATE, SOURCE);
                if (accepted > 0L) {
                    int moved = machine.aeShrinkStored((int) Math.min(accepted, Integer.MAX_VALUE));
                    drained += moved;
                    remaining -= moved;
                }
            }
        }
        return drained;
    }

    /** Total stored amount of {@code item} in the reachable network. */
    static long storedAmount(AeOutputCapable machine, ItemStack item) {
        Level level = machine.getLevel();
        if (level == null || level.isClientSide || item.isEmpty()) {
            return 0L;
        }
        IGrid grid = network(machine);
        if (grid == null) {
            return 0L;
        }
        AEItemKey key = AEItemKey.of(item);
        if (key == null) {
            return 0L;
        }
        IStorageService storage = grid.getService(IStorageService.class);
        if (storage == null) {
            return 0L;
        }
        return storage.getInventory().getAvailableStacks().get(key);
    }

    /** The booted grid of the machine's neighbourhood, or {@code null}. */
    static IGrid network(AeOutputCapable machine) {
        Level level = machine.getLevel();
        if (level == null || level.isClientSide) {
            return null;
        }
        Direction hint = machine.getAeSideHint();
        if (hint != null) {
            IGrid grid = gridAt(level, machine.getBlockPos(), hint);
            if (grid != null) {
                return grid;
            }
            machine.setAeSideHint(null);
        }
        for (Direction side : Direction.values()) {
            IGrid grid = gridAt(level, machine.getBlockPos(), side);
            if (grid != null) {
                machine.setAeSideHint(side);
                return grid;
            }
        }
        return null;
    }

    /**
     * Every ME network reachable from the machine's six neighbours (the side that worked last time
     * is tried first). Networks are de-duplicated by grid identity, so a cable wrapped around two
     * sides of the machine is still only offered once. The MEStorage itself is never cached.
     */
    private static List<MEStorage> findStorages(Level level, BlockPos origin, AeOutputCapable machine) {
        Direction hint = machine.getAeSideHint();
        List<MEStorage> storages = new ArrayList<>(2);
        List<IGrid> grids = new ArrayList<>(2);
        boolean hintWorked = hint != null && collect(level, origin, hint, storages, grids);
        Direction firstWorking = hintWorked ? hint : null;
        for (Direction side : Direction.values()) {
            if (side == hint) {
                continue;
            }
            if (collect(level, origin, side, storages, grids) && firstWorking == null) {
                firstWorking = side;
            }
        }
        if (hint != null && !hintWorked) {
            machine.setAeSideHint(firstWorking);
        } else if (firstWorking != null && !firstWorking.equals(hint)) {
            machine.setAeSideHint(firstWorking);
        }
        return storages;
    }

    /** Adds the network storage behind one side unless the same grid was already collected. */
    private static boolean collect(Level level, BlockPos origin, Direction side,
                                   List<MEStorage> storages, List<IGrid> grids) {
        IGrid grid = gridAt(level, origin, side);
        if (grid == null) {
            return false;
        }
        for (IGrid known : grids) {
            if (known == grid) {
                return false;
            }
        }
        IStorageService service = grid.getService(IStorageService.class);
        if (service == null) {
            return false;
        }
        grids.add(grid);
        storages.add(service.getInventory());
        return true;
    }

    /** The booted grid behind one specific side, or {@code null}. */
    private static IGrid gridAt(Level level, BlockPos origin, Direction side) {
        BlockPos neighbour = origin.relative(side);
        if (!level.isLoaded(neighbour)) {
            return null;
        }
        IInWorldGridNodeHost host = GridHelper.getNodeHost(level, neighbour);
        if (host == null) {
            return null;
        }
        IGridNode node = host.getGridNode(side.getOpposite());
        if (node == null) {
            // Cables and interfaces expose their node on the sides they actually connect to;
            // fall back to any side of the neighbour so a cable that only meets the machine
            // through a part is still found.
            for (Direction other : Direction.values()) {
                node = host.getGridNode(other);
                if (node != null) {
                    break;
                }
            }
        }
        if (node == null || !node.hasGridBooted()) {
            return null;
        }
        return node.getGrid();
    }
}
