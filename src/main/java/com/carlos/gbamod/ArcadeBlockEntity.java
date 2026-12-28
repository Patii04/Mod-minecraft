package com.carlos.gbamod;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Solo sirve para que el cliente pueda dibujar la pantalla. */
public class ArcadeBlockEntity extends BlockEntity {
    public ArcadeBlockEntity(BlockPos pos, BlockState state) {
        super(GbaMod.ARCADE_ENTITY.get(), pos, state);
    }
}
