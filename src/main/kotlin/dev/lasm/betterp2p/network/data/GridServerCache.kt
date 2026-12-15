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
        listP2P.values.filter { !it.isOutput && it.frequency != 0.toShort() }
            .groupBy { it.frequency }.forEach { (frequency, inputs) ->
                restoreRegistration(frequency, inputs)
            }
        return listP2P.values.map { it.toInfo() }
    }

    private fun members(tunnel: P2PTunnelPart<*>): List<P2PTunnelPart<*>> =
        if (tunnel.frequency == 0.toShort()) listOf(tunnel)
        else listP2P.values.filter { it.gridNode?.grid === grid && it.frequency == tunnel.frequency }

    // Stock AE2 indexes one input. Keep the card compatible with it and the GTO multimap.
    private fun restoreRegistration(frequency: Short, inputs: List<P2PTunnelPart<*>>) {
        val service = P2PService.get(grid)
        if (inputs.isNotEmpty() && service.getInput(frequency) !in inputs) {
            service.updateFreq(inputs.first(), frequency)
        }
    }

    private fun repair(frequency: Short) {
        if (frequency == 0.toShort()) return
        val inputs = listP2P.values.filter {
            it.frequency == frequency && !it.isOutput && it.gridNode?.grid === grid
        }
        restoreRegistration(frequency, inputs)
        inputs.forEach { it.onTunnelNetworkChange() }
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
        addInput: Boolean = false,
    ): Pair<P2PTunnelPart<*>, P2PTunnelPart<*>>? {
        val anchor = editableTunnel(if (addInput) outputLocation else inputLocation) ?: return null
        var target = editableTunnel(if (addInput) inputLocation else outputLocation) ?: return null
        if (anchor === target) return null
        val previous = target.frequency
        if (anchor.javaClass != target.javaClass) {
            val newType = BetterP2P.proxy.getP2PFromClass(anchor.javaClass) ?: return null
            target = changeType(target, newType) ?: return null
        }
        val frequency = if (anchor.frequency == 0.toShort()) {
            P2PService.get(grid).newFrequency().also {
                updateP2P(anchor, it, addInput, anchor.customName)
            }
        } else anchor.frequency
        updateP2P(target, frequency, !addInput, anchor.customName)
        if (previous != frequency) repair(previous)
        repair(frequency)
        return if (addInput) target to anchor else anchor to target
    }

    fun unlinkP2P(location: P2PLocation): P2PTunnelPart<*>? {
        val tunnel = editableTunnel(location) ?: return null
        val previous = tunnel.frequency
        if (previous != 0.toShort()) {
            updateP2P(tunnel, 0, false, tunnel.customName)
            repair(previous)
        }
        return tunnel
    }

    fun renameP2P(location: P2PLocation, name: String): Boolean {
        val tunnel = editableTunnel(location) ?: return false
        val group = members(tunnel)
        if (group.any { !canEdit(it) }) return false
        val customName = name.takeIf(String::isNotBlank)?.let(Component::literal)
        for (member in group) {
            member.setCustomName(customName)
            markDirty(member.toLoc(), member)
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
        val group = members(selected)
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
