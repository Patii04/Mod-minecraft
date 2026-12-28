package com.carlos.gbamod;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(GbaMod.MOD_ID)
public class GbaMod {
    public static final String MOD_ID = "gbamod";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<GbaItem> GBA =
            ITEMS.register("gba", () -> new GbaItem(new Item.Properties().stacksTo(1)));

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredBlock<ArcadeBlock> ARCADE = BLOCKS.register("arcade",
            () -> new ArcadeBlock(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.METAL)));
    public static final DeferredItem<BlockItem> ARCADE_ITEM = ITEMS.registerSimpleBlockItem(ARCADE);

    public GbaMod(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::addToCreativeTab);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(GBA.get());
            event.accept(ARCADE_ITEM.get());
        }
    }
}
