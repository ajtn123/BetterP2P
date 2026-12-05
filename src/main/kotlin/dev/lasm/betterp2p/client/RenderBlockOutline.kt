package dev.lasm.betterp2p.client

import appeng.parts.BusCollisionHelper
import com.mojang.blaze3d.pipeline.DepthStencilState
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.platform.CompareOp
import dev.lasm.betterp2p.BetterP2P
import dev.lasm.betterp2p.client.gui.GuiAdvancedMemoryCard
import dev.lasm.betterp2p.item.ItemAdvancedMemoryCard
import dev.lasm.betterp2p.network.packet.ClientUpdateP2PHandler
import dev.lasm.betterp2p.network.packet.S2CUpdateP2P
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.OutputTarget
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.resources.Identifier
import net.minecraft.util.context.ContextKey
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.Shapes
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.SubscribeEvent
import net.neoforged.fml.common.EventBusSubscriber
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent
import org.joml.Vector3f

@EventBusSubscriber(modid = BetterP2P.MOD_ID, value = [Dist.CLIENT])
object RenderBlockOutline {
    private val PIPELINE =
        RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
            .withLocation(
                Identifier.fromNamespaceAndPath(BetterP2P.MOD_ID, "pipeline/tunnel_outline")
            )
            .withDepthStencilState(DepthStencilState(CompareOp.GREATER_THAN, false))
            .build()
    private val LINES_BEHIND_BLOCK =
        RenderType.create(
            "betterp2p_tunnel_outline",
            RenderSetup.builder(PIPELINE)
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                .setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET)
                .createRenderSetup(),
        )

    private data class Outline(val pos: BlockPos, val side: Direction, val color: Int)

    private val OUTLINES =
        ContextKey<List<Outline>>(
            Identifier.fromNamespaceAndPath(BetterP2P.MOD_ID, "tunnel_outlines")
        )

    @SubscribeEvent
    fun registerPipeline(event: RegisterRenderPipelinesEvent) {
        event.registerPipeline(PIPELINE)
    }

    @SubscribeEvent
    fun registerScreens(event: RegisterMenuScreensEvent) {
        event.register(BetterP2P.ADVANCED_MEMORY_CARD_MENU.get()) { menu, _, _ ->
            GuiAdvancedMemoryCard(menu)
        }
    }

    @SubscribeEvent
    fun registerClientPayloads(event: RegisterClientPayloadHandlersEvent) {
        event.register(S2CUpdateP2P.TYPE, ClientUpdateP2PHandler)
    }

    @SubscribeEvent
    fun extract(event: ExtractLevelRenderStateEvent) {
        val player = Minecraft.getInstance().player ?: return
        if (
            player.mainHandItem.item !is ItemAdvancedMemoryCard &&
                player.offhandItem.item !is ItemAdvancedMemoryCard
        )
            return

        val outlines =
            ClientCache.positions
                .map { (pos, side) ->
                    Outline(pos, side, 0x66CCFF)
                }
                .toMutableList()
        val selectedPos = ClientCache.selectedPosition
        val selectedSide = ClientCache.selectedFacing
        if (selectedPos != null && selectedSide != null) {
            outlines.add(Outline(selectedPos, selectedSide, 0x45DA75))
        }
        if (outlines.isNotEmpty()) event.renderState.setRenderData(OUTLINES, outlines)
    }

    @SubscribeEvent
    fun submit(event: SubmitCustomGeometryEvent) {
        val outlines = event.levelRenderState.getRenderData(OUTLINES) ?: return
        val camera = event.levelRenderState.cameraRenderState.pos
        for (outline in outlines) {
            val boxes = ArrayList<AABB>()
            val builder = BusCollisionHelper(boxes, outline.side, true)
            builder.addBox(5.0, 5.0, 12.0, 11.0, 11.0, 13.0)
            builder.addBox(3.0, 3.0, 13.0, 13.0, 13.0, 14.0)
            builder.addBox(2.0, 2.0, 14.0, 14.0, 14.0, 16.0)
            val x = outline.pos.x - camera.x
            val y = outline.pos.y - camera.y
            val z = outline.pos.z - camera.z
            for ((renderType, alpha) in
                listOf(RenderTypes.linesTranslucent() to 0xCC, LINES_BEHIND_BLOCK to 0x99)) {
                val color = (alpha shl 24) or outline.color
                event.submitNodeCollector.submitCustomGeometry(event.poseStack, renderType) {
                    pose,
                    buffer ->
                    for (box in boxes) {
                        Shapes.create(box).forAllEdges { x1, y1, z1, x2, y2, z2 ->
                            val normal =
                                Vector3f(
                                        (x2 - x1).toFloat(),
                                        (y2 - y1).toFloat(),
                                        (z2 - z1).toFloat(),
                                    )
                                    .normalize()
                            buffer
                                .addVertex(
                                    pose,
                                    (x1 + x).toFloat(),
                                    (y1 + y).toFloat(),
                                    (z1 + z).toFloat(),
                                )
                                .setColor(color)
                                .setNormal(pose, normal)
                                .setLineWidth(2.0f)
                            buffer
                                .addVertex(
                                    pose,
                                    (x2 + x).toFloat(),
                                    (y2 + y).toFloat(),
                                    (z2 + z).toFloat(),
                                )
                                .setColor(color)
                                .setNormal(pose, normal)
                                .setLineWidth(2.0f)
                        }
                    }
                }
            }
        }
    }
}
