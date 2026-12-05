package dev.lasm.betterp2p

import appeng.api.parts.IPartItem
import appeng.core.definitions.AEParts
import appeng.core.definitions.ItemDefinition
import appeng.parts.p2p.*
import dev.lasm.betterp2p.util.p2p.ClientTunnelInfo
import dev.lasm.betterp2p.util.p2p.TunnelInfo
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item
import net.neoforged.fml.ModList

/** A proxy for the server */
open class CommonProxy {

    /** Same as above, but maps ints -> tunnel info. */
    protected val tunnelIndices = mutableMapOf<Int, TunnelInfo>()

    // Resolve optional tunnel items after mod registration.
    private val availableTunnels by lazy {
        initTunnels()
        tunnelIndices.values.toList()
    }

    /** Discover what tunnels are available. */
    open fun initTunnels() {
        var typeId = 0
        registerTunnel(
            def = AEParts.ME_P2P_TUNNEL,
            type = typeId++,
            classType = MEP2PTunnelPart::class.java,
        )
        registerTunnel(
            def = AEParts.FE_P2P_TUNNEL,
            type = typeId++,
            classType = FEP2PTunnelPart::class.java,
        )
        registerTunnel(
            def = AEParts.REDSTONE_P2P_TUNNEL,
            type = typeId++,
            classType = RedstoneP2PTunnelPart::class.java,
        )
        registerTunnel(
            def = AEParts.FLUID_P2P_TUNNEL,
            type = typeId++,
            classType = FluidP2PTunnelPart::class.java,
        )
        registerTunnel(
            def = AEParts.ITEM_P2P_TUNNEL,
            type = typeId++,
            classType = ItemP2PTunnelPart::class.java,
        )
        registerTunnel(
            def = AEParts.LIGHT_P2P_TUNNEL,
            type = typeId++,
            classType = LightP2PTunnelPart::class.java,
        )

        registerModTunnel(
            id = Identifier.fromNamespaceAndPath("appmek", "chemical_p2p_tunnel"),
            type = typeId++,
            classType = "me.ramidzkh.mekae2.ae2.ChemicalP2PTunnelPart",
        )

        registerModTunnel(
            id = Identifier.fromNamespaceAndPath("mae2", "pattern_p2p_tunnel"),
            type = typeId++,
            classType = "stone.mae2.parts.p2p.PatternP2PTunnelPart",
        )

        if (ModList.get().isLoaded("gtceu"))
            registerModTunnel(
                id = Identifier.fromNamespaceAndPath("mae2", "eu_p2p_tunnel"),
                type = typeId++,
                classType = "stone.mae2.parts.p2p.EUP2PTunnelPart",
            )
    }

    private fun registerTunnel(
        def: ItemDefinition<*>,
        type: Int,
        classType: Class<out P2PTunnelPart<*>>,
    ) {
        val info = TunnelInfo(type, def.get(), classType)
        tunnelIndices[type] = info
    }

    private fun registerModTunnel(id: Identifier, type: Int, classType: String) {
        val (item, clazz) = findModTunnel(id, classType) ?: return
        tunnelIndices[type] = TunnelInfo(type, item, clazz)
    }

    protected fun findModTunnel(
        id: Identifier,
        classType: String,
    ): Pair<Item, Class<out P2PTunnelPart<*>>>? {
        if (!ModList.get().isLoaded(id.namespace)) return null
        val item = BuiltInRegistries.ITEM.getValue(id)
        if (item !is IPartItem<*>) {
            BetterP2P.logger.warn("Optional P2P tunnel item {} is unavailable", id)
            return null
        }
        val clazz =
            try {
                Class.forName(classType).asSubclass(P2PTunnelPart::class.java)
            } catch (_: ClassNotFoundException) {
                BetterP2P.logger.warn("Optional P2P tunnel class {} is unavailable", classType)
                return null
            } catch (_: ClassCastException) {
                BetterP2P.logger.warn(
                    "Optional P2P tunnel class {} has a different base class",
                    classType,
                )
                return null
            }
        return item to clazz
    }

