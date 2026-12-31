package dev.lasm.betterp2p.item

import appeng.api.networking.IInWorldGridNodeHost
import appeng.api.parts.IPartHost
import appeng.parts.p2p.P2PTunnelPart
import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.client.ClientCache
import dev.lasm.betterp2p.network.ModNetwork
import dev.lasm.betterp2p.network.data.*
import dev.lasm.betterp2p.util.p2p.getTypeIndex
import java.util.Optional
import java.util.function.Consumer
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.item.context.UseOnContext
import net.minecraft.world.level.Level

class ItemAdvancedMemoryCard(properties: Properties) :
    Item(properties.stacksTo(1).component(BetterP2P.MEMORY_INFO, MemoryInfo())) {

    override fun appendHoverText(
        stack: ItemStack,
        context: TooltipContext,
        display: TooltipDisplay,
        builder: Consumer<Component>,
        tooltipFlag: TooltipFlag,
    ) {
        val info = stack.getOrDefault(BetterP2P.MEMORY_INFO.get(), MemoryInfo())
        builder.accept(
            Component.translatable("gui.advanced_memory_card.mode.${info.mode.name.lowercase()}")
                .withStyle(ChatFormatting.GRAY)
        )
    }

    override fun use(
        level: Level,
        player: Player,
        interactionHand: InteractionHand,
    ): InteractionResult {
        if (player.isCrouching) {
            if (level.isClientSide) ClientCache.clear()
            return InteractionResult.SUCCESS
        }
        return super.use(level, player, interactionHand)
    }

    override fun useOn(useOnContext: UseOnContext): InteractionResult {
        val w = useOnContext.level
        val player = useOnContext.player as? ServerPlayer ?: return InteractionResult.PASS
        val stack = useOnContext.itemInHand
        val pos = useOnContext.clickedPos

        if (w.isClientSide) return InteractionResult.PASS

        val te = w.getBlockEntity(pos)
        if (te is IInWorldGridNodeHost && te is IPartHost) {
            val part = te.selectPartWorld(useOnContext.clickLocation).part ?: te.getPart(null)
            val node = part?.gridNode ?: return InteractionResult.FAIL

            val info = stack.getOrDefault(BetterP2P.MEMORY_INFO.get(), MemoryInfo())
            val selectedEntry: Optional<P2PLocation>
            val type: Int
            if (part is P2PTunnelPart<*>) {
                type = part.getTypeIndex()
                selectedEntry = Optional.of(part.toLoc())
            } else {
                type = TUNNEL_ANY
                selectedEntry = Optional.empty()
            }
            val info1 = MemoryInfo(selectedEntry, info.frequency, info.mode, info.guiScale, type)
            stack.set(BetterP2P.MEMORY_INFO.get(), info1)
            ModNetwork.initConnection(player, useOnContext.hand, pos, node, info1)
            return InteractionResult.SUCCESS
        }

        return InteractionResult.PASS
    }
}
