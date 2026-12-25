package dimensionalflux.client;

import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.config.DimensionalConfigScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * The client entry point of the mod, constructed only on the physical client. Everything that names a client class
 * at mod construction belongs here, never in {@link DimensionalFlux}: a dedicated server has no client classes, and
 * even a lambda that only mentions one in its signature stops the common entry point from loading there.
 */
@Mod(value = DimensionalFlux.MODID, dist = Dist.CLIENT)
public final class DimensionalFluxClient {

    public DimensionalFluxClient(ModContainer container, net.neoforged.bus.api.IEventBus modBus) {
        //? if >=26.4.1 {
        /*dimensionalflux.register.ClientRegistration.registerClientRegistries(modBus);
        *///?}
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (mod, parent) -> DimensionalConfigScreen.create(parent));
        // the mod's own screen pictures come straight from its jar after every reload, like the library's icons
        java.util.List<net.minecraft.resources.Identifier> own = new java.util.ArrayList<>(DimensionalConfigScreen.previewTextures());
        own.add(DimensionalFlux.location("textures/gui/guide_icon.png"));
        own.add(DimensionalFlux.location("textures/block/guide_book.png"));
        for (String direction : java.util.List.of("forward", "backward")) {
            for (String suffix : java.util.List.of("", "_highlighted")) {
                own.add(DimensionalFlux.location("textures/gui/icons/guide/page_" + direction + suffix + ".png"));
            }
        }
        steelframe.api.Steelframe.protectTextures(own.toArray(net.minecraft.resources.Identifier[]::new));
        // the guide, built and drawn by the library
        dimensionalflux.client.guide.DimensionalGuide.register();
    }
}