    fun getP2PFromIndex(index: Int): TunnelInfo? = availableTunnels.firstOrNull {
        it.index == index
    }

    fun getP2PFromClass(clazz: Class<*>): TunnelInfo? = availableTunnels.firstOrNull {
        it.clazz == clazz
    }

    fun getP2PTypeList(): List<TunnelInfo> = availableTunnels
}

/** A proxy for the client */
class ClientProxy : CommonProxy() {

    /** Keeps a cache of icons to use in GUI. */
    override fun initTunnels() {
        var typeId = 0
        registerTunnel(
            def = AEParts.ME_P2P_TUNNEL,
            type = typeId++,
            classType = MEP2PTunnelPart::class.java,
            icon = Identifier.fromNamespaceAndPath("ae2", "textures/block/quartz_block.png"),
        )
        registerTunnel(
            def = AEParts.FE_P2P_TUNNEL,
            type = typeId++,
            classType = FEP2PTunnelPart::class.java,
            icon = Identifier.withDefaultNamespace("textures/block/gold_block.png"),
        )
        registerTunnel(
            def = AEParts.REDSTONE_P2P_TUNNEL,
            type = typeId++,
            classType = RedstoneP2PTunnelPart::class.java,
            icon = Identifier.withDefaultNamespace("textures/block/redstone_block.png"),
        )
        registerTunnel(
            def = AEParts.FLUID_P2P_TUNNEL,
            type = typeId++,
            classType = FluidP2PTunnelPart::class.java,
            icon = Identifier.withDefaultNamespace("textures/block/lapis_block.png"),
        )
        registerTunnel(
            def = AEParts.ITEM_P2P_TUNNEL,
            type = typeId++,
            classType = ItemP2PTunnelPart::class.java,
            icon = Identifier.withDefaultNamespace("textures/block/hopper_outside.png"),
        )
        registerTunnel(
            def = AEParts.LIGHT_P2P_TUNNEL,
            type = typeId++,
            classType = LightP2PTunnelPart::class.java,
            icon = Identifier.withDefaultNamespace("textures/block/quartz_block_top.png"),
        )

        registerModTunnel(
            id = Identifier.fromNamespaceAndPath("appmek", "chemical_p2p_tunnel"),
            type = typeId++,
            classType = "me.ramidzkh.mekae2.ae2.ChemicalP2PTunnelPart",
            icon = Identifier.fromNamespaceAndPath("mekanism", "textures/block/block_osmium.png"),
        )

        registerModTunnel(
            id = Identifier.fromNamespaceAndPath("mae2", "pattern_p2p_tunnel"),
            type = typeId++,
            classType = "stone.mae2.parts.p2p.PatternP2PTunnelPart",
            icon = Identifier.fromNamespaceAndPath("ae2", "textures/block/pattern_provider.png"),
        )

        if (ModList.get().isLoaded("gtceu"))
            registerModTunnel(
                id = Identifier.fromNamespaceAndPath("mae2", "eu_p2p_tunnel"),
                type = typeId++,
                classType = "stone.mae2.parts.p2p.EUP2PTunnelPart",
                icon = Identifier.withDefaultNamespace("textures/block/copper_block.png"),
            )

        BetterP2P.logger.info("Registered tunnel types: {}", tunnelIndices.values.joinToString(","))
    }

    private fun registerTunnel(
        def: ItemDefinition<*>,
        type: Int,
        classType: Class<out P2PTunnelPart<*>>,
        icon: Identifier,
    ) {
        val info = ClientTunnelInfo(type, def.get(), classType) { icon }
        tunnelIndices[type] = info
    }

    private fun registerModTunnel(
        id: Identifier,
        type: Int,
        classType: String,
        icon: Identifier,
    ) {
        val (item, clazz) = findModTunnel(id, classType) ?: return
        tunnelIndices[type] = ClientTunnelInfo(type, item, clazz) { icon }
    }
}
