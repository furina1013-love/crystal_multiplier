package cn.furina.crystalmultiplier.debug;

import cn.furina.crystalmultiplier.config.CrystalMultiplierConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.RegisterCommandsEvent;
import cn.furina.crystalmultiplier.machine.processor.ProcessingMachineBlockEntity;
import cn.furina.crystalmultiplier.machine.processor.ProcessingSlot;
import cn.furina.crystalmultiplier.recipe.ProcessingRecipe;

/**
 * Debug command used by the headless integration tests: it feeds a placed machine through the very
 * same item handler a hopper or a pipe would use, then prints how the items ended up in the slots.
 *
 * <p>Only registered when {@code debugMode} is on, so it can never be used on a normal server.</p>
 */
public final class ProcessingDebugCommand {

    private ProcessingDebugCommand() {
    }

    public static void register(RegisterCommandsEvent event) {
        if (!CrystalMultiplierConfig.debugMode()) {
            return;
        }
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("crystal_debug")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("machine")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> describe(context.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                .then(Commands.literal("feed")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                                        .executes(context -> feed(context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos"),
                                                IntegerArgumentType.getInteger(context, "count")))))));
    }

    /**
     * Writes the state of one placed machine into {@code config/crystal_multiplier-debug.txt} and
     * repeats it in chat: columns, per-column progress/energy, every slot and the AE switch. This is
     * the in-game counterpart of the headless tests, without needing a server run.
     */
    private static int describe(CommandSourceStack source, BlockPos pos) {
        BlockEntity tile = source.getLevel().getBlockEntity(pos);
        if (!(tile instanceof ProcessingMachineBlockEntity machine)) {
            source.sendFailure(Component.literal("not a processing machine at " + pos));
            return 0;
        }
        CrystalMultiplierDebug.section("machine at " + pos + " (" + machine.getTier().getSerializedName() + ")");
        CrystalMultiplierDebug.line("- columns=" + machine.getColumnCount()
                + " active=" + machine.getActive()
                + " aeOutput=" + machine.isAeOutputEnabled()
                + " energy=" + machine.getEnergyContainer().getEnergy());
        for (int column = 0; column < machine.getColumnCount(); column++) {
            CrystalMultiplierDebug.line("  column " + column
                    + ": progress=" + String.format(java.util.Locale.ROOT, "%.2f", machine.getScaledProgress(column))
                    + " ticks=" + machine.getTicksRequired(column)
                    + " energy/t=" + machine.getEnergyPerTick(column));
        }
        int index = 0;
        for (ProcessingSlot slot : machine.getInputSlots()) {
            CrystalMultiplierDebug.line("  input[" + index++ + "] " + slot.getStack());
        }
        index = 0;
        for (ProcessingSlot slot : machine.getOutputSlots()) {
            CrystalMultiplierDebug.line("  output[" + index++ + "] " + slot.getStack());
        }
        CrystalMultiplierDebug.flush();
        source.sendSuccess(() -> Component.literal("wrote machine at " + pos + " to the debug file"), false);
        return 1;
    }

    private static int feed(CommandSourceStack source, BlockPos pos, int count) {
        BlockEntity tile = source.getLevel().getBlockEntity(pos);
        if (!(tile instanceof ProcessingMachineBlockEntity machine)) {
            source.sendFailure(Component.literal("not a processing machine at " + pos));
            return 0;
        }
        var handler = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).resolve();
        if (handler.isEmpty()) {
            source.sendSuccess(() -> Component.literal("no item handler on UP"), false);
            return 0;
        }
        ItemStack stack = new ItemStack(Items.GOLD_INGOT, count);
        ItemStack rest = handler.get().insertItem(0, stack, false);
        StringBuilder line = new StringBuilder();
        for (ProcessingSlot slot : machine.getInputSlots()) {
            line.append(slot.getStack().getCount()).append(' ');
        }
        // why an insertion may have been refused
        ItemStack probe = new ItemStack(Items.GOLD_INGOT, 1);
        ProcessingRecipe recipe = machine.findRecipe(probe);
        String why = "slots=" + handler.get().getSlots()
                + " recipe=" + (recipe == null ? "none" : recipe.getId())
                + " valid=" + machine.getInputSlot().isItemValid(probe)
                + " canInsert=" + machine.canInsertInputPublic(probe)
                + " outputAccept=" + machine.getOutputSlot().insertItem(new ItemStack(Items.GOLD_INGOT, 1),
                        mekanism.api.Action.SIMULATE, mekanism.api.AutomationType.INTERNAL).getCount();
        String summary = "inserted " + (count - rest.getCount()) + ", inputs=[" + line.toString().trim() + "] " + why;
        source.sendSuccess(() -> Component.literal(summary), false);
        return count - rest.getCount();
    }
}
