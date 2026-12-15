package dimensionalflux;

import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import dimensionalflux.api.DimensionalDataComponents;
import dimensionalflux.register.DataAttachments;

import javax.annotation.Nonnull;

/**
 * Dimensional Flux: wireless Forge Energy networks across dimensions. The game objects register through
 * {@code register.Registration}; this class sets up the config and the deferred registers.
 */
@Mod(DimensionalFlux.MODID)
public final class DimensionalFlux {

    public static final String MODID = "dimensionalflux";
    public static final String NAME = "Dimensional Flux";
    public static final Logger LOGGER = LogManager.getLogger("DimensionalFlux");

    private static boolean sCuriosLoaded;

    public DimensionalFlux(IEventBus bus) {
        sCuriosLoaded = ModList.get().isLoaded("curios");
        DimensionalConfig.init();
        // client-only setup (the config screen) lives in client.DimensionalFluxClient: this class loads on servers
        DataAttachments.REGISTER.register(bus);
        DimensionalDataComponents.REGISTRY.register(bus);
        // Steelframe Lib draws the screens: the dark mode mods must leave them alone (they have their own dark look),
        // and the shard ores, which the library holds, generate while this mod's ore option is on
        steelframe.api.Steelframe.protectScreens(MODID + ".");
        steelframe.api.material.Materials.requestGeneration(steelframe.api.material.Materials.DIMENSIONAL_FLUX_SHARD,
                () -> DimensionalConfig.enableOreGeneration);
    }

    /** Whether Curios is present, so wireless charging can reach its slots. */
    public static boolean isCuriosLoaded() {
        return sCuriosLoaded;
    }

    @Nonnull
    public static Identifier location(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
