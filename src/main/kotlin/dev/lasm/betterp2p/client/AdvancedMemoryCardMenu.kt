package dev.lasm.betterp2p.client

import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.network.ModNetwork
import dev.lasm.betterp2p.network.data.MemoryInfo
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.ItemStack

class AdvancedMemoryCardMenu(
    id: Int,
    val memoryInfo: MemoryInfo,
    private val access: () -> Boolean = { true },
) : AbstractContainerMenu(BetterP2P.ADVANCED_MEMORY_CARD_MENU.get(), id) {
    override fun quickMoveStack(player: Player, index: Int): ItemStack = ItemStack.EMPTY

    override fun stillValid(player: Player): Boolean = access()

    override fun removed(player: Player) {
        super.removed(player)
        if (player is ServerPlayer) ModNetwork.removeConnection(player, containerId)
    }
}
