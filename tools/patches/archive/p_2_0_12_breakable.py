#!/usr/bin/env python3
"""2.0.12: make the processing machine breakable again.

Mekanism's BlockTile#getDestroyProgress asks ISecurityUtils.canAccess(player, tile) first and
returns 0.0F when that fails. Our block type has no Attributes.SECURITY, so the tile carries no
security component and the check fails -> the machine was literally unbreakable ("挖不动").

This patch overrides getDestroyProgress with the vanilla formula, so mining works with or without a
security component. Run from the repository root.
"""
import io
import os

METHOD = '''
    /**
     * Mining speed.
     *
     * <p>{@link mekanism.common.block.prefab.BlockTile#getDestroyProgress} asks Mekanism's security
     * system first and returns {@code 0.0F} when the tile has no security component, which made this
     * machine impossible to break. The vanilla formula is used instead, so the machine can always be
     * mined - it has no owner and no access list.</p>
     */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos,
                                       @Nullable BlockEntity tile) {
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness == -1.0F) {
            return 0.0F;
        }
        int divisor = player.hasCorrectToolForDrops(state) ? 30 : 100;
        return player.getDestroySpeed(state) / hardness / (float) divisor;
    }
'''

IMPORTS = [
    ('import net.minecraft.world.level.block.state.BlockState;',
     'import net.minecraft.world.entity.player.Player;\n'
     'import net.minecraft.world.level.BlockGetter;\n'
     'import net.minecraft.world.level.block.entity.BlockEntity;\n'
     'import net.minecraft.world.level.block.state.BlockState;\n'
     'import org.jetbrains.annotations.Nullable;'),
]

for tree in ['', 'versions/1.21.1/']:
    path = os.path.join(tree, 'src/main/java/cn/furina/crystalmultiplier/content/ProcessingMachineBlock.java')
    with io.open(path, encoding='utf-8') as handle:
        source = handle.read()
    if 'getDestroyProgress' in source:
        print('already patched:', path)
        continue
    for old, new in IMPORTS:
        if new.split('\n')[0] not in source:
            source = source.replace(old, new, 1)
    # insert before the final closing brace
    index = source.rstrip().rfind('}')
    source = source[:index] + METHOD + '}\n'
    with io.open(path, 'w', encoding='utf-8') as handle:
        handle.write(source)
    print('patched:', path)
