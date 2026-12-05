package dev.lasm.betterp2p.network

import appeng.api.networking.IGridNode
import dev.lasm.betterp2p.client.AdvancedMemoryCardMenu
import dev.lasm.betterp2p.item.ItemAdvancedMemoryCard
import dev.lasm.betterp2p.network.data.GridServerCache
import dev.lasm.betterp2p.network.data.MemoryInfo
import dev.lasm.betterp2p.network.packet.*
import java.util.UUID
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.MenuProvider
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.phys.Vec3
import net.neoforged.neoforge.network.PacketDistributor
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent

/** A server-side session is tied to the open menu, card and network anchor. */
object ModNetwork {
    private val playerState = mutableMapOf<UUID, PlayerRequest>()

    fun registerNetwork(event: RegisterPayloadHandlersEvent) {
        val registrar = event.registrar("2")
        registrar.playToClient(S2CUpdateP2P.TYPE, S2CUpdateP2P.STREAM_CODEC)
        registrar.playToServer(C2SLinkP2P.TYPE, C2SLinkP2P.STREAM_CODEC, ServerLinkP2PHandler)
        registrar.playToServer(
            C2SUpdateMemoryInfo.TYPE,
            C2SUpdateMemoryInfo.STREAM_CODEC,
            ServerUpdateMemoryInfoHandler,
        )
        registrar.playToServer(
            C2SRenameP2P.TYPE,
            C2SRenameP2P.STREAM_CODEC,
            ServerRenameP2PTunnelHandler,
        )
        registrar.playToServer(
            C2SRefreshP2PList.TYPE,
            C2SRefreshP2PList.STREAM_CODEC,
            ServerRefreshP2PListHandler,
        )
        registrar.playToServer(C2SUnlinkP2P.TYPE, C2SUnlinkP2P.STREAM_CODEC, ServerUnlinkP2PHandler)
        registrar.playToServer(
            C2SChangeP2PType.TYPE,
            C2SChangeP2PType.STREAM_CODEC,
            ServerTypeChangeHandler,
        )
    }

    fun connection(player: Player): PlayerRequest? {
        val menu = player.containerMenu as? AdvancedMemoryCardMenu ?: return null
        return playerState[player.uuid]?.takeIf {
            it.menuId == menu.containerId && menu.stillValid(player)
        }
    }

    fun requestP2PList(player: Player, type: Int) {
        if (player !is ServerPlayer) return
        val cache = connection(player)?.gridCache ?: return
        cache.type = type
        PacketDistributor.sendToPlayer(player, S2CUpdateP2P(cache.retrieveP2PList(), true))
    }

    fun requestP2PUpdate(player: Player) {
        if (player !is ServerPlayer) return
        val cache = connection(player)?.gridCache ?: return
        val updates = cache.getP2PUpdates()
        if (updates.isNotEmpty()) PacketDistributor.sendToPlayer(player, S2CUpdateP2P(updates))
    }

    fun initConnection(
        player: ServerPlayer,
        hand: InteractionHand,
        anchor: BlockPos,
        node: IGridNode,
        info: MemoryInfo,
    ) {
        val grid = node.grid
        val level = player.level()
        val card = player.getItemInHand(hand)
        val host = level.getBlockEntity(anchor) ?: return
        if (card.item !is ItemAdvancedMemoryCard || !level.mayInteract(player, anchor)) return

        val cache = GridServerCache(grid, player, info.type)
        val menuId =
            player.openMenu(
                object : MenuProvider {
                    override fun createMenu(
                        id: Int,
                        inventory: Inventory,
                        opener: Player,
                    ): AbstractContainerMenu {
                        return AdvancedMemoryCardMenu(id, info) {
                            !opener.isSpectator &&
                                opener.level() === level &&
                                opener.distanceToSqr(Vec3.atCenterOf(anchor)) <= 64.0 &&
                                opener.getItemInHand(hand) === card &&
                                level.getBlockEntity(anchor) === host &&
                                node.grid === grid
                        }
                    }

                    override fun getDisplayName(): Component {
                        return Component.translatable("item.betterp2p.advanced_memory_card")
                    }
                }
            ) { buffer ->
                MemoryInfo.STREAM_CODEC.encode(buffer, info)
            }

        if (menuId.isPresent) {
            playerState[player.uuid] = PlayerRequest(menuId.asInt, hand, cache)
            requestP2PList(player, info.type)
        }
    }

    fun removeConnection(player: Player) {
        playerState.remove(player.uuid)
    }

    fun removeConnection(player: Player, menuId: Int) {
        if (playerState[player.uuid]?.menuId == menuId) removeConnection(player)
    }
}

data class PlayerRequest(val menuId: Int, val hand: InteractionHand, val gridCache: GridServerCache)
