package dev.lasm.betterp2p.network.packet

import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.network.ModNetwork
import dev.lasm.betterp2p.network.data.P2PLocation
import io.netty.buffer.ByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier
import net.neoforged.neoforge.network.handling.IPayloadContext

class C2SRenameP2P(val p2p: P2PLocation, val name: String) : IC2SMessage {
    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload> = TYPE

    companion object {
        val TYPE =
            CustomPacketPayload.Type<C2SRenameP2P>(
                Identifier.fromNamespaceAndPath(BetterP2P.MOD_ID, "rename_p2p")
            )
        val STREAM_CODEC: StreamCodec<ByteBuf, C2SRenameP2P> =
            StreamCodec.composite(
                P2PLocation.STREAM_CODEC,
                C2SRenameP2P::p2p,
                ByteBufCodecs.stringUtf8(128),
                C2SRenameP2P::name,
                ::C2SRenameP2P,
            )
    }
}

val ServerRenameP2PTunnelHandler: (C2SRenameP2P, IPayloadContext) -> Unit =
    a@{ message: C2SRenameP2P, ctx: IPayloadContext ->
        val player = ctx.player()

        val state = ModNetwork.connection(player) ?: return@a
        if (state.gridCache.renameP2P(message.p2p, message.name)) {
            ModNetwork.requestP2PUpdate(player)
        }
        Unit
    }
