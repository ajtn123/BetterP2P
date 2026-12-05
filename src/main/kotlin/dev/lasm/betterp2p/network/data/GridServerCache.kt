package dev.lasm.betterp2p.network.data

import appeng.api.networking.IGrid
import appeng.api.parts.IPartItem
import appeng.me.service.P2PService
import appeng.parts.p2p.P2PTunnelPart
import appeng.util.Platform
import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.util.p2p.TunnelInfo
import dev.lasm.betterp2p.util.p2p.getTypeIndex
import dev.lasm.betterp2p.util.p2p.setCustomName
import dev.lasm.betterp2p.util.p2p.setOutputRole
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player

/** Tunnel list for one open card session. All access takes place on the server thread. */
class GridServerCache(private val grid: IGrid, val player: Player, var type: Int) {
    private val listP2P = mutableMapOf<P2PLocation, P2PTunnelPart<*>>()
    private val dirtyP2P = mutableSetOf<P2PLocation>()

    init {
        rebuildList()
    }

    private fun rebuildList() {
        listP2P.clear()
        dirtyP2P.clear()
        grid.machineClasses.forEach { machineClass ->
            if (
                P2PTunnelPart::class.java.isAssignableFrom(machineClass) &&
                    (type == TUNNEL_ANY ||
                        BetterP2P.proxy.getP2PFromIndex(type)?.clazz == machineClass)
            ) {
                grid.getMachines(machineClass).forEach { machine ->
                    val tunnel = machine as P2PTunnelPart<*>
                    listP2P[tunnel.toLoc()] = tunnel
                }
            }
        }
    }

    fun retrieveP2PList(): List<P2PInfo> {
        rebuildList()
        return listP2P.values.map { it.toInfo() }
    }

    private fun markDirty(location: P2PLocation, tunnel: P2PTunnelPart<*>) {
        if (type == TUNNEL_ANY || tunnel.getTypeIndex() == type) {
            listP2P[location] = tunnel
            dirtyP2P.add(location)
        }
    }

    fun getP2PUpdates(): List<P2PInfo> {
        val result = dirtyP2P.mapNotNull { listP2P[it]?.toInfo() }
        dirtyP2P.clear()
        return result
    }

    private fun canEdit(tunnel: P2PTunnelPart<*>): Boolean =
        !player.isSpectator &&
            tunnel.host.isInWorld &&
            tunnel.gridNode?.grid === grid &&
            tunnel.level.mayInteract(player, tunnel.blockEntity.blockPos)

    private fun editableTunnel(location: P2PLocation): P2PTunnelPart<*>? =
        listP2P[location]?.takeIf(::canEdit)

    fun linkP2P(
        inputLocation: P2PLocation,
        outputLocation: P2PLocation,
    ): Pair<P2PTunnelPart<*>, P2PTunnelPart<*>>? {
        val input = editableTunnel(inputLocation) ?: return null
        var output = editableTunnel(outputLocation) ?: return null
        if (input === output) return null

        val service = P2PService.get(grid)
        val frequency =
            if (input.frequency == 0.toShort() || input.isOutput) {
                service.newFrequency()
            } else {
                input.frequency
            }
        val competingInput = service.getInput(frequency)?.takeIf { it !== input }
        if (competingInput != null && !canEdit(competingInput)) return null

        if (input.javaClass != output.javaClass) {
            val newType = BetterP2P.proxy.getP2PFromClass(input.javaClass) ?: return null
            output = changeType(output, newType) ?: return null
        }
        if (competingInput != null) {
            updateP2P(competingInput, frequency, true, input.customName)
        }
        updateP2P(input, frequency, false, input.customName)
        updateP2P(output, frequency, true, input.customName)
        return input to output
    }

    fun unlinkP2P(location: P2PLocation): P2PTunnelPart<*>? {
        val tunnel = editableTunnel(location) ?: return null
        if (tunnel.frequency != 0.toShort()) updateP2P(tunnel, 0, false, tunnel.customName)
        return tunnel
    }

    fun renameP2P(location: P2PLocation, name: String): Boolean {
        val tunnel = editableTunnel(location) ?: return false
        tunnel.setCustomName(name.takeIf(String::isNotBlank)?.let(Component::literal))
        markDirty(location, tunnel)
        val input = if (tunnel.isOutput) tunnel.input else tunnel
        if (input != null) {
            markDirty(input.toLoc(), input)
            input.outputs.forEach { markDirty(it.toLoc(), it) }
        }
        return true
    }

    private fun updateP2P(
        tunnel: P2PTunnelPart<*>,
        frequency: Short,
        output: Boolean,
        name: Component?,
    ) {
        tunnel.setOutputRole(output)
        tunnel.setCustomName(name)
        val actualGrid = tunnel.gridNode?.grid
        if (actualGrid != null) {
            P2PService.get(actualGrid).updateFreq(tunnel, frequency)
        } else {
            tunnel.setFrequency(frequency)
            tunnel.onTunnelNetworkChange()
        }
        markDirty(tunnel.toLoc(), tunnel)
        Platform.notifyBlocksOfNeighbors(tunnel.level, tunnel.blockEntity.blockPos)
    }

    private fun changeType(tunnel: P2PTunnelPart<*>, newType: TunnelInfo): P2PTunnelPart<*>? {
        val item = newType.item as? IPartItem<*> ?: return null
        if (!P2PTunnelPart::class.java.isAssignableFrom(item.partClass)) return null
        if (tunnel.partItem === item) return tunnel

        val frequency = tunnel.frequency
        val output = tunnel.isOutput
        val name = tunnel.customName
        val replacement =
            tunnel.host.replacePart(item, tunnel.side, player, InteractionHand.MAIN_HAND)
                as? P2PTunnelPart<*> ?: return null
        updateP2P(replacement, frequency, output, name)
        return replacement
    }

    fun changeAllP2Ps(location: P2PLocation, newType: TunnelInfo): Boolean {
        val selected = editableTunnel(location) ?: return false
        val input = (if (selected.isOutput) selected.input else null) ?: selected
        if (BetterP2P.proxy.getP2PFromClass(input.javaClass) == newType) {
            (player as? ServerPlayer)?.sendSystemMessage(
                Component.translatable("gui.advanced_memory_card.error.same_type")
            )
            return false
        }
        val group = listOf(input) + input.outputs
        if (group.any { !canEdit(it) }) return false
        val originalTypes = group.map {
            BetterP2P.proxy.getP2PFromClass(it.javaClass) ?: return false
        }
        val converted = mutableListOf<P2PTunnelPart<*>>()
        for (tunnel in group) {
            val replacement = changeType(tunnel, newType)
            if (replacement == null) {
                for (i in converted.indices.reversed()) changeType(converted[i], originalTypes[i])
                return false
            }
            converted.add(replacement)
        }
        return true
    }
}
