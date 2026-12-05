package dev.lasm.betterp2p.util.p2p

import appeng.parts.p2p.P2PTunnelPart
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item

/** Common tunnel info to be used on server */
open class TunnelInfo(
    val index: Int,
    val item: Item,
    val clazz: Class<out P2PTunnelPart<*>>,
) {
    val dispName: Component = Component.translatable(item.descriptionId)

    override fun toString(): String {
        return "TunnelInfo(index=$index, item=$item, clazz=$clazz, dispName='${dispName.string}')"
    }
}

/**
 * Client tunnel info contains icon info too. Because textures are not loaded until after postInit,
 * we need to use a supplier, unfortunately.
 */
class ClientTunnelInfo(
    index: Int,
    item: Item,
    clazz: Class<out P2PTunnelPart<*>>,
    val icon: () -> Identifier,
) : TunnelInfo(index, item, clazz) {
    override fun toString(): String {
        return "ClientTunnelInfo(icon=${icon()}) ${super.toString()}"
    }
}
