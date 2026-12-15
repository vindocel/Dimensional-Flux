package dimensionalflux.client.guide;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.common.util.EnergyFormat;
import dimensionalflux.register.RegistryItems;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import steelframe.api.guide.Guide;
import steelframe.api.guide.GuidePalette;
import steelframe.api.guide.Guides;

/**
 * The Dimensional Flux Guide, built and drawn by Steelframe Lib's guide builder: the steel book with copper corners
 * and its parchment page arrows, the cover with the mod icon and the guide version, and twelve chapters whose text
 * lives in the language files under {@code guide.dimensionalflux.<chapter>.*}. The battery figures come from the
 * current configuration each time the guide opens.
 */
public final class DimensionalGuide {

    /** The guide's id, also given to the book item. */
    public static final Identifier ID = DimensionalFlux.location("guide");

    /**
     * Item references, per paragraph: the first time a chapter names an item that helps to explain it, the words are
     * underlined and show the item on hover. Ids without a namespace are Dimensional Flux items.
     */
    private static final Map<String, List<String>> REFERENCES = Map.ofEntries(
            Map.entry("start.welcome", List.of("dimensional_emitter", "dimensional_receiver")),
            Map.entry("start.path", List.of("steelframe:dimensional_flux_shard", "dimensional_core", "dimensional_block",
                    "dimensional_emitter", "dimensional_receiver", "dimensional_battery", "dimensional_controller",
                    "tesla_broadcaster", "dimensional_configurator")),
            Map.entry("materials.ore", List.of("steelframe:dimensional_flux_shard")),
            Map.entry("materials.core", List.of("minecraft:obsidian", "minecraft:ender_eye")),
            Map.entry("materials.block", List.of("steelframe:dimensional_flux_shard")),
            Map.entry("networks.create", List.of("dimensional_emitter", "dimensional_receiver")),
            Map.entry("networks.delete", List.of("dimensional_battery")),
            Map.entry("emitter.pull", List.of("dimensional_battery")),
            Map.entry("receiver.delivery", List.of("tesla_broadcaster")),
            Map.entry("transfer.batteries", List.of("dimensional_battery")),
            Map.entry("transfer.backup", List.of("dimensional_receiver", "tesla_broadcaster")),
            Map.entry("battery.order", List.of("dimensional_emitter", "dimensional_receiver")),
            Map.entry("battery.gauge", List.of("minecraft:comparator")),
            Map.entry("controller.charging", List.of("tesla_broadcaster")),
            Map.entry("tesla.about", List.of("dimensional_receiver")),
            Map.entry("configurator.copy", List.of("dimensional_emitter", "dimensional_receiver")),
            Map.entry("monitoring.statistics", List.of("dimensional_controller", "dimensional_configurator")),
            Map.entry("trouble.lost", List.of("dimensional_battery")));

    private static final String MINER_URL = "https://www.curseforge.com/minecraft/mc-mods/dimensional-flux-miner";
    private static final String REACTORS_URL = "https://www.curseforge.com/minecraft/mc-mods/biggerreactors-rework";

    private DimensionalGuide() {
    }

