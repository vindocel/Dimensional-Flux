package dimensionalflux.client.config;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.ConfigServerState;
import dimensionalflux.client.DeviceSettings;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import steelframe.api.config.ConfigScreen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The configuration screen of Dimensional Flux, built by Steelframe Lib's {@link ConfigScreen}: four tabs (client,
 * networks, energy, world), the device appearance kept on this computer, previews of the options with a visible
 * effect, exact long values, script-owned options shown locked, and saving through {@link DimensionalConfig}, which
 * keeps server overrides in step with the clients. Server rules are editable only in an open local world.
 */
public final class DimensionalConfigScreen {

    /** Size of the preview files: native captures at GUI scale 2, drawn at half size. */
    private static final int PREVIEW_WIDTH = 416, PREVIEW_HEIGHT = 234;
    /** Options with a visible effect, shown with a picture of it under their help; every other option has none. */
    private static final Map<String, String> PREVIEWS = Map.of(
            "appearance.dark", "dark_screens",
            "appearance.shared", "device_settings",
            "general.enableChunkLoading", "chunk_loading",
            "energy.defaultLimit", "transfer_limit",
            "energy.batteryCapacity", "battery",
            "energy.batteryTransfer", "battery",
            "worldgen.enableOreGeneration", "shard_ores");
    /** Previews that show interface text and therefore have a Brazilian Portuguese capture beside the English one. */
    private static final Set<String> LOCALIZED_PREVIEWS = Set.of("dark_screens", "device_settings", "chunk_loading",
            "transfer_limit", "battery");
    private static final int ACCENT = 0x6FD9E8;

    private DimensionalConfigScreen() {
    }

    /** The configuration screen, opened over {@code parent}. */
    public static Screen create(Screen parent) {
        ConfigScreen.Builder screen = ConfigScreen.builder(parent, DimensionalFlux.MODID).accent(ACCENT)
                .tab("client", DimensionalConfig.clientSpec(), false)
                .toggle("client", "appearance.dark", false, DeviceSettings::globalDark,
                        dark -> DeviceSettings.setGlobalAppearance(dark, DeviceSettings.globalParticles(), DeviceSettings.applyToAll()))
                .toggle("client", "appearance.particles", true, DeviceSettings::globalParticles,
                        particles -> DeviceSettings.setGlobalAppearance(DeviceSettings.globalDark(), particles, DeviceSettings.applyToAll()))
                .toggle("client", "appearance.shared", true, DeviceSettings::applyToAll,
                        shared -> DeviceSettings.setGlobalAppearance(DeviceSettings.globalDark(), DeviceSettings.globalParticles(), shared))
                .tabRemaining("networks", DimensionalConfig.serverSpec(), true, "energy", "worldgen", "blacklist")
                .tab("energy", DimensionalConfig.serverSpec(), true, "energy")
                .tab("world", DimensionalConfig.serverSpec(), true, "worldgen", "blacklist")
                // what the game runs with: the client file and the server values with their script overrides
                .values(() -> {
                    Map<String, Object> values = new LinkedHashMap<>(DimensionalConfig.fileValues(true));
                    values.putAll(DimensionalConfig.effectiveServerValues());
                    return values;
                })
                .editable(key -> DimensionalConfig.isLoaded(DimensionalConfig.clientOptions().containsKey(key))
                        || key.startsWith("appearance."))
                .readOnly(key -> !DimensionalConfig.clientOptions().containsKey(key)
                        && ConfigServerState.scriptedKeys().contains(key)
                        ? Component.translatable("config.dimensionalflux.scripted") : null)
                .onSave((server, changes) -> DimensionalConfig.saveValues(!server, changes));
        // every text field parses and checks its value like the config files do (exact longs included)
        DimensionalConfig.clientOptions().keySet().forEach(key ->
                screen.validator(key, raw -> DimensionalConfig.checkedValue(key, raw, true)));
        DimensionalConfig.serverOptions().forEach((key, value) -> {
            if (value.getDefault() instanceof List<?>) {
                // registry ids and tags: each entry is checked like the files are, and a bad one keeps the editor open
                screen.listValidator(key, entries -> {
                    try {
                        DimensionalConfig.checkedValue(key, entries, false);
                        return true;
                    } catch (IllegalArgumentException invalid) {
                        return false;
                    }
                });
            } else {
                screen.validator(key, raw -> DimensionalConfig.checkedValue(key, raw, false));
            }
        });
        PREVIEWS.forEach((key, file) -> {
            screen.preview(key, previewTexture(file, false), PREVIEW_WIDTH, PREVIEW_HEIGHT);
            if (LOCALIZED_PREVIEWS.contains(file)) {
                screen.previewFor("pt_br", key, previewTexture(file, true), PREVIEW_WIDTH, PREVIEW_HEIGHT);
            }
        });
        return screen.build();
    }

    /** Every preview texture, so the library loads them straight from the jar. */
    public static List<Identifier> previewTextures() {
        List<Identifier> textures = new ArrayList<>();
        for (String file : Set.copyOf(PREVIEWS.values())) {
            textures.add(previewTexture(file, false));
            if (LOCALIZED_PREVIEWS.contains(file)) textures.add(previewTexture(file, true));
        }
        return textures;
    }

    private static Identifier previewTexture(String file, boolean portuguese) {
        return DimensionalFlux.location("textures/gui/config/" + (portuguese ? "pt_br/" : "") + file + ".png");
    }
}
