package dev.lasm.betterp2p.util.p2p

import appeng.parts.AEBasePart
import appeng.parts.p2p.P2PTunnelPart
import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.network.data.TUNNEL_ANY
import net.minecraft.network.chat.Component

val P2PTunnelPart<*>.hasChannel
    get() = isPowered && isActive

/** Get the type index or use TUNNEL_ANY */
fun P2PTunnelPart<*>.getTypeIndex() =
    BetterP2P.proxy.getP2PFromClass(this.javaClass)?.index ?: TUNNEL_ANY

private val customNameField =
    AEBasePart::class.java.getDeclaredField("customName").apply {
        isAccessible = true
    }

private val outputField =
    P2PTunnelPart::class.java.getDeclaredField("output").apply {
        isAccessible = true
    }

fun AEBasePart.setCustomName(value: Component?) {
    customNameField.set(this, value)
    host.markForSave()
}

fun P2PTunnelPart<*>.setOutputRole(output: Boolean) {
    outputField.setBoolean(this, output)
    host.markForSave()
    host.markForUpdate()
}
