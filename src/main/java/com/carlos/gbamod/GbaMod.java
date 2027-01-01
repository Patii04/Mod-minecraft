package com.carlos.gbamod;

import com.carlos.gbamod.client.ClientSetup;
import com.carlos.gbamod.net.ArcadeSessions;
import com.carlos.gbamod.net.Network;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(GbaMod.MOD_ID)
public class GbaMod {
    public static final String MOD_ID = "gbamod";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<GbaItem> GBA =
            ITEMS.register("gba", () -> new GbaItem(new Item.Properties().stacksTo(1)));

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    // Tres muebles, uno por franja del día. "arcade" es el de noche y conserva su nombre para no perder
    // las máquinas ya puestas.
    public static final DeferredBlock<ArcadeBlock> ARCADE = cabinet("arcade");
    public static final DeferredBlock<ArcadeBlock> ARCADE_MORNING = cabinet("arcade_manana");
    public static final DeferredBlock<ArcadeBlock> ARCADE_SUNSET = cabinet("arcade_tarde");
    public static final DeferredItem<BlockItem> ARCADE_ITEM = ITEMS.registerSimpleBlockItem(ARCADE);
    public static final DeferredItem<BlockItem> ARCADE_MORNING_ITEM = ITEMS.registerSimpleBlockItem(ARCADE_MORNING);
    public static final DeferredItem<BlockItem> ARCADE_SUNSET_ITEM = ITEMS.registerSimpleBlockItem(ARCADE_SUNSET);

    private static DeferredBlock<ArcadeBlock> cabinet(String name) {
        return BLOCKS.register(name,
                () -> new ArcadeBlock(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.METAL).noOcclusion()
                        // La pantalla encendida alumbra un poco
                        .lightLevel(state -> state.getValue(ArcadeBlock.LIT)
                                && state.getValue(ArcadeBlock.HALF) == DoubleBlockHalf.UPPER ? 9 : 0)));
    }

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArcadeBlockEntity>> ARCADE_ENTITY =
            ENTITIES.register("arcade",
                    () -> BlockEntityType.Builder.of(ArcadeBlockEntity::new,
                            ARCADE.get(), ARCADE_MORNING.get(), ARCADE_SUNSET.get()).build(null));

    public GbaMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        ENTITIES.register(modBus);
        modBus.addListener(Network::register);
        NeoForge.EVENT_BUS.addListener(ArcadeSessions::onTick);
        NeoForge.EVENT_BUS.addListener(ArcadeSessions::onLogout);
        NeoForge.EVENT_BUS.addListener(ArcadeSessions::onStopping);
        NeoForge.EVENT_BUS.addListener(ArcadeSessions::onStopped);
        if (FMLEnvironment.dist.isClient()) {
            ClientSetup.init(modBus);
        }
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(this::addToCreativeTab);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(GBA.get());
            event.accept(ARCADE_MORNING_ITEM.get());
            event.accept(ARCADE_SUNSET_ITEM.get());
            event.accept(ARCADE_ITEM.get());
        }
    }
}
