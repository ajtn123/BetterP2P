package dev.lasm.betterp2p

import dev.lasm.betterp2p.client.AdvancedMemoryCardMenu
import dev.lasm.betterp2p.item.ItemAdvancedMemoryCard
import dev.lasm.betterp2p.network.ModNetwork
import dev.lasm.betterp2p.network.data.MemoryInfo
import java.util.function.Supplier
import net.minecraft.core.component.DataComponentType
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.item.Item
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension
import net.neoforged.neoforge.common.tooltip.TooltipLocation
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent
import net.neoforged.neoforge.event.RegisterTooltipAppendersEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.registries.DeferredHolder
import net.neoforged.neoforge.registries.DeferredRegister
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Logger
import thedarkcolour.kotlinforforge.neoforge.forge.MOD_BUS
import thedarkcolour.kotlinforforge.neoforge.forge.runForDist

@Mod(BetterP2P.MOD_ID)
object BetterP2P {
    val proxy: CommonProxy =
        runForDist({ Supplier { ClientProxy() } }, { Supplier { CommonProxy() } }).get()

    const val MOD_ID = "betterp2p"

    val logger: Logger = LogManager.getLogger(MOD_ID)

    val ITEMS: DeferredRegister.Items = DeferredRegister.createItems(MOD_ID)
    val ADVANCED_MEMORY_CARD_ITEM: DeferredHolder<Item, ItemAdvancedMemoryCard> =
        ITEMS.registerItem("advanced_memory_card", ::ItemAdvancedMemoryCard)

    val MENUS: DeferredRegister<MenuType<*>> = DeferredRegister.create(Registries.MENU, MOD_ID)
    val ADVANCED_MEMORY_CARD_MENU: DeferredHolder<MenuType<*>, MenuType<AdvancedMemoryCardMenu>> =
        MENUS.register(
            "advanced_memory_card",
            Supplier {
                IMenuTypeExtension.create { id, _, buffer ->
                    AdvancedMemoryCardMenu(id, MemoryInfo.STREAM_CODEC.decode(buffer))
                }
            },
        )

    val DATA_COMPONENTS: DeferredRegister.DataComponents =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MOD_ID)
    val MEMORY_INFO: DeferredHolder<DataComponentType<*>, DataComponentType<MemoryInfo>> =
        DATA_COMPONENTS.registerComponentType("memory_info") { builder ->
            builder.persistent(MemoryInfo.CODEC).networkSynchronized(MemoryInfo.STREAM_CODEC)
        }

    init {
        ITEMS.register(MOD_BUS)
        MENUS.register(MOD_BUS)
        DATA_COMPONENTS.register(MOD_BUS)
        NeoForge.EVENT_BUS.addListener(::onPlayerQuit)
        MOD_BUS.addListener(ModNetwork::registerNetwork)
        MOD_BUS.addListener(::onBuildCreativeModeTabContents)
        MOD_BUS.addListener(::registerTooltips)
    }

    private fun registerTooltips(event: RegisterTooltipAppendersEvent) {
        event.registerAppender(TooltipLocation.POST_CUSTOM) { stack, _, _, _, _, lines ->
            (stack.item as? ItemAdvancedMemoryCard)?.appendMode(stack, lines)
        }
    }

    fun onPlayerQuit(event: PlayerEvent.PlayerLoggedOutEvent) {
        ModNetwork.removeConnection(event.entity)
    }

    fun onBuildCreativeModeTabContents(event: BuildCreativeModeTabContentsEvent) {
        if (
            event.tabKey ==
                ResourceKey.create(
                    Registries.CREATIVE_MODE_TAB,
                    Identifier.fromNamespaceAndPath("ae2", "main"),
                )
        )
            event.accept(ADVANCED_MEMORY_CARD_ITEM.get())
    }
}