    /** Registers the guide; called from the client entry point. */
    public static void register() {
        Guide.Builder guide = Guide.builder(ID)
                .palette(GuidePalette.STEEL)
                .icon(DimensionalFlux.location("textures/gui/guide_icon.png"), 64)
                .book(DimensionalFlux.location("textures/block/guide_book.png"), DimensionalFlux.location("item/guide_book"))
                .pageArrows(new Guide.PageArrows(arrow("page_forward"), arrow("page_forward_highlighted"),
                        arrow("page_backward"), arrow("page_backward_highlighted")));
        chapter(guide, "start", RegistryItems.GUIDE_BOOK, c -> c
                .heading("welcome").text("welcome").heading("energy").text("energy").heading("path").text("path")
                .heading("screens").text("screens").text("windows").heading("guide").text("guide").crafting("guide_book"));
        chapter(guide, "materials", RegistryItems.DIMENSIONAL_FLUX_SHARD, c -> c
                .heading("ore").text("ore")
                .items(RegistryItems.FLUX_SHARD_ORE, RegistryItems.DEEPSLATE_FLUX_SHARD_ORE, RegistryItems.DIMENSIONAL_FLUX_SHARD)
                .heading("mining").text("mining").heading("core").text("core").crafting("dimensional_core")
                .heading("block").text("block").crafting("dimensional_block").modTip("miner", MINER_URL));
        chapter(guide, "networks", RegistryItems.DIMENSIONAL_BLOCK, c -> c
                .heading("what").text("what").heading("create").text("create").heading("security").text("security")
                .heading("color").text("color").heading("members").text("members").heading("teams").text("teams")
                .heading("distribution").text("distribution").warning("delete"));
        chapter(guide, "emitter", RegistryItems.DIMENSIONAL_EMITTER, c -> c
                .item(RegistryItems.DIMENSIONAL_EMITTER, "about").crafting("dimensional_emitter")
                .heading("mounting").text("mounting").heading("pull").text("pull").tip("generators")
                .modTip("reactors", REACTORS_URL));
        chapter(guide, "receiver", RegistryItems.DIMENSIONAL_RECEIVER, c -> c
                .item(RegistryItems.DIMENSIONAL_RECEIVER, "about").crafting("dimensional_receiver")
                .heading("mounting").text("mounting").heading("delivery").text("delivery").text("pull")
                .heading("chain").text("chain").tip("antenna"));
        chapter(guide, "transfer", RegistryItems.DIMENSIONAL_CORE, c -> c
                .heading("priority").text("priority").heading("limit").text("limit").heading("batteries").text("batteries")
                .heading("buffers").text("buffers").heading("redstone").text("redstone").heading("chunk").text("chunk")
                .heading("backup").text("backup").tip("backup_when"));
        chapter(guide, "battery", RegistryItems.DIMENSIONAL_BATTERY, c -> {
            c.item(RegistryItems.DIMENSIONAL_BATTERY, "about").crafting("dimensional_battery");
            // the figures of the current configuration, read each time the guide opens
            c.chapter.table(List.of(key("battery.t.what"), key("battery.t.value")), new float[]{3, 2}, () -> List.of(
                    List.of(key("battery.t.capacity").getString(), EnergyFormat.stored(DimensionalConfig.batteryCapacity)),
                    List.of(key("battery.t.transfer").getString(), EnergyFormat.rate(DimensionalConfig.batteryTransfer))));
            c.heading("order").text("order").heading("gauge").text("gauge").text("comparator").heading("keep").text("keep")
                    .item(RegistryItems.CREATIVE_DIMENSIONAL_BATTERY, "creative");
        });
        chapter(guide, "controller", RegistryItems.DIMENSIONAL_CONTROLLER, c -> c
                .item(RegistryItems.DIMENSIONAL_CONTROLLER, "about").crafting("dimensional_controller")
                .heading("totals").text("totals").heading("charging").text("charging").text("slots")
                .heading("alerts").text("alerts"));
        chapter(guide, "tesla", RegistryItems.TESLA_BROADCASTER, c -> c
                .item(RegistryItems.TESLA_BROADCASTER, "about").crafting("tesla_broadcaster")
                .heading("area").text("area").heading("preview").text("preview").heading("machines").text("machines")
                .heading("split").text("split").heading("charging").text("charging").tip("corner"));
        chapter(guide, "configurator", RegistryItems.DIMENSIONAL_CONFIGURATOR, c -> c
                .item(RegistryItems.DIMENSIONAL_CONFIGURATOR, "about").crafting("dimensional_configurator")
                .heading("copy").text("copy").heading("wrench").text("wrench").heading("hud").text("hud")
                .heading("hidden").text("hidden"));
        chapter(guide, "monitoring", Items.CLOCK, c -> c
                .heading("statistics").text("statistics").heading("rankings").text("rankings")
                .heading("connections").text("connections").heading("highlight").text("highlight")
                .heading("settings").text("settings"));
        chapter(guide, "trouble", Items.REDSTONE_TORCH, c -> c
                .heading("nothing").text("nothing").heading("slow").text("slow").heading("lost").text("lost")
                .heading("unloaded").text("unloaded").heading("denied").text("denied"));
        Guides.register(guide.build());
    }

    private static Identifier arrow(String name) {
        return DimensionalFlux.location("textures/gui/icons/guide/" + name + ".png");
    }

    private static Component key(String path) {
        return Component.translatable("guide.dimensionalflux." + path);
    }

    /** A chapter whose content is written with the short names of this guide's language keys. */
    private static void chapter(Guide.Builder guide, String id, ItemLike icon, Consumer<Chapter> content) {
        // the item holders resolve when the guide is laid out, after registration
        guide.chapter(id, () -> new ItemStack(icon), chapter -> content.accept(new Chapter(id, chapter)));
    }

    /** The library chapter with this guide's key conventions: {@code <chapter>.<name>} and {@code <chapter>.h.<name>}. */
    private static final class Chapter {
        private final String id;
        final Guide.Chapter chapter;

        Chapter(String id, Guide.Chapter chapter) {
            this.id = id;
            this.chapter = chapter;
        }

        private String key(String name) {
            return "guide.dimensionalflux." + id + "." + name;
        }

        Chapter heading(String name) {
            chapter.heading(key("h." + name));
            return this;
        }

        Chapter text(String name) {
            chapter.text(key(name), REFERENCES.getOrDefault(id + "." + name, List.of()).toArray(String[]::new));
            return this;
        }

        Chapter tip(String name) {
            chapter.tip("guide.dimensionalflux.tip", key(name));
            return this;
        }

        Chapter warning(String name) {
            chapter.warning("guide.dimensionalflux.warning", key(name));
            return this;
        }

        /** A tip about another mod by the author: its name opens the mod's page after the game's confirmation. */
        Chapter modTip(String name, String url) {
            chapter.link("guide.dimensionalflux.mod." + name, key(name), url);
            return this;
        }

        Chapter item(ItemLike item, String name) {
            chapter.item(() -> new ItemStack(item), key(name));
            return this;
        }

        Chapter items(ItemLike... items) {
            chapter.items(() -> java.util.Arrays.stream(items).map(ItemStack::new).toList());
            return this;
        }

        Chapter crafting(String recipe) {
            chapter.crafting(DimensionalFlux.location(recipe));
            return this;
        }
    }
}
