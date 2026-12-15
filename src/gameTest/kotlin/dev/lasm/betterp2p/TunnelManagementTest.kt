package dev.lasm.betterp2p

import appeng.api.util.AEColor
import appeng.blockentity.networking.CableBusBlockEntity
import appeng.core.definitions.AEBlocks
import appeng.core.definitions.AEParts
import appeng.parts.p2p.MEP2PTunnelPart
import appeng.parts.p2p.RedstoneP2PTunnelPart
import com.mojang.serialization.JsonOps
import dev.lasm.betterp2p.network.data.BetterP2PCodecs
import dev.lasm.betterp2p.network.data.GridServerCache
import dev.lasm.betterp2p.network.data.MemoryInfo
import dev.lasm.betterp2p.network.data.TUNNEL_ANY
import dev.lasm.betterp2p.network.data.toLoc
import io.netty.buffer.Unpooled
import java.util.Optional
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.item.crafting.CraftingInput
import net.minecraft.world.item.crafting.CraftingRecipe
import net.minecraft.world.level.GameType
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.registries.RegisterEvent

@EventBusSubscriber(modid = BetterP2P.MOD_ID)
object TunnelManagementTest {
    @SubscribeEvent
    fun register(event: RegisterEvent) {
        event.register(Registries.TEST_FUNCTION) { registry ->
            registry.register(
                Identifier.fromNamespaceAndPath(BetterP2P.MOD_ID, "tunnel_management"),
                ::test,
            )
        }
    }

    private fun test(helper: GameTestHelper) {
        val inputPos = BlockPos.ZERO
        val outputPos = inputPos.east()
        val player = helper.makeMockPlayer(GameType.CREATIVE)
        helper.setBlock(inputPos.below(), AEBlocks.CREATIVE_ENERGY_CELL.block())
        val input = placeTunnel(helper, inputPos, Direction.WEST)
        val output = placeTunnel(helper, outputPos, Direction.EAST)
        val second = placeTunnel(helper, inputPos.south(), Direction.SOUTH)

        helper
            .startSequence()
            .thenExecuteAfter(8) {
                val grid = input.gridNode?.grid
                helper.assertTrue(
                    grid != null && grid === output.gridNode?.grid,
                    "Fixture tunnels must share one AE2 grid",
                )
                val cache = GridServerCache(checkNotNull(grid), player, TUNNEL_ANY)
                val inputLoc = input.toLoc()
                val outputLoc = output.toLoc()
                val discovered = cache.retrieveP2PList()
                helper.assertTrue(discovered.size == 3, "All P2P tunnels must be discovered")

                helper.assertTrue(
                    cache.linkP2P(inputLoc, outputLoc) != null,
                    "The input and output must link",
                )
                helper.assertTrue(
                    input.frequency != 0.toShort() && input.frequency == output.frequency,
                    "Both tunnels must use the same nonzero frequency",
                )
                helper.assertTrue(
                    !input.isOutput && output.isOutput,
                    "Linking must assign input and output roles",
                )
                helper.assertTrue(
                    cache.linkP2P(second.toLoc(), outputLoc, true) != null &&
                        !second.isOutput && !input.isOutput && second.frequency == input.frequency,
                    "Adding an input must preserve the existing input",
                )
                helper.assertTrue(
                    cache.renameP2P(inputLoc, "Fixture link"),
                    "The linked input must be renameable",
                )
                helper.assertTrue(
                    listOf(input, second, output).all { it.getCustomName()?.string == "Fixture link" },
                    "Rename every member of the frequency",
                )
                cache.unlinkP2P(second.toLoc())
                helper.assertTrue(output.input === input, "Restore the surviving input")

                val redstone =
                    checkNotNull(BetterP2P.proxy.getP2PFromClass(RedstoneP2PTunnelPart::class.java))
                helper.assertTrue(
                    cache.changeAllP2Ps(outputLoc, redstone),
                    "The linked group must convert to redstone",
                )
                val converted = cache.retrieveP2PList()
                helper.assertTrue(
                    converted.count { it.type == redstone.index } == 2,
                    "Both converted tunnels must be discovered as redstone",
                )
                helper.assertTrue(
                    converted.filter { it.type == redstone.index }.map { it.frequency }.distinct().size == 1,
                    "Conversion must preserve the linked frequency",
                )
                helper.assertTrue(
                    cache.unlinkP2P(outputLoc)?.frequency == 0.toShort(),
                    "Unlinking must clear the output frequency",
                )

                checkCardAndCodecs(
                    helper,
                    MemoryInfo(Optional.of(inputLoc), input.frequency, type = redstone.index),
                    converted.first { it.type == redstone.index },
                )
            }
            .thenSucceed()
    }

    private fun placeTunnel(
        helper: GameTestHelper,
        pos: BlockPos,
        side: Direction,
    ): MEP2PTunnelPart {
        helper.setBlock(pos, AEBlocks.CABLE_BUS.block())
        val host = helper.getBlockEntity(pos, CableBusBlockEntity::class.java)
        checkNotNull(host.addPart(AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT), null, null))
        return checkNotNull(host.addPart(AEParts.ME_P2P_TUNNEL.get(), side, null))
    }

    private fun checkCardAndCodecs(
        helper: GameTestHelper,
        info: MemoryInfo,
        tunnel: dev.lasm.betterp2p.network.data.P2PInfo,
    ) {
        val card = BetterP2P.ADVANCED_MEMORY_CARD_ITEM.get().defaultInstance
        helper.assertTrue(
            card.has(BetterP2P.MEMORY_INFO.get()),
            "The card must have its memory data component",
        )
        val recipe =
            helper.level.server.recipeManager
                .byKey(
                    ResourceKey.create(
                        Registries.RECIPE,
                        Identifier.fromNamespaceAndPath(BetterP2P.MOD_ID, "advanced_memory_card"),
                    )
                )
                .orElseThrow()
                .value()
        val ingredients =
            CraftingInput.of(
                2,
                1,
                listOf(
                    appeng.core.definitions.AEItems.MEMORY_CARD.stack(),
                    appeng.core.definitions.AEItems.NETWORK_TOOL.stack(),
                ),
            )
        helper.assertTrue(
            recipe is CraftingRecipe && recipe.matches(ingredients, helper.level),
            "The card recipe must accept an AE2 memory card and network tool",
        )

        val saved = MemoryInfo.CODEC.encodeStart(JsonOps.INSTANCE, info).getOrThrow()
        helper.assertTrue(
            MemoryInfo.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow() == info,
            "Saving the card must preserve its selected tunnel, frequency and type",
        )
        val packet = Unpooled.buffer()
        try {
            BetterP2PCodecs.P2P_INFO_STREAM.encode(packet, tunnel)
            val decoded = BetterP2PCodecs.P2P_INFO_STREAM.decode(packet)
            helper.assertTrue(
                decoded == tunnel &&
                    decoded.frequency == tunnel.frequency &&
                    decoded.name == tunnel.name &&
                    decoded.output == tunnel.output &&
                    decoded.hasChannel == tunnel.hasChannel &&
                    decoded.channels == tunnel.channels &&
                    decoded.type == tunnel.type &&
                    !packet.isReadable,
                "Tunnel data must survive encoding and decoding",
            )
        } finally {
            packet.release()
        }
    }
}
