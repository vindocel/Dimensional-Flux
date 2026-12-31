package dimensionalflux.gametest;

import dimensionalflux.DimensionalFlux;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalDataComponents;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.common.connection.DimensionalNetworkData;
import dimensionalflux.common.device.TileDimensionalEmitter;
import dimensionalflux.common.device.TileDimensionalReceiver;
import dimensionalflux.common.util.MachineEnergy;
import dimensionalflux.common.device.TileDimensionalBattery;
import dimensionalflux.register.RegistryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * GameTests of Dimensional Flux, run on a dedicated test server by the {@code runGameTestServer} task and in CI. They live
 * in their own source set and test mod, so they are never part of the released jar.
 */
@EventBusSubscriber(modid = DimensionalFluxGameTests.MOD_ID)
final class DimensionalFluxGameTests {
    static final String MOD_ID = "dimensionalflux_gametest";

    private static final Identifier STRUCTURE = DimensionalFlux.location("port_validation");
    private static final Identifier TELEMETRY = DimensionalFlux.location("port_telemetry");
    private static final Identifier TRANSFER = DimensionalFlux.location("port_transfer");
    private static final Identifier STORAGE = DimensionalFlux.location("port_storage");
    private static final Identifier SECURITY = DimensionalFlux.location("port_security");
    private static final Identifier CELL = DimensionalFlux.location("port_cell");
    private static final Identifier MATERIALS = DimensionalFlux.location("port_materials");
    private static final Identifier PLUG_PRIORITY = DimensionalFlux.location("port_plug_priority");
    private static final Identifier POINT_PRIORITY = DimensionalFlux.location("port_point_priority");
    private static final Identifier PLACEMENT_ACCESS = DimensionalFlux.location("port_placement_access");
    private static final Identifier CONFIGURATOR_PASTE = DimensionalFlux.location("port_configurator_paste");
    private static final Identifier PASTE_BATTERY_ENERGY = DimensionalFlux.location("paste_preserves_battery_energy");
    private static final Identifier PASTE_DENIED_ATOMIC = DimensionalFlux.location("paste_denied_does_not_mutate");
    private static final Identifier BACKUP_UNDERFLOW = DimensionalFlux.location("backup_max_long_guest_no_underflow");
    private static final Identifier DELETE_QUEUED = DimensionalFlux.location("delete_disconnects_queued_device");
    private static final Identifier MEMBERS_MASK_SUPER = DimensionalFlux.location("members_view_masks_super_admin");
    private static final Identifier WIPE_ENERGY = DimensionalFlux.location("config_wipe_preserves_energy_without_config");
    private static final Identifier DORMANT_BATTERY = DimensionalFlux.location("dormant_battery_fillup_updates_gauge");
    private static final Identifier OFFHAND_CONFIGURATOR = DimensionalFlux.location("offhand_configurator_works");
    private static final Identifier TESLA_UPPER_CONFIGURE = DimensionalFlux.location("tesla_upper_half_configure_copy_paste");
    private static final Identifier BACKUP_BRIDGE_LOOP = DimensionalFlux.location("backup_bridge_loop_detected");
    private static final Identifier BATTERY_ZERO_CLAMP = DimensionalFlux.location("battery_zero_capacity_limit_clamp");
    private static final Identifier PASSWORD_HASH_MIGRATION = DimensionalFlux.location("password_hash_and_legacy_migration");
    private static final Identifier CONFIGURATOR_WAND = DimensionalFlux.location("port_configurator_wand");
    private static final Identifier DEVICE_RECIPES = DimensionalFlux.location("port_device_recipes");
    private static final Identifier MONITORING = DimensionalFlux.location("port_monitoring");
    private static final Identifier ORE_GENERATION = DimensionalFlux.location("port_ore_generation");
    private static final Identifier MAP_COLORS = DimensionalFlux.location("port_map_colors");
    private static final Identifier DEFICIT_ALERT = DimensionalFlux.location("port_deficit_alert");
    private static final Identifier SATURATION = DimensionalFlux.location("port_saturation");
    private static final Identifier SHARD_RECIPES = DimensionalFlux.location("port_shard_recipes");
    private static final Identifier MOUNTING_FACE = DimensionalFlux.location("port_mounting_face");
    private static final Identifier CONNECTOR_ORIENTATION = DimensionalFlux.location("port_connector_orientation");
    private static final Identifier ACTIVE_STATE = DimensionalFlux.location("port_active_state");
    private static final Identifier TESLA_AREA = DimensionalFlux.location("port_tesla_area");
    private static final Identifier TESLA_OFFSET = DimensionalFlux.location("port_tesla_offset");
    private static final Identifier TESLA_PREVIEW = DimensionalFlux.location("port_tesla_preview");
    private static final Identifier HIDE_BLOCK = DimensionalFlux.location("port_hide_block");
    private static final Identifier TESLA_TARGETS = DimensionalFlux.location("port_tesla_targets");
    private static final Identifier TESLA_INPUTS = DimensionalFlux.location("port_tesla_inputs");
    private static final Identifier MACHINE_EDIT = DimensionalFlux.location("port_machine_edit");
    private static final Identifier STAGING_CEILING = DimensionalFlux.location("port_staging_ceiling");
    private static final Identifier REDSTONE_MODE = DimensionalFlux.location("port_redstone_mode");
    private static final Identifier SHARE_BY_DEMAND = DimensionalFlux.location("port_share_by_demand");
    private static final Identifier SCOREBOARD_TEAM = DimensionalFlux.location("port_scoreboard_team");
    private static final Identifier FAILOVER = DimensionalFlux.location("port_failover");
    private static final Identifier CURIOS_CHARGING = DimensionalFlux.location("port_curios_charging");
    private static final Identifier RECEIVER_PULL = DimensionalFlux.location("port_receiver_pull");
    private static final Identifier NETWORK_BRIDGE = DimensionalFlux.location("port_network_bridge");
    private static final Identifier BRIDGE_LOOP = DimensionalFlux.location("port_bridge_loop");
    private static final Identifier LOGISTICS_NODE = DimensionalFlux.location("port_logistics_node");
    private static final Identifier TESLA_BATTERY_GROUP = DimensionalFlux.location("port_tesla_battery_group");
    private static final Identifier TESLA_MINER_OFF = DimensionalFlux.location("port_tesla_miner_off");
    private static final Identifier BACKUP_ACCESS = DimensionalFlux.location("port_backup_access");
    private static final Identifier DEVICE_SHAPES = DimensionalFlux.location("device_shapes");
    private static final Identifier CONTROLLER_LIGHTS = DimensionalFlux.location("controller_lights");
    private static final Identifier BATTERY_RESERVE = DimensionalFlux.location("battery_reserve");
    private static final Identifier DEVICE_REQUESTS = DimensionalFlux.location("device_requests");
    private static final Identifier BACKUP_PULL = DimensionalFlux.location("port_backup_pull");
    private static final Identifier HOME_MACHINE_NAME = DimensionalFlux.location("port_home_machine_name");
    private static final Identifier TESLA_BACKUP = DimensionalFlux.location("port_tesla_backup");
    private static final Identifier RECEIVER_LOCK = DimensionalFlux.location("port_receiver_lock");
    private static final Identifier RECEIVER_FULL_INPUT = DimensionalFlux.location("port_receiver_full_input");
    private static final Identifier RECEIVER_SHARED = DimensionalFlux.location("port_receiver_shared");
    private static final Identifier TESLA_WIRELESS_BACKUP = DimensionalFlux.location("port_tesla_wireless_backup");
    private static final Identifier SHARED_INVENTORY = DimensionalFlux.location("shared_inventory");
    private static final Identifier TESLA_VISITORS = DimensionalFlux.location("tesla_inventory_visitors");
    private static final Identifier PLAYER_ACCESS = DimensionalFlux.location("player_access");
    private static final Identifier MEMBER_CHARGING_SLOTS = DimensionalFlux.location("member_charging_slots");
    private static final Identifier TESLA_PER_TICK_INPUT = DimensionalFlux.location("port_tesla_per_tick_input");
    private static final Identifier STEADY_PULL = DimensionalFlux.location("port_steady_pull");
    private static final Identifier GREEDY_PULL = DimensionalFlux.location("port_greedy_pull");
    private static final Identifier BATTERY_POOL = DimensionalFlux.location("port_battery_pool");
    private static final Identifier RESERVE_ESTIMATE = DimensionalFlux.location("port_reserve_estimate");
    private static final Identifier CROSS_DIMENSION_PRIORITY = DimensionalFlux.location("port_cross_dimension_priority");
    private static final Identifier CHUNK_ONLINE_RULE = DimensionalFlux.location("port_chunk_online_rule");
    private static final Identifier WRENCH_PICKUP = DimensionalFlux.location("port_wrench_pickup");
    private static final Identifier SPACED_PULL = DimensionalFlux.location("port_spaced_pull");
    private static final Identifier CONFIGURATION = DimensionalFlux.location("configuration");
    /** The energy store of the stick used as a charged curio. */
    private static final SimpleEnergyHandler CURIO_BATTERY = new SimpleEnergyHandler(1_000_000);
    private static final SimpleEnergyHandler WIRELESS_BATTERY = new SimpleEnergyHandler(1_000_000);
    private static final SimpleEnergyHandler LIMITED_ITEM = new SimpleEnergyHandler(1_000_000, 300, 0);
    /** A breeze rod in the main hand and an iron helmet in the armor slot of the member charging test. */
    private static final SimpleEnergyHandler HAND_CELL = new SimpleEnergyHandler(1000);
    private static final SimpleEnergyHandler ARMOR_CELL = new SimpleEnergyHandler(1_000_000);
    private static final Map<BlockPos, SimpleEnergyHandler> EMITTERS = new HashMap<>();

    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        // a stick stands in for a charged accessory in the Curios test
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> CURIO_BATTERY, net.minecraft.world.item.Items.STICK);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> WIRELESS_BATTERY, net.minecraft.world.item.Items.BLAZE_ROD);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> LIMITED_ITEM, net.minecraft.world.item.Items.FIRE_CHARGE);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> HAND_CELL, net.minecraft.world.item.Items.BREEZE_ROD);
        event.registerItem(Capabilities.Energy.ITEM, (stack, access) -> ARMOR_CELL, net.minecraft.world.item.Items.IRON_HELMET);
        event.registerBlock(Capabilities.Energy.BLOCK,
                (level, pos, state, entity, side) -> EMITTERS.get(pos), Blocks.FURNACE);
        // a machine with side configuration: it accepts energy only through its bottom face
        event.registerBlock(Capabilities.Energy.BLOCK,
                (level, pos, state, entity, side) -> side == null || side == Direction.DOWN ? EMITTERS.get(pos) : null,
                Blocks.BLAST_FURNACE);
    }

    @SubscribeEvent
    static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, registry -> {
            registry.register(TRANSFER, DimensionalFluxGameTests::transfer);
            registry.register(TELEMETRY, DimensionalFluxGameTests::telemetry);
            registry.register(STORAGE, DimensionalFluxGameTests::storage);
            registry.register(SECURITY, DimensionalFluxGameTests::security);
            registry.register(CELL, DimensionalFluxGameTests::cell);
            registry.register(MATERIALS, DimensionalFluxGameTests::materials);
            registry.register(PLUG_PRIORITY, DimensionalFluxGameTests::plugPriority);
            registry.register(POINT_PRIORITY, DimensionalFluxGameTests::pointPriority);
            registry.register(PLACEMENT_ACCESS, DimensionalFluxGameTests::placementAccess);
            registry.register(CONFIGURATOR_PASTE, DimensionalFluxGameTests::configuratorPaste);
            registry.register(PASTE_BATTERY_ENERGY, DimensionalFluxGameTests::pastePreservesBatteryEnergy);
            registry.register(PASTE_DENIED_ATOMIC, DimensionalFluxGameTests::pasteDeniedDoesNotMutate);
            registry.register(BACKUP_UNDERFLOW, DimensionalFluxGameTests::backupMaxLongGuestNoUnderflow);
            registry.register(DELETE_QUEUED, DimensionalFluxGameTests::deleteDisconnectsQueuedDevice);
            registry.register(MEMBERS_MASK_SUPER, DimensionalFluxGameTests::membersViewMasksSuperAdmin);
            registry.register(WIPE_ENERGY, DimensionalFluxGameTests::configWipePreservesEnergyWithoutConfig);
            registry.register(DORMANT_BATTERY, DimensionalFluxGameTests::dormantBatteryFillupUpdatesGauge);
            registry.register(OFFHAND_CONFIGURATOR, DimensionalFluxGameTests::offhandConfiguratorWorks);
            registry.register(TESLA_UPPER_CONFIGURE, DimensionalFluxGameTests::teslaUpperHalfConfigureCopyPaste);
            registry.register(BACKUP_BRIDGE_LOOP, DimensionalFluxGameTests::backupBridgeLoopDetected);
            registry.register(BATTERY_ZERO_CLAMP, DimensionalFluxGameTests::batteryZeroCapacityLimitClamp);
            registry.register(PASSWORD_HASH_MIGRATION, DimensionalFluxGameTests::passwordHashAndLegacyMigration);
            registry.register(CONFIGURATOR_WAND, DimensionalFluxGameTests::configuratorWand);
            registry.register(DEVICE_RECIPES, DimensionalFluxGameTests::deviceRecipes);
            registry.register(MONITORING, DimensionalFluxGameTests::monitoring);
            registry.register(ORE_GENERATION, DimensionalFluxGameTests::oreGeneration);
            registry.register(MAP_COLORS, DimensionalFluxGameTests::mapColors);
            registry.register(DEFICIT_ALERT, DimensionalFluxGameTests::deficitAlert);
            registry.register(SATURATION, DimensionalFluxGameTests::saturation);
            registry.register(SHARD_RECIPES, DimensionalFluxGameTests::shardRecipes);
            registry.register(MOUNTING_FACE, DimensionalFluxGameTests::mountingFace);
            registry.register(CONNECTOR_ORIENTATION, DimensionalFluxGameTests::connectorOrientation);
            registry.register(ACTIVE_STATE, DimensionalFluxGameTests::activeState);
            registry.register(TESLA_AREA, DimensionalFluxGameTests::teslaArea);
            registry.register(TESLA_OFFSET, DimensionalFluxGameTests::teslaOffset);
            registry.register(TESLA_PREVIEW, DimensionalFluxGameTests::teslaPreview);
            registry.register(HIDE_BLOCK, DimensionalFluxGameTests::hideBlock);
            registry.register(TESLA_TARGETS, DimensionalFluxGameTests::teslaTargets);
            registry.register(TESLA_INPUTS, DimensionalFluxGameTests::teslaInputs);
            registry.register(MACHINE_EDIT, DimensionalFluxGameTests::machineEdit);
            registry.register(STAGING_CEILING, DimensionalFluxGameTests::stagingCeiling);
            registry.register(REDSTONE_MODE, DimensionalFluxGameTests::redstoneMode);
            registry.register(SHARE_BY_DEMAND, DimensionalFluxGameTests::shareByDemand);
            registry.register(SCOREBOARD_TEAM, DimensionalFluxGameTests::scoreboardTeam);
            registry.register(FAILOVER, DimensionalFluxGameTests::failover);
            registry.register(CURIOS_CHARGING, DimensionalFluxGameTests::curiosCharging);
            registry.register(RECEIVER_PULL, DimensionalFluxGameTests::receiverPull);
            registry.register(NETWORK_BRIDGE, DimensionalFluxGameTests::networkBridge);
            registry.register(BRIDGE_LOOP, DimensionalFluxGameTests::bridgeLoop);
            registry.register(LOGISTICS_NODE, DimensionalFluxGameTests::logisticsNode);
            registry.register(TESLA_BACKUP, DimensionalFluxGameTests::teslaBackup);
            registry.register(RECEIVER_LOCK, DimensionalFluxGameTests::receiverLock);
            registry.register(RECEIVER_FULL_INPUT, DimensionalFluxGameTests::receiverFullInput);
            registry.register(RECEIVER_SHARED, DimensionalFluxGameTests::receiverShared);
            registry.register(TESLA_WIRELESS_BACKUP, DimensionalFluxGameTests::teslaWirelessBackup);
            registry.register(SHARED_INVENTORY, DimensionalFluxGameTests::sharedInventory);
            registry.register(TESLA_VISITORS, DimensionalFluxGameTests::teslaVisitors);
            registry.register(PLAYER_ACCESS, DimensionalFluxGameTests::playerAccess);
            registry.register(MEMBER_CHARGING_SLOTS, DimensionalFluxGameTests::memberChargingSlots);
            registry.register(HOME_MACHINE_NAME, DimensionalFluxGameTests::homeMachineName);
            registry.register(BACKUP_PULL, DimensionalFluxGameTests::backupPull);
            registry.register(BACKUP_ACCESS, DimensionalFluxGameTests::backupAccess);
            registry.register(DEVICE_SHAPES, DimensionalFluxGameTests::deviceShapes);
            registry.register(CONTROLLER_LIGHTS, DimensionalFluxGameTests::controllerLights);
            registry.register(BATTERY_RESERVE, DimensionalFluxGameTests::batteryReserve);
            registry.register(DEVICE_REQUESTS, DimensionalFluxGameTests::deviceRequests);
            registry.register(TESLA_MINER_OFF, DimensionalFluxGameTests::teslaMinerOff);
            registry.register(TESLA_BATTERY_GROUP, DimensionalFluxGameTests::teslaBatteryGroup);
            registry.register(TESLA_PER_TICK_INPUT, DimensionalFluxGameTests::teslaPerTickInput);
            registry.register(STEADY_PULL, DimensionalFluxGameTests::steadyPull);
            registry.register(GREEDY_PULL, DimensionalFluxGameTests::greedyPull);
            registry.register(BATTERY_POOL, DimensionalFluxGameTests::batteryPool);
            registry.register(RESERVE_ESTIMATE, DimensionalFluxGameTests::reserveEstimate);
            registry.register(CROSS_DIMENSION_PRIORITY, DimensionalFluxGameTests::crossDimensionPriority);
            registry.register(CHUNK_ONLINE_RULE, DimensionalFluxGameTests::chunkOnlineRule);
            registry.register(WRENCH_PICKUP, DimensionalFluxGameTests::wrenchPickup);
            registry.register(SPACED_PULL, DimensionalFluxGameTests::spacedPull);
            registry.register(CONFIGURATION, DimensionalFluxGameTests::configuration);
        });
    }

    @SubscribeEvent
    static void tests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(STRUCTURE, new TestEnvironmentDefinition.AllOf(List.of()));
        var data = new TestData<>(environment, STRUCTURE, 200, 0, true, Rotation.NONE);
        event.registerTest(CONFIGURATION, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, CONFIGURATION), data));
        event.registerTest(CONTROLLER_LIGHTS, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, CONTROLLER_LIGHTS), data));
        event.registerTest(BATTERY_RESERVE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, BATTERY_RESERVE), data));
        event.registerTest(TESLA_WIRELESS_BACKUP, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TESLA_WIRELESS_BACKUP), data));
        event.registerTest(SHARED_INVENTORY, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, SHARED_INVENTORY), data));
        event.registerTest(TESLA_VISITORS, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TESLA_VISITORS), data));
        event.registerTest(PLAYER_ACCESS, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, PLAYER_ACCESS), data));
        event.registerTest(MEMBER_CHARGING_SLOTS, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, MEMBER_CHARGING_SLOTS), data));
        for (Identifier id : List.of(TELEMETRY, TRANSFER, STORAGE, SECURITY, CELL, MATERIALS, PLUG_PRIORITY, POINT_PRIORITY, PLACEMENT_ACCESS, CONFIGURATOR_PASTE, PASTE_BATTERY_ENERGY, PASTE_DENIED_ATOMIC, BACKUP_UNDERFLOW, DELETE_QUEUED, MEMBERS_MASK_SUPER, WIPE_ENERGY, DORMANT_BATTERY, OFFHAND_CONFIGURATOR, TESLA_UPPER_CONFIGURE, BACKUP_BRIDGE_LOOP, BATTERY_ZERO_CLAMP, PASSWORD_HASH_MIGRATION, CONFIGURATOR_WAND, DEVICE_RECIPES, MONITORING, ORE_GENERATION, MAP_COLORS, SATURATION, SHARD_RECIPES, MOUNTING_FACE, CONNECTOR_ORIENTATION, ACTIVE_STATE, TESLA_AREA, TESLA_OFFSET, TESLA_PREVIEW, HIDE_BLOCK, TESLA_TARGETS, TESLA_INPUTS, MACHINE_EDIT, STAGING_CEILING, REDSTONE_MODE, SHARE_BY_DEMAND, SCOREBOARD_TEAM, RECEIVER_PULL, NETWORK_BRIDGE, BRIDGE_LOOP, STEADY_PULL, GREEDY_PULL, BATTERY_POOL, CHUNK_ONLINE_RULE, WRENCH_PICKUP, SPACED_PULL, TESLA_BACKUP, RECEIVER_LOCK, RECEIVER_FULL_INPUT, RECEIVER_SHARED, HOME_MACHINE_NAME, BACKUP_PULL, BACKUP_ACCESS, DEVICE_SHAPES, DEVICE_REQUESTS)) {
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
        }
        // the deficit alert waits 30 seconds, so its test runs longer
        var slow = new TestData<>(environment, STRUCTURE, 900, 0, true, Rotation.NONE);
        event.registerTest(DEFICIT_ALERT, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, DEFICIT_ALERT), slow));
        event.registerTest(FAILOVER, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, FAILOVER), slow));
        event.registerTest(RESERVE_ESTIMATE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, RESERVE_ESTIMATE), slow));
        event.registerTest(CROSS_DIMENSION_PRIORITY, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, CROSS_DIMENSION_PRIORITY), slow));
        if (net.neoforged.fml.ModList.get().isLoaded("logisticsnetworks")) {
            event.registerTest(LOGISTICS_NODE, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, LOGISTICS_NODE), data));
        }
        if (net.neoforged.fml.ModList.get().isLoaded("biggerreactorsrework")) {
            event.registerTest(TESLA_PER_TICK_INPUT, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TESLA_PER_TICK_INPUT), data));
            event.registerTest(TESLA_BATTERY_GROUP, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TESLA_BATTERY_GROUP), data));
        }
        if (net.neoforged.fml.ModList.get().isLoaded("dimensionalfluxminer")) {
            event.registerTest(TESLA_MINER_OFF, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TESLA_MINER_OFF), data));
        }
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            event.registerTest(CURIOS_CHARGING, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, CURIOS_CHARGING), data));
        }
    }

    /** Configuration overrides affect real handlers and filters without changing the saved file. */
    private static void configuration(GameTestHelper helper) {
        var before = dimensionalflux.DimensionalConfig.overrides();
        var file = dimensionalflux.DimensionalConfig.fileValues(false);
        var furnace = new BlockPos(1, 2, 1);
        helper.setBlock(furnace, Blocks.FURNACE);
        EMITTERS.put(helper.absolutePos(furnace), new SimpleEnergyHandler(1000));
        var receiver = new dimensionalflux.common.device.DimensionalReceiverHandler(() -> {});
        helper.assertTrue(receiver.bindMachine(helper.getLevel(), helper.absolutePos(furnace), Direction.DOWN), "Could not bind the cached test receiver");
        receiver.onCycleStart();
        helper.assertTrue(receiver.getRequest() > 0, "The unblocked cached receiver had no demand");
        try {
            dimensionalflux.DimensionalConfig.setOverrides(Map.of(
                    "energy.batteryCapacity", "9007199254740993", "energy.batteryTransfer", 1234,
                    "worldgen.enableOreGeneration", false,
                    "blacklist.blockBlacklistStrings", List.of("#minecraft:mineable/pickaxe"),
                    "blacklist.itemBlackListStrings", List.of("#minecraft:logs")));
            var battery = new dimensionalflux.common.device.DimensionalBatteryHandler();
            helper.assertTrue(battery.getMaxEnergyStorage() == 9007199254740993L && battery.getLimit() == 1234,
                    "Configured battery capacity or initial transfer lost precision");
            helper.assertTrue(MachineEnergy.isItemBlacklisted(new ItemStack(net.minecraft.world.item.Items.OAK_LOG)), "Item tag blacklist was ignored");
            helper.assertTrue(MachineEnergy.machine(helper.getLevel().getBlockEntity(helper.absolutePos(furnace)), Direction.UP) == null,
                    "Block tag blacklist did not block the furnace capability");
            receiver.onCycleStart();
            helper.assertTrue(receiver.getRequest() == 0, "A cached receiver ignored the updated blacklist");
            // the shard ores belong to Steelframe Lib: with the option off this mod no longer asks for them
            helper.assertTrue(!steelframe.api.material.Materials.generates(steelframe.api.material.Materials.DIMENSIONAL_FLUX_SHARD),
                    "Disabled worldgen still asked the library for shard ores");
            var active = dimensionalflux.DimensionalConfig.overrides();
            for (var bad : List.of(Map.of("energy.batteryCapacity", "9223372036854775808"),
                    Map.of("energy.batteryCapacity", "1.5"), Map.of("worldgen.enableOreGeneration", "false"), Map.of("unknown.option", 1))) {
                boolean rejected = false;
                try { dimensionalflux.DimensionalConfig.setOverrides(bad); }
                catch (IllegalArgumentException expected) { rejected = true; }
                helper.assertTrue(rejected && dimensionalflux.DimensionalConfig.overrides().equals(active), "Invalid override changed the active configuration");
            }
            boolean locked = false;
            try { dimensionalflux.DimensionalConfig.saveValues(false, Map.of("energy.batteryCapacity", 100)); }
            catch (IllegalStateException expected) { locked = true; }
            helper.assertTrue(locked && file.equals(dimensionalflux.DimensionalConfig.fileValues(false)), "Scripted configuration changed the saved file");
            var buffer = io.netty.buffer.Unpooled.buffer();
            try {
                var payload = dimensionalflux.network.s2c.ConfigStatePayload.current();
                dimensionalflux.network.s2c.ConfigStatePayload.STREAM_CODEC.encode(buffer, payload);
                helper.assertTrue(dimensionalflux.network.s2c.ConfigStatePayload.STREAM_CODEC.decode(buffer).equals(payload), "Configuration payload round trip failed");
            } finally { buffer.release(); }
        } finally {
            dimensionalflux.DimensionalConfig.setOverrides(before);
        }
        helper.assertTrue(file.equals(dimensionalflux.DimensionalConfig.fileValues(false)), "Configuration overrides changed TOML values");
        receiver.onCycleStart();
        helper.assertTrue(receiver.getRequest() > 0, "The cached receiver did not resume after the filter was cleared");
        helper.succeed();
    }

    /**
     * A consumer with no generator leaves its demand unmet: after 30 seconds a network with alerts switched on and a
     * Dimensional Controller warns once; with alerts left off (the default) or without a controller it never warns.
     */
    private static void deficitAlert(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortDeficit"));
        var data = DimensionalNetworkData.getInstance();
        // switched on with a controller: warns; default (off) with a controller: silent; on without a controller: silent
        var warned = data.createNetwork(player, "Deficit on", 0xB02E26, SecurityLevel.PUBLIC, "");
        var quiet = data.createNetwork(player, "Deficit default", 0x169C9C, SecurityLevel.PUBLIC, "");
        var lonely = data.createNetwork(player, "Deficit no controller", 0x3C44AA, SecurityLevel.PUBLIC, "");
        // switched on with a controller that is then broken: silent, but the switch stays on
        var broken = data.createNetwork(player, "Deficit broken controller", 0x80C71F, SecurityLevel.PUBLIC, "");
        broken.setAlertsEnabled(true);
        helper.assertTrue(!quiet.isAlertsEnabled(), "Alerts are on by default");
        warned.setAlertsEnabled(true);
        lonely.setAlertsEnabled(true);
        var networks = new dimensionalflux.common.connection.DimensionalNetwork[]{warned, quiet, lonely, broken};
        for (int i = 0; i < 4; i++) {
            var receiverPos = new BlockPos(2, 2, 1 + i * 3);
            var sink = receiverPos.east();
            EMITTERS.put(helper.absolutePos(sink), new SimpleEnergyHandler(10_000_000, 500, 0));
            helper.setBlock(sink, Blocks.FURNACE);
            helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
            var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
            receiver.setOwnerUUID(player.getUUID());
            helper.assertTrue(receiver.connect(networks[i]), "Could not link the receiver");
            if (i != 2) {
                var controllerPos = new BlockPos(0, 2, 1 + i * 3);
                helper.setBlock(controllerPos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
                var controller = helper.getBlockEntity(controllerPos, dimensionalflux.common.device.TileDimensionalDevice.class);
                controller.setOwnerUUID(player.getUUID());
                helper.assertTrue(controller.connect(networks[i]), "Could not link the controller");
            }
        }
        helper.runAfterDelay(5 * 20, () -> {
            helper.assertTrue(broken.getLogicalDevices(dimensionalflux.common.connection.DimensionalNetwork.CONTROLLER).size() == 1,
                    "The controller to break is not linked");
            helper.setBlock(new BlockPos(0, 2, 10), Blocks.AIR);
        });
        helper.runAfterDelay(6 * 20, () -> helper.assertTrue(
                broken.getLogicalDevices(dimensionalflux.common.connection.DimensionalNetwork.CONTROLLER).isEmpty(),
                "The broken controller is still linked"));
        helper.runAfterDelay(25 * 20, () -> helper.assertTrue(warned.getStatistics().alertsSent == 0,
                "Warned before 30 seconds of deficit"));
        helper.runAfterDelay(34 * 20, () -> {
            helper.assertTrue(warned.getStatistics().alertsSent == 1, "Expected one warning, got " + warned.getStatistics().alertsSent);
            helper.assertTrue(quiet.getStatistics().alertsSent == 0, "A network with alerts off warned");
            helper.assertTrue(lonely.getStatistics().alertsSent == 0, "A network without a controller warned");
            helper.assertTrue(broken.getStatistics().alertsSent == 0, "A network whose controller was broken warned");
            helper.assertTrue(broken.isAlertsEnabled(), "Breaking the controller changed the switch");
            helper.assertTrue(quiet.getStatistics().deficit && lonely.getStatistics().deficit, "Deficit not reported without alerts");
            for (int i = 0; i < 4; i++) EMITTERS.remove(helper.absolutePos(new BlockPos(2, 2, 1 + i * 3).east()));
            helper.succeed();
        });
    }
    private static void connectorOrientation(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        float oldYaw = player.getYRot(), oldPitch = player.getXRot();
        var support = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        int checked = 0;
        try {
            for (var block : List.of(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), RegistryBlocks.DIMENSIONAL_EMITTER.get())) {
                for (Direction face : Direction.values()) for (Direction look : Direction.Plane.HORIZONTAL) {
                    var target = support.relative(face);
                    level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                    player.setPos(support.getX() + 5.5, support.getY() + 1, support.getZ() + 5.5);
                    player.setYRot(look.toYRot());
                    player.setXRot(0);
                    var stack = new ItemStack(block);
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                    var hit = new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(support).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5),
                            face, support, false);
                    var context = new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, stack, hit);
                    ((net.minecraft.world.item.BlockItem) stack.getItem()).place(context);
                    var state = level.getBlockState(target);
                    helper.assertTrue(state.is(block), "Placement failed: " + block + "/" + face + "/" + look);
                    helper.assertTrue(dimensionalflux.common.block.DimensionalConnectorBlock.getMountingSide(state) == face.getOpposite(), "Placement changed the energy-transfer face");
                    if (face.getAxis().isVertical()) {
                        int spin = state.getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION);
                        var front = connectorFront(face, spin);
                        helper.assertTrue(front.distance(look.getStepX(), 0, look.getStepZ()) < 0.0001f, "Model front does not follow player: " + face + "/" + look + "/" + front);
                        for (Rotation rotation : Rotation.values()) {
                            var rotated = state.rotate(rotation);
                            var rotatedFront = connectorFront(face, rotated.getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION));
                            var expected = rotation.rotate(look);
                            helper.assertTrue(rotatedFront.distance(expected.getStepX(), 0, expected.getStepZ()) < 0.0001f, "Structure rotation lost the front direction");
                        }
                        for (var mirror : net.minecraft.world.level.block.Mirror.values()) {
                            var mirrored = state.mirror(mirror);
                            var mirroredFront = connectorFront(face, mirrored.getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION));
                            var expected = mirror.mirror(look);
                            helper.assertTrue(mirroredFront.distance(expected.getStepX(), 0, expected.getStepZ()) < 0.0001f, "Mirroring lost the front direction");
                        }
                    } else {
                        helper.assertTrue(state.getValue(dimensionalflux.common.block.DimensionalConnectorBlock.FACING) == face &&
                                state.getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION) == 0, "Side mounting orientation changed");
                    }
                    level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
                    checked++;
                }
            }
        } finally {
            player.setYRot(oldYaw);
            player.setXRot(oldPitch);
        }
        DimensionalFlux.LOGGER.info("VALIDATION connector placement: {} real placements across both devices, six mounting faces and four look directions", checked);
        helper.succeed();
    }

    private static org.joml.Vector3f connectorFront(Direction face, int spin) {
        float rx = face == Direction.UP ? 270 : 90;
        return new org.joml.Vector3f(0, 1, 0).rotate(new org.joml.Quaternionf().rotateYXZ(
                (float) Math.toRadians(-spin * 90), (float) Math.toRadians(-rx), 0));
    }

    private static void telemetry(GameTestHelper helper) {
        var history = new dimensionalflux.common.util.TransferHistory(30);
        for (int i = 0; i < 20; i++) history.record(i == 3 ? 1000 : 0, i == 7 ? 400 : 0);
        helper.assertTrue(history.input()[0] == 50 && history.output()[0] == 20, "Sub-second pulses were missed or input/output cancelled");
        for (int i = 0; i < 20; i++) history.record(Long.MAX_VALUE, Long.MAX_VALUE);
        helper.assertTrue(history.input()[1] == Long.MAX_VALUE && history.output()[1] == Long.MAX_VALUE, "Large rate average overflowed");
        for (int i = 0; i < 20; i++) history.record(0, 0);
        helper.assertTrue(history.input()[2] == 0 && history.output()[2] == 0, "Idle interval retained stale energy");
        helper.assertTrue(dimensionalflux.common.util.TransferHistory.average(new long[]{Long.MAX_VALUE, Long.MAX_VALUE}) == Long.MAX_VALUE, "History mean overflowed");
        helper.assertTrue(dimensionalflux.common.util.TransferHistory.average(new long[]{1, -2}) == 0, "Signed mean rounds incorrectly");
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        history.write(buf);
        var decoded = new dimensionalflux.common.util.TransferHistory(30);
        decoded.read(buf);
        helper.assertTrue(java.util.Arrays.equals(decoded.input(), history.input()) && java.util.Arrays.equals(decoded.output(), history.output()), "Rate packet changed samples");
        buf.release();
        for (int i = 0; i < 31 * 20; i++) history.record(0, 9);
        helper.assertTrue(history.output().length == 30 && history.output()[0] == 9, "History did not expire old points");
        var network = DimensionalNetworkData.getInstance().createNetwork(FakePlayerFactory.getMinecraft(helper.getLevel()), "Telemetry", 0x223344, SecurityLevel.PUBLIC, "");
        var stats = network.getStatistics();
        stats.history.replace(new long[]{50, 90}, new long[]{20, 40});
        var statsBuf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        dimensionalflux.common.connection.StatisticsView.STREAM_CODEC.encode(statsBuf, stats.view());
        var decodedStats = new dimensionalflux.common.connection.NetworkStatistics(network);
        decodedStats.apply(dimensionalflux.common.connection.StatisticsView.STREAM_CODEC.decode(statsBuf));
        statsBuf.release();
        helper.assertTrue(java.util.Arrays.equals(decodedStats.history.input(), new long[]{50, 90}) && java.util.Arrays.equals(decodedStats.history.output(), new long[]{20, 40}), "Network statistics did not preserve both series");
        helper.succeed();
    }

    /**
     * Pushing machines may move far more than the buffer ceiling through a network while it is consumed, but once
     * the consumer is gone the Emitters keep at most the ceiling (1,000,000 FE).
     */
    private static void stagingCeiling(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortStaging"));
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Staging ceiling", 0x44AA66, SecurityLevel.PUBLIC, "");
        helper.assertTrue(network != null, "Network creation failed");
        var unlimited = new net.minecraft.nbt.CompoundTag();
        unlimited.putBoolean(DimensionalConstants.DISABLE_LIMIT, true);
        List<BlockPos> emitters = List.of(new BlockPos(1, 2, 1), new BlockPos(1, 2, 3), new BlockPos(1, 2, 5));
        var receiverPos = new BlockPos(5, 2, 3);
        var sinkPos = receiverPos.east();
        var sink = new SimpleEnergyHandler(Integer.MAX_VALUE);
        EMITTERS.put(helper.absolutePos(sinkPos), sink);
        helper.setBlock(sinkPos, Blocks.FURNACE);
        helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
        var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
        receiver.setOwnerUUID(player.getUUID());
        helper.assertTrue(receiver.connect(network), "Receiver did not link");
        receiver.applySettings(unlimited);
        List<TileDimensionalEmitter> devices = new java.util.ArrayList<>();
        for (BlockPos pos : emitters) {
            helper.setBlock(pos, mounted(RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST));
            var emitter = helper.getBlockEntity(pos, TileDimensionalEmitter.class);
            emitter.setOwnerUUID(player.getUUID());
            helper.assertTrue(emitter.connect(network), "Emitter did not link");
            emitter.applySettings(unlimited);
            devices.add(emitter);
        }
        // 3 machines push 2,000,000 FE each per tick: 6,000,000 FE/t, six times the ceiling
        Runnable push = () -> {
            for (BlockPos pos : emitters) {
                var port = level.getCapability(Capabilities.Energy.BLOCK, helper.absolutePos(pos), Direction.WEST);
                try (Transaction transaction = Transaction.openRoot()) {
                    port.insert(2_000_000, transaction);
                    transaction.commit();
                }
            }
        };
        long[] before = new long[1];
        // a new runnable each time: the helper keys its schedule by the runnable
        for (int tick = 5; tick <= 14; tick++) helper.runAfterDelay(tick, () -> push.run());
        helper.runAfterDelay(9, () -> before[0] = sink.getAmountAsLong());
        helper.runAfterDelay(14, () -> {
            long passed = sink.getAmountAsLong() - before[0];
            DimensionalFlux.LOGGER.info("STAGING sink={} receiverBuf={} emitters={} room={} limiter={} recvLimit={}", sink.getAmountAsLong(),
                    receiver.getTransferBuffer(), devices.stream().map(d -> d.getTransferBuffer()).toList(), network.getBufferRoom(),
                    network.getBufferLimiter(), receiver.getTransferHandler().getLimit());
            helper.assertTrue(passed > 5 * 3_000_000L, "Only " + passed + " FE passed in 5 ticks; demand above the ceiling was held back");
            // the consumer goes away while the machines keep pushing
            helper.setBlock(receiverPos, Blocks.AIR);
        });
        for (int tick = 15; tick <= 18; tick++) helper.runAfterDelay(tick, () -> push.run());
        helper.runAfterDelay(20, () -> {
            long held = 0;
            for (var emitter : devices) held += emitter.getTransferBuffer();
            helper.assertTrue(held <= 1_000_000L, "Emitters kept " + held + " FE, above the 1,000,000 FE ceiling");
            EMITTERS.remove(helper.absolutePos(sinkPos));
            helper.succeed();
        });
    }

    // ---- features approved on 2026-11-12 ----

    private static net.neoforged.neoforge.common.util.FakePlayer tester(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), name));
    }

    private static net.minecraft.server.level.ServerPlayer onlineTester(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), name);
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level, profile, cookie.clientInformation()) {};
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    /** The machine positions each running test registered, so it removes only its own. */
    private static final Map<GameTestHelper, List<BlockPos>> OWNED = new java.util.IdentityHashMap<>();

    private static void releaseMachines(GameTestHelper helper) {
        var owned = OWNED.remove(helper);
        if (owned != null) owned.forEach(EMITTERS::remove);
    }

    /** A machine block with an energy store at a test position. */
    private static SimpleEnergyHandler machine(GameTestHelper helper, BlockPos pos, int stored, int maxInsert, int maxExtract) {
        var handler = new SimpleEnergyHandler(Integer.MAX_VALUE, maxInsert, maxExtract, stored);
        EMITTERS.put(helper.absolutePos(pos), handler);
        OWNED.computeIfAbsent(helper, h -> new java.util.ArrayList<>()).add(helper.absolutePos(pos));
        helper.setBlock(pos, Blocks.FURNACE);
        return handler;
    }

    /** A connector on the machine on its {@code mount} side, linked to a network. */
    private static <T extends dimensionalflux.common.device.TileDimensionalDevice> T connector(
            GameTestHelper helper, BlockPos pos, net.minecraft.world.level.block.Block block, Direction mount,
            Class<T> type, net.minecraft.world.entity.player.Player owner, dimensionalflux.common.connection.DimensionalNetwork network) {
        helper.setBlock(pos, mounted(block, mount));
        T device = helper.getBlockEntity(pos, type);
        device.setOwnerUUID(owner.getUUID());
        helper.assertTrue(device.connect(network), "A device did not link");
        return device;
    }

    private static net.minecraft.nbt.CompoundTag setting(String key, Object value) {
        var tag = new net.minecraft.nbt.CompoundTag();
        if (value instanceof Boolean b) tag.putBoolean(key, b);
        else if (value instanceof Integer i) tag.putInt(key, i);
        else if (value instanceof Long l) tag.putLong(key, l);
        return tag;
    }

    /** A Receiver set to work only with a signal moves nothing until a redstone block powers it. */
    private static void redstoneMode(GameTestHelper helper) {
        var player = tester(helper, "PortRedstone");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Redstone", 0xAA3333, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 2), 1_000_000, 0, 1000);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        var sink = machine(helper, new BlockPos(6, 2, 2), 0, Integer.MAX_VALUE, 0);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        receiver.applySettings(setting(DimensionalConstants.REDSTONE, dimensionalflux.api.device.RedstoneMode.WITH_SIGNAL.ordinal()));
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(sink.getAmountAsLong() == 0, "The Receiver moved energy without a signal");
            helper.setBlock(new BlockPos(5, 3, 2), Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(sink.getAmountAsLong() > 0, "The powered Receiver moved no energy");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** With Share, two receivers of one priority split a short supply in proportion to their demand. */
    private static void shareByDemand(GameTestHelper helper) {
        var player = tester(helper, "PortShare");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Share", 0x3333AA, SecurityLevel.PUBLIC, "");
        network.setShareByDemand(true);
        machine(helper, new BlockPos(1, 2, 2), 1_000_000, 0, 200);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        var big = machine(helper, new BlockPos(6, 2, 1), 0, 300, 0);
        var small = machine(helper, new BlockPos(6, 2, 4), 0, 100, 0);
        connector(helper, new BlockPos(5, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, network);
        connector(helper, new BlockPos(5, 2, 4), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, network);
        long[] start = new long[2];
        helper.runAfterDelay(20, () -> {
            start[0] = big.getAmountAsLong();
            start[1] = small.getAmountAsLong();
        });
        helper.runAfterDelay(30, () -> {
            long a = big.getAmountAsLong() - start[0], b = small.getAmountAsLong() - start[1];
            helper.assertTrue(a == 1500 && b == 500, "Share split " + a + " / " + b + " instead of 1500 / 500");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** A network shared with a scoreboard team admits the team's players and no one else. */
    private static void scoreboardTeam(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = tester(helper, "PortTeamOwner");
        var mate = tester(helper, "PortTeamMate");
        var network = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Team", 0x888833, SecurityLevel.PRIVATE, "");
        var scoreboard = level.getServer().getScoreboard();
        String teamName = "df" + Integer.toHexString(helper.absolutePos(BlockPos.ZERO).hashCode());
        var team = scoreboard.addPlayerTeam(teamName);
        scoreboard.addPlayerToTeam(owner.getScoreboardName(), team);
        helper.assertTrue(network.getPlayerAccess(mate) == dimensionalflux.api.network.AccessLevel.BLOCKED,
                "A stranger reached a private network");
        helper.assertTrue(network.setScoreboardSharing(owner, true) == DimensionalConstants.RESPONSE_SUCCESS, "Sharing with the team failed");
        helper.assertTrue(network.getPlayerAccess(mate) == dimensionalflux.api.network.AccessLevel.BLOCKED,
                "A player outside the team reached the shared network");
        scoreboard.addPlayerToTeam(mate.getScoreboardName(), team);
        helper.assertTrue(network.getPlayerAccess(mate) == dimensionalflux.api.network.AccessLevel.USER,
                "A team mate did not get User access");
        level.getServer().services().nameToIdCache().add(new net.minecraft.server.players.NameAndId(mate.getGameProfile()));
        helper.assertTrue(network.allowsBackup(mate.getUUID()), "An offline team member could not use the network as a backup");
        var receiver = connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(),
                Direction.EAST, TileDimensionalReceiver.class, mate, network);
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(receiver.getNetwork() == network, "The team member's device was unlinked on recheck");
            scoreboard.removePlayerTeam(team);
            helper.assertTrue(network.getPlayerAccess(mate) == AccessLevel.BLOCKED && !network.allowsBackup(mate.getUUID()),
                    "A player kept access after the team was removed");
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(!receiver.getNetwork().isValid(), "The device stayed linked after the team was removed");
            helper.succeed();
        });
    }

    /**
     * A backup network covers what a Receiver's own network cannot, in the same tick: with 100 FE/t of its own and a
     * machine that takes 600 FE/t, the machine gets a steady 600 every tick and the Receiver shows Shared; with no
     * energy of its own for the switch delay it shows Backup only; once its own network covers the demand again the
     * backup stops by itself. The Receiver never leaves its own network.
     */
    private static void failover(GameTestHelper helper) {
        var player = tester(helper, "PortFailover");
        var data = DimensionalNetworkData.getInstance();
        var own = data.createNetwork(player, "Own", 0xAA8833, SecurityLevel.PUBLIC, "");
        var backup = data.createNetwork(player, "Backup", 0x3388AA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 4), 10_000_000, 0, 100);
        var ownEmitter = connector(helper, new BlockPos(2, 2, 4), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, own);
        var backupSource = machine(helper, new BlockPos(1, 2, 1), 10_000_000, 0, 1000);
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, backup);
        var sink = machine(helper, new BlockPos(6, 2, 2), 0, 600, 0);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, own);
        receiver.applySettings(setting(DimensionalConstants.BACKUP_NETWORK, backup.getNetworkID()));
        long start = helper.getTick();
        long[] last = {-1};
        List<Long> shared = new java.util.ArrayList<>(), alone = new java.util.ArrayList<>();
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start, now = sink.getAmountAsLong();
            if (last[0] >= 0 && tick > 40 && tick <= 80) shared.add(now - last[0]);
            if (last[0] >= 0 && tick > 250 && tick <= 270) alone.add(now - last[0]);
            last[0] = now;
        });
        helper.runAfterDelay(85, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION backup shared: {} state={}", shared, receiver.getBackupState());
            helper.assertTrue(shared.stream().allMatch(v -> v == 600), "The backup did not complete the demand every tick: " + shared);
            helper.assertTrue(receiver.getNetwork() == own, "The Receiver left its own network");
            helper.assertTrue(receiver.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_SHARED,
                    "The Receiver does not show Shared while both networks feed it");
            // the own network stops giving anything
            ownEmitter.getTransferHandler().setLimit(0);
        });
        helper.runAfterDelay(275, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION backup alone: {} state={}", alone, receiver.getBackupState());
            helper.assertTrue(alone.stream().allMatch(v -> v == 600), "The backup alone did not feed the machine: " + alone);
            helper.assertTrue(receiver.getNetwork() == own, "The Receiver left its own network");
            helper.assertTrue(receiver.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_ONLY,
                    "The Receiver does not show Backup only after its own network gave nothing");
            // the own network covers the demand again
            machine(helper, new BlockPos(1, 2, 6), 10_000_000, 0, 1000);
            connector(helper, new BlockPos(2, 2, 6), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, own);
        });
        long[] backupStored = new long[1];
        helper.runAfterDelay(320, () -> backupStored[0] = backupSource.getAmountAsLong());
        helper.runAfterDelay(360, () -> {
            helper.assertTrue(receiver.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_IDLE,
                    "The Receiver still shows its backup after its own network covered the demand");
            helper.assertTrue(backupSource.getAmountAsLong() == backupStored[0], "The backup kept giving while it was not needed");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A Tesla Broadcaster whose own network gives 100 FE/t takes the rest from its backup network in the same tick,
     * so two machines that take 300 FE/t each get a steady 600 FE/t in all, within the broadcaster limit. The backup
     * source only pushes energy, which the backup network stages for the broadcaster.
     */
    private static void teslaBackup(GameTestHelper helper) {
        var player = tester(helper, "PortTeslaBackup");
        var data = DimensionalNetworkData.getInstance();
        var own = data.createNetwork(player, "Tesla own", 0xAA8833, SecurityLevel.PUBLIC, "");
        var backup = data.createNetwork(player, "Tesla backup", 0x33AA55, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 1, 1), 10_000_000, 0, 100);
        connector(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, own);
        // the backup source only pushes, so the backup network must stage energy for the broadcaster
        helper.setBlock(new BlockPos(1, 1, 3), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        connector(helper, new BlockPos(2, 1, 3), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, backup);
        var a = machine(helper, new BlockPos(4, 1, 6), 0, 1_000, 0);
        var b = machine(helper, new BlockPos(8, 1, 6), 0, 1_000, 0);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(new BlockPos(6, 1, 6), lower);
        helper.setBlock(new BlockPos(6, 2, 6), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(new BlockPos(6, 1, 6), dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(player.getUUID());
        tesla.getTransferHandler().setLimit(10_000);
        var cap = new net.minecraft.nbt.CompoundTag();
        cap.putLong(DimensionalConstants.LIMIT, 300);
        cap.putBoolean(DimensionalConstants.DISABLE_LIMIT, false);
        tesla.editMachine(helper.absolutePos(new BlockPos(4, 1, 6)), cap);
        tesla.editMachine(helper.absolutePos(new BlockPos(8, 1, 6)), cap);
        helper.assertTrue(tesla.connect(own), "Broadcaster did not link");
        tesla.applySettings(setting(DimensionalConstants.BACKUP_NETWORK, backup.getNetworkID()));
        long start = helper.getTick();
        long[] last = {-1};
        List<Long> totals = new java.util.ArrayList<>();
        long[] previous = {-1, -1};
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start, now = a.getAmountAsLong() + b.getAmountAsLong();
            if (last[0] >= 0 && tick > 40 && tick <= 80) {
                totals.add(now - last[0]);
                helper.assertTrue(a.getAmountAsLong() - previous[0] == 300 && b.getAmountAsLong() - previous[1] == 300,
                        "A machine's limit was not respected across the primary and backup passes");
            }
            previous[0] = a.getAmountAsLong();
            previous[1] = b.getAmountAsLong();
            last[0] = now;
        });
        helper.runAfterDelay(85, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION tesla backup: {} state={}", totals, tesla.getBackupState());
            helper.assertTrue(totals.stream().allMatch(v -> v == 600), "The backup did not complete the Tesla demand every tick: " + totals);
            helper.assertTrue(tesla.getNetwork() == own, "The broadcaster left its own network");
            helper.assertTrue(tesla.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_SHARED,
                    "The broadcaster does not show Shared");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    private static dimensionalflux.common.device.TileTeslaBroadcaster broadcaster(GameTestHelper helper, BlockPos pos,
            net.minecraft.world.entity.player.Player owner, dimensionalflux.common.connection.DimensionalNetwork network) {
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(pos, lower);
        helper.setBlock(pos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(pos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.getUUID());
        tesla.getTransferHandler().setLimit(Long.MAX_VALUE / 4);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        return tesla;
    }

    private static boolean previewShowsReceiver(dimensionalflux.common.device.TileTeslaBroadcaster tesla, BlockPos machine) {
        return tesla.snapshotMachines(false).stream()
                .anyMatch(m -> tesla.getBlockPos().offset(m.offset()).equals(machine) && m.receiver());
    }

    /**
     * A machine with a linked Receiver on it gets nothing from a Tesla Broadcaster of another network or of the same
     * one, also while that Receiver has nothing to give or is stopped by redstone. A Receiver without a network does
     * not count, and a machine whose Receiver is removed is fed by the broadcaster again.
     */
    private static void receiverLock(GameTestHelper helper) {
        var player = tester(helper, "PortReceiverLock");
        var data = DimensionalNetworkData.getInstance();
        var empty = data.createNetwork(player, "Lock empty", 0xAA8833, SecurityLevel.PUBLIC, "");
        var area = data.createNetwork(player, "Lock area", 0x33AA55, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        connector(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, area);
        BlockPos locked = new BlockPos(4, 1, 6), stopped = new BlockPos(6, 1, 8), free = new BlockPos(8, 1, 6), unlinked = new BlockPos(6, 1, 4);
        var sLocked = machine(helper, locked, 0, 500, 0);
        var sStopped = machine(helper, stopped, 0, 500, 0);
        var sFree = machine(helper, free, 0, 500, 0);
        var sUnlinked = machine(helper, unlinked, 0, 500, 0);
        connector(helper, new BlockPos(3, 1, 6), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, empty);
        connector(helper, new BlockPos(5, 1, 8), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, area)
                .applySettings(setting(DimensionalConstants.REDSTONE, dimensionalflux.api.device.RedstoneMode.WITH_SIGNAL.ordinal()));
        helper.setBlock(new BlockPos(5, 1, 4), mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
        var tesla = broadcaster(helper, new BlockPos(6, 1, 6), player, area);
        helper.assertTrue(tesla.getLockMarks().isEmpty(), "Machines are marked while the area is hidden");
        var show = new net.minecraft.nbt.CompoundTag();
        show.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.SHOW_AREA, true);
        tesla.applySettings(show);
        helper.runAfterDelay(60, () -> {
            var marks = new java.util.HashSet<>(tesla.getLockMarks());
            helper.assertTrue(marks.equals(java.util.Set.of(mark(helper, locked, dimensionalflux.common.device.LockMark.Kind.RECEIVER),
                            mark(helper, stopped, dimensionalflux.common.device.LockMark.Kind.RECEIVER))),
                    "The area in the world marks the wrong machines: " + marks);
            var off = new net.minecraft.nbt.CompoundTag();
            off.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.TARGET_ENABLED, false);
            tesla.editMachine(helper.absolutePos(unlinked), off);
            var shared = new net.minecraft.nbt.CompoundTag();
            shared.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.TARGET_WITH_RECEIVER, true);
            tesla.editMachine(helper.absolutePos(stopped), shared);
            helper.assertTrue(sFree.getAmountAsLong() > 0, "The machine without a Receiver got no energy");
            helper.assertTrue(sUnlinked.getAmountAsLong() > 0, "A Receiver without a network kept the broadcaster away");
            helper.assertTrue(sLocked.getAmountAsLong() == 0, "The broadcaster fed a machine with a Receiver of another network: " + sLocked.getAmountAsLong());
            helper.assertTrue(sStopped.getAmountAsLong() == 0, "The broadcaster fed a machine whose Receiver is stopped: " + sStopped.getAmountAsLong());
            helper.assertTrue(previewShowsReceiver(tesla, helper.absolutePos(locked)) && previewShowsReceiver(tesla, helper.absolutePos(stopped))
                    && !previewShowsReceiver(tesla, helper.absolutePos(free)) && !previewShowsReceiver(tesla, helper.absolutePos(unlinked)),
                    "The machine list marks the wrong machines as fed by a Receiver");
            var listed = tesla.attachedMachines().stream().map(dimensionalflux.common.connection.AttachedMachine::pos).toList();
            helper.assertTrue(listed.contains(helper.absolutePos(free)) && !listed.contains(helper.absolutePos(locked)),
                    "The connections list shows a machine left to its Receiver as powered: " + listed);
            helper.setBlock(new BlockPos(3, 1, 6), Blocks.AIR);
        });
        helper.runAfterDelay(63, () -> {
            var marks = new java.util.HashSet<>(tesla.getLockMarks());
            helper.assertTrue(marks.equals(java.util.Set.of(mark(helper, unlinked, dimensionalflux.common.device.LockMark.Kind.OFF),
                            mark(helper, stopped, dimensionalflux.common.device.LockMark.Kind.SHARED))),
                    "The marks did not follow the machine switched off, the shared one and the removed Receiver: " + marks);
            helper.assertTrue(sLocked.getAmountAsLong() > 0, "The broadcaster did not take the machine over once its Receiver was gone");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A machine with an input limit per tick, whose Receiver fills that limit every tick, still belongs to the area of
     * the broadcaster, with its yellow mark: between the delivery and its own tick it accepts nothing.
     */
    private static void receiverFullInput(GameTestHelper helper) {
        var player = tester(helper, "PortReceiverFullInput");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Full input", 0xAA8833, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        connector(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        BlockPos at = new BlockPos(4, 1, 6);
        machine(helper, at, 0, 0, 0);
        long[] tickStart = new long[1];
        var limited = new SimpleEnergyHandler(Integer.MAX_VALUE, Integer.MAX_VALUE, 0) {
            @Override
            public int insert(int amount, net.neoforged.neoforge.transfer.transaction.TransactionContext transaction) {
                int room = (int) Math.max(0, tickStart[0] + 500 - getAmountAsLong());
                return room == 0 ? 0 : super.insert(Math.min(amount, room), transaction);
            }
        };
        EMITTERS.put(helper.absolutePos(at), limited);
        // the machine's own tick: its input opens again after the block entities of the world ticked
        helper.onEachTick(() -> tickStart[0] = limited.getAmountAsLong());
        connector(helper, new BlockPos(3, 1, 6), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, network);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(limited.getAmountAsLong() >= 2500, "The Receiver does not fill the input: " + limited.getAmountAsLong());
            var tesla = broadcaster(helper, new BlockPos(6, 1, 6), player, network);
            var show = new net.minecraft.nbt.CompoundTag();
            show.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.SHOW_AREA, true);
            tesla.applySettings(show);
            helper.runAfterDelay(45, () -> {
                var targets = ((dimensionalflux.common.device.TeslaBroadcasterHandler) tesla.getTransferHandler()).getTargets();
                helper.assertTrue(targets.stream().anyMatch(t -> t.entity().getBlockPos().equals(helper.absolutePos(at))),
                        "A machine whose Receiver fills its input is missing from the area");
                helper.assertTrue(tesla.getLockMarks().equals(List.of(mark(helper, at, dimensionalflux.common.device.LockMark.Kind.RECEIVER))),
                        "A machine whose Receiver fills its input has no mark: " + tesla.getLockMarks());
                releaseMachines(helper);
                helper.succeed();
            });
        });
    }

    private static dimensionalflux.common.device.LockMark mark(GameTestHelper helper, BlockPos machine, dimensionalflux.common.device.LockMark.Kind kind) {
        BlockPos pos = helper.absolutePos(machine);
        return new dimensionalflux.common.device.LockMark(pos, pos, kind);
    }

    /**
     * With "Use the Tesla too" on, the Receiver delivers first and the broadcaster completes the rest. Each machine
     * uses 600 FE every tick. The first Receiver's network gives 100 FE/t, the second has plenty and the third gives
     * nothing; a fourth machine has a 200 FE/t limit of its own on the broadcaster. The broadcaster's own network gives
     * 700 FE/t, so its backup network covers what is left.
     */
    private static void receiverShared(GameTestHelper helper) {
        var player = tester(helper, "PortReceiverShared");
        var data = DimensionalNetworkData.getInstance();
        var little = data.createNetwork(player, "Shared little", 0xAA8833, SecurityLevel.PUBLIC, "");
        var plenty = data.createNetwork(player, "Shared plenty", 0x3388AA, SecurityLevel.PUBLIC, "");
        var nothing = data.createNetwork(player, "Shared nothing", 0x888888, SecurityLevel.PUBLIC, "");
        var own = data.createNetwork(player, "Shared own", 0x33AA55, SecurityLevel.PUBLIC, "");
        var backup = data.createNetwork(player, "Shared backup", 0xAA3355, SecurityLevel.PUBLIC, "");
        var emitter = RegistryBlocks.DIMENSIONAL_EMITTER.get();
        var receiver = RegistryBlocks.DIMENSIONAL_RECEIVER.get();
        machine(helper, new BlockPos(1, 1, 1), 10_000_000, 0, 100);
        connector(helper, new BlockPos(2, 1, 1), emitter, Direction.WEST, TileDimensionalEmitter.class, player, little);
        helper.setBlock(new BlockPos(1, 1, 3), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        connector(helper, new BlockPos(2, 1, 3), emitter, Direction.WEST, TileDimensionalEmitter.class, player, plenty);
        machine(helper, new BlockPos(1, 1, 8), 10_000_000, 0, 700);
        connector(helper, new BlockPos(2, 1, 8), emitter, Direction.WEST, TileDimensionalEmitter.class, player, own);
        helper.setBlock(new BlockPos(1, 3, 8), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        connector(helper, new BlockPos(2, 3, 8), emitter, Direction.WEST, TileDimensionalEmitter.class, player, backup);
        BlockPos[] at = {new BlockPos(5, 1, 6), new BlockPos(6, 1, 4), new BlockPos(8, 1, 6), new BlockPos(6, 1, 8)};
        dimensionalflux.common.connection.DimensionalNetwork[] nets = {little, plenty, nothing, nothing};
        SimpleEnergyHandler[] sinks = new SimpleEnergyHandler[at.length];
        TileDimensionalReceiver[] receivers = new TileDimensionalReceiver[at.length];
        for (int i = 0; i < at.length; i++) {
            sinks[i] = new SimpleEnergyHandler(600, 600, 0);
            machine(helper, at[i], 0, 0, 0);
            EMITTERS.put(helper.absolutePos(at[i]), sinks[i]);
            // on top of each machine
            receivers[i] = connector(helper, at[i].above(), receiver, Direction.DOWN, TileDimensionalReceiver.class, player, nets[i]);
        }
        var tesla = broadcaster(helper, new BlockPos(6, 1, 6), player, own);
        tesla.applySettings(setting(DimensionalConstants.BACKUP_NETWORK, backup.getNetworkID()));
        for (BlockPos pos : at) {
            helper.assertTrue(tesla.editMachine(helper.absolutePos(pos),
                    setting(dimensionalflux.common.device.TileTeslaBroadcaster.TARGET_WITH_RECEIVER, true)), "The broadcaster refused the switch");
        }
        var cap = setting(DimensionalConstants.LIMIT, 200L);
        cap.putBoolean(DimensionalConstants.DISABLE_LIMIT, false);
        tesla.editMachine(helper.absolutePos(at[3]), cap);
        helper.assertTrue(tesla.isUsedWithReceiver(helper.absolutePos(at[3])), "Another edit cleared the switch");
        long start = helper.getTick();
        List<String> wrong = new java.util.ArrayList<>();
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start;
            long[] got = new long[at.length], fromReceiver = new long[at.length];
            for (int i = 0; i < at.length; i++) {
                got[i] = sinks[i].getAmountAsLong();
                fromReceiver[i] = -receivers[i].getTransferChange();
                sinks[i].set(0);
            }
            if (tick <= 60 || tick > 80) return;
            String seen = java.util.Arrays.toString(got) + " receivers " + java.util.Arrays.toString(fromReceiver)
                    + " tesla " + -tesla.getTransferChange();
            if (!seen.equals("[600, 600, 600, 200] receivers [100, 600, 0, 0] tesla 1300")) wrong.add(seen);
        });
        helper.runAfterDelay(85, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION receiver shared: {} unexpected ticks {}", wrong.size(), wrong);
            helper.assertTrue(wrong.isEmpty(), "The Receiver did not go first or the broadcaster did not complete the rest: " + wrong);
            helper.assertTrue(tesla.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_SHARED,
                    "The broadcaster does not show that its backup helps: " + tesla.getBackupState());
            var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
            tesla.saveWithoutMetadata(output);
            var copy = new dimensionalflux.common.device.TileTeslaBroadcaster(tesla.getBlockPos(), tesla.getBlockState());
            copy.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
            helper.assertTrue(copy.isUsedWithReceiver(helper.absolutePos(at[0])), "The switch is not saved");
            // switched off again: the machine goes back to its Receiver alone
            tesla.editMachine(helper.absolutePos(at[2]), setting(dimensionalflux.common.device.TileTeslaBroadcaster.TARGET_WITH_RECEIVER, false));
        });
        helper.runAfterDelay(90, () -> {
            helper.assertTrue(sinks[2].getAmountAsLong() == 0, "The broadcaster kept feeding the machine after the switch was turned off");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** Only the primary can charge items, after it covers the Tesla's machines by itself. */
    private static void teslaWirelessBackup(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = tester(helper, "PortTeslaWireless");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Wireless", 0xAA8833, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, RegistryBlocks.TESLA_BROADCASTER.get());
        var tesla = helper.getBlockEntity(pos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(player.getUUID());
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        tesla.setWirelessLimit(200);
        var hotbar = dimensionalflux.api.network.WirelessType.HOT_BAR;
        tesla.setWirelessMode(dimensionalflux.api.network.WirelessType.fromSelection(1 << hotbar.ordinal()));
        player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BLAZE_ROD));
        player.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        var handler = tesla.getTransferHandler();
        var machinePos = new BlockPos(4, 1, 3);
        var sink = machine(helper, machinePos, 0, 100, 0);
        var target = dimensionalflux.common.device.TeslaBroadcasterHandler.Target.of(
                level.getBlockEntity(helper.absolutePos(machinePos)), Direction.WEST);
        handler.setTargets(List.of(target));
        level.players().add(player);
        try {
            long initial = WIRELESS_BATTERY.getAmountAsLong();
            handler.onCycleStart();
            handler.addToBuffer(70);
            handler.onCycleEnd();
            helper.assertTrue(handler.backupDemand(230) == 30 && handler.deliverFromBackup(30) == 30
                            && sink.getAmountAsLong() == 100 && WIRELESS_BATTERY.getAmountAsLong() == initial,
                    "Partial backup did not cover only the machine deficit");

            handler.onCycleStart();
            handler.onCycleEnd();
            helper.assertTrue(handler.backupDemand(300) == 100 && handler.deliverFromBackup(100) == 100
                            && sink.getAmountAsLong() == 200 && WIRELESS_BATTERY.getAmountAsLong() == initial,
                    "Backup-only operation did not cover only the machines");

            handler.onCycleStart();
            handler.addToBuffer(300);
            handler.onCycleEnd();
            helper.assertTrue(handler.backupDemand(300) == 0 && sink.getAmountAsLong() == 300
                            && WIRELESS_BATTERY.getAmountAsLong() - initial == 200,
                    "Inventory did not resume once the primary could cover the machines");

            handler.setTargets(List.of());
            handler.onCycleStart();
            handler.onCycleEnd();
            helper.assertTrue(handler.backupDemand(200) == 0 && handler.deliverFromBackup(200) == 0,
                    "An inventory-only request drew backup energy");
            handler.onCycleStart();
            handler.onCycleEnd();
            helper.assertTrue(handler.getHeldForDemand() == 200 && WIRELESS_BATTERY.getAmountAsLong() - initial == 200,
                    "Unused backup energy charged items in a later tick");

            var output = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                    ProblemReporter.DISCARDING, level.registryAccess());
            handler.save(output);
            handler.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
            handler.setTargets(List.of(target));
            handler.onCycleStart();
            handler.addToBuffer(70);
            handler.onCycleEnd();
            helper.assertTrue(handler.getHeldForDemand() == 170 && sink.getAmountAsLong() == 400
                            && WIRELESS_BATTERY.getAmountAsLong() - initial == 200,
                    "Reloaded backup energy was not preserved for machines only");

            handler.onCycleStart();
            handler.addToBuffer(300);
            player.setPos(player.position().add(32, 0, 0));
            handler.onCycleEnd();
            helper.assertTrue(WIRELESS_BATTERY.getAmountAsLong() - initial == 200,
                    "A cached player outside the Tesla area still received energy");
        } finally {
            level.players().remove(player);
            releaseMachines(helper);
        }
        helper.succeed();
    }

    private static void sharedInventory(GameTestHelper helper) {
        var owner = tester(helper, "SharedOwner");
        var dudu = onlineTester(helper, "Dudu");
        var thiago = onlineTester(helper, "Thiago");
        var friend = onlineTester(helper, "Marquinhos");
        var server = helper.getLevel().getServer();
        var scoreboard = server.getScoreboard();
        var team = scoreboard.addPlayerTeam("inventory-test");
        var network = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Shared inventory", 0xCC8833, SecurityLevel.PRIVATE, "");
        try {
            linkController(helper, new BlockPos(1, 2, 1), owner, network);
            for (var player : List.of(owner, dudu, thiago)) scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
            helper.assertTrue(network.setScoreboardSharing(owner, true) == DimensionalConstants.RESPONSE_SUCCESS, "Team sharing failed");
            int mode = dimensionalflux.api.network.WirelessType.fromSelection(
                    1 << dimensionalflux.api.network.WirelessType.HOT_BAR.ordinal());
            network.setControllerWirelessLimit(4000);
            helper.assertTrue(network.controllerInventoryLimit(dudu) == 0 && network.canPlayerAccess(dudu),
                    "Team access enabled inventory charging before opt-in");
            network.setControllerWirelessMode(dimensionalflux.api.network.WirelessType.withSharing(mode, true));
            helper.assertTrue(network.controllerInventoryLimit(dudu) == 4000 && network.controllerInventoryLimit(thiago) == 4000,
                    "The default was not inherited by each teammate");
            helper.assertTrue(network.editInventoryLimit(dudu, friend.getUUID(), 400) == DimensionalConstants.RESPONSE_NO_ADMIN,
                    "A teammate could grant inventory charging");
            helper.assertTrue(network.editInventoryLimit(owner, friend.getUUID(), 400) == DimensionalConstants.RESPONSE_SUCCESS
                            && !network.canPlayerAccess(friend) && !network.isExplicitlyBlocked(friend.getUUID()),
                    "An inventory-only grant changed the friend's network access");
            var stored = network.getMemberByUUID(friend.getUUID());
            var listed = net.minecraft.world.level.storage.TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
            listed.store("member", dimensionalflux.api.network.NetworkMember.CODEC, stored);
            var read = TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), listed.buildResult())
                    .read("member", dimensionalflux.api.network.NetworkMember.CODEC).orElseThrow();
            helper.assertTrue(read.isListedOnly() && read.getInventoryLimit() == 400, "The inventory-only grant lost its role or limit on save");

            for (var player : List.of(dudu, thiago)) player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BLAZE_ROD));
            friend.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.FIRE_CHARGE));
            var targets = new dimensionalflux.common.util.WirelessCharging.Targets();
            var stats = network.getStatistics();
            var players = List.of(dudu, thiago, friend);
            for (int tick = 1; tick <= 20; tick++) {
                stats.startProfiling();
                long actual = targets.charge(tick, players, network::controllerInventoryLimit,
                        mode, 20_000, false, stats::recordInventoryConsumption);
                helper.assertTrue(actual == 8300, "Expected 4,000 per teammate and 300 actually accepted by the friend's item");
                stats.stopProfiling();
            }
            var ranking = stats.ranking(false, 0);
            helper.assertTrue(ranking.size() == 3 && ranking.stream().anyMatch(entry -> entry.custom().equals("Marquinhos")
                    && entry.player().orElseThrow().equals(friend.getUUID()) && entry.rate() == 300),
                    "The ranking did not record the friend by UUID and energy actually received");
            helper.assertTrue(network.editInventoryLimit(owner, thiago.getUUID(), 0) == DimensionalConstants.RESPONSE_SUCCESS
                            && network.canPlayerAccess(thiago), "Blocking inventory also blocked devices");
            helper.assertTrue(network.editInventoryLimit(owner, dudu.getUUID(), Long.MAX_VALUE) == DimensionalConstants.RESPONSE_SUCCESS
                            && network.controllerInventoryLimit(dudu) == Long.MAX_VALUE, "Individual unlimited did not override the team");
            helper.assertTrue(network.changeMembership(owner, dudu.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                            == DimensionalConstants.RESPONSE_SUCCESS && !network.canPlayerAccess(dudu)
                            && !network.allowsBackup(dudu.getUUID()), "The team member bypassed the network block");
            long afterBlock = targets.charge(21, players, network::controllerInventoryLimit, mode, 20_000, false,
                    (player, accepted) -> {});
            helper.assertTrue(afterBlock == 300, "A blocked cached teammate kept receiving energy");
            helper.assertTrue(network.changeMembership(owner, dudu.getUUID(), DimensionalConstants.MEMBERSHIP_UNBLOCK)
                            == DimensionalConstants.RESPONSE_SUCCESS && network.controllerInventoryLimit(dudu) == Long.MAX_VALUE,
                    "Unblocking lost the separate individual charging limit");
            network.setScoreboardSharing(owner, false);
            helper.assertTrue(!dimensionalflux.api.network.WirelessType.isSharing(network.getControllerWirelessMode())
                    && network.controllerInventoryLimit(friend) == 400, "Removing the team changed an individual grant or kept team charging on");
        } finally {
            scoreboard.removePlayerTeam(team);
            for (var player : List.of(dudu, thiago, friend)) server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** Links a Dimensional Controller, which unlocks Admin roles, blocks, ownership transfer and inventory rules. */
    private static dimensionalflux.common.device.TileDimensionalDevice linkController(GameTestHelper helper, BlockPos pos,
            net.minecraft.world.entity.player.Player owner, dimensionalflux.common.connection.DimensionalNetwork network) {
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        var controller = helper.getBlockEntity(pos, dimensionalflux.common.device.TileDimensionalDevice.class);
        controller.setOwnerUUID(owner.getUUID());
        helper.assertTrue(controller.connect(network), "The Controller could not link");
        return controller;
    }

    /**
     * Player Access rules: without a Controller only plain access can change; the owner alone promotes, demotes and
     * transfers ownership; an Admin manages Users but not other Admins; a block outranks team access, freezes every
     * other change and, once lifted, gives back the saved role; the member list tells which players the team admits.
     */
    private static void playerAccess(GameTestHelper helper) {
        var owner = tester(helper, "AccessOwner");
        var admin = onlineTester(helper, "AccessAdmin");
        var user = onlineTester(helper, "AccessUser");
        var mate = onlineTester(helper, "AccessMate");
        var server = helper.getLevel().getServer();
        var scoreboard = server.getScoreboard();
        var team = scoreboard.addPlayerTeam("access-test");
        var network = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Player access", 0x5577CC, SecurityLevel.PRIVATE, "");
        try {
            // without a Controller: plain access only
            helper.assertTrue(!network.hasController(), "A new network reported a Controller");
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_SET_USER)
                    == DimensionalConstants.RESPONSE_SUCCESS, "Allow access needed a Controller");
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_NO_CONTROLLER, "Promotion worked without a Controller");
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_NO_CONTROLLER, "A block worked without a Controller");
            helper.assertTrue(network.editInventoryLimit(owner, user.getUUID(), 500)
                    == DimensionalConstants.RESPONSE_NO_CONTROLLER, "An inventory rule was saved without a Controller");
            var controller = linkController(helper, new BlockPos(1, 2, 1), owner, network);
            helper.assertTrue(network.hasController(), "The linked Controller was not seen");

            // roles: only the owner promotes
            helper.assertTrue(network.changeMembership(owner, admin.getUUID(), DimensionalConstants.MEMBERSHIP_SET_USER)
                    == DimensionalConstants.RESPONSE_SUCCESS, "Owner could not allow access");
            helper.assertTrue(network.changeMembership(user, admin.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_NO_ADMIN, "A User changed a role");
            helper.assertTrue(network.changeMembership(owner, admin.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(admin) == AccessLevel.ADMIN,
                    "Owner could not promote");
            helper.assertTrue(network.changeMembership(admin, user.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_NO_OWNER, "An Admin promoted a User");
            helper.assertTrue(network.changeMembership(admin, mate.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_NO_OWNER, "An Admin promoted a player without access");

            // an Admin manages Users, never another Admin or the owner
            var second = onlineTester(helper, "AccessSecondAdmin");
            network.changeMembership(owner, second.getUUID(), DimensionalConstants.MEMBERSHIP_SET_USER);
            network.changeMembership(owner, second.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN);
            for (byte action : new byte[]{DimensionalConstants.MEMBERSHIP_BLOCK, DimensionalConstants.MEMBERSHIP_SET_USER,
                    DimensionalConstants.MEMBERSHIP_CANCEL_MEMBERSHIP}) {
                helper.assertTrue(network.changeMembership(admin, second.getUUID(), action) == DimensionalConstants.RESPONSE_NO_OWNER,
                        "An Admin changed another Admin with action " + action);
            }
            helper.assertTrue(network.editInventoryLimit(admin, second.getUUID(), 100) == DimensionalConstants.RESPONSE_NO_OWNER,
                    "An Admin changed another Admin's inventory charging");
            helper.assertTrue(network.changeMembership(admin, owner.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_INVALID_USER, "An Admin blocked the owner");
            helper.assertTrue(network.changeMembership(admin, user.getUUID(), DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP)
                    == DimensionalConstants.RESPONSE_NO_OWNER, "An Admin transferred ownership");
            helper.assertTrue(network.editInventoryLimit(admin, user.getUUID(), 700) == DimensionalConstants.RESPONSE_SUCCESS
                    && network.controllerInventoryLimit(user) == 700, "An Admin could not set a User's inventory charging");

            // the block outranks team access, freezes other changes and keeps the saved role
            helper.assertTrue(network.changeMembership(admin, user.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS && !network.canPlayerAccess(user)
                    && network.controllerInventoryLimit(user) == 0, "An Admin could not block a User");
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_INVALID_USER, "A blocked player was promoted");
            helper.assertTrue(network.editInventoryLimit(owner, user.getUUID(), 100) == DimensionalConstants.RESPONSE_INVALID_USER,
                    "A blocked player's inventory charging changed");
            helper.assertTrue(network.changeMembership(admin, user.getUUID(), DimensionalConstants.MEMBERSHIP_UNBLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(user) == AccessLevel.USER
                    && network.controllerInventoryLimit(user) == 700, "Unblocking did not give back the role and the rule");

            for (var player : List.of(owner, mate)) scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
            helper.assertTrue(network.setScoreboardSharing(user, true) == DimensionalConstants.RESPONSE_NO_ADMIN,
                    "A User changed team sharing");
            helper.assertTrue(network.setScoreboardSharing(admin, true) == DimensionalConstants.RESPONSE_SUCCESS
                    && "access-test".equals(network.getScoreboardTeam()), "An Admin could not share with the owner's team");
            helper.assertTrue(network.membersView().stream().anyMatch(m -> m.getPlayerUUID().equals(mate.getUUID()) && m.hasTeamAccess())
                    && network.membersView().stream().noneMatch(m -> m.getPlayerUUID().equals(user.getUUID()) && m.hasTeamAccess()),
                    "The member list did not mark team access");
            helper.assertTrue(network.changeMembership(owner, mate.getUUID(), DimensionalConstants.MEMBERSHIP_SET_ADMIN)
                    == DimensionalConstants.RESPONSE_SUCCESS, "A team member could not be promoted");
            helper.assertTrue(network.changeMembership(owner, mate.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(mate) == AccessLevel.BLOCKED,
                    "The team member bypassed the block");
            var saved = net.minecraft.world.level.storage.TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
            saved.store("member", dimensionalflux.api.network.NetworkMember.CODEC, network.getMemberByUUID(mate.getUUID()));
            var read = TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), saved.buildResult())
                    .read("member", dimensionalflux.api.network.NetworkMember.CODEC).orElseThrow();
            helper.assertTrue(read.isBlocked() && read.hasRole() && read.getRole() == AccessLevel.ADMIN,
                    "The block or the saved role was lost on save");
            helper.assertTrue(network.changeMembership(owner, mate.getUUID(), DimensionalConstants.MEMBERSHIP_UNBLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(mate) == AccessLevel.ADMIN,
                    "Unblocking did not give back the Admin role");

            // a block can be lifted after the last Controller is gone
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS, "Owner could not block a User");
            controller.disconnect();
            helper.assertTrue(!network.hasController(), "The unlinked Controller was still counted");
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_UNBLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(user) == AccessLevel.USER,
                    "A block could not be lifted without a Controller");
            helper.assertTrue(network.changeMembership(owner, admin.getUUID(), DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP)
                    == DimensionalConstants.RESPONSE_NO_CONTROLLER, "Ownership moved without a Controller");
            controller = linkController(helper, new BlockPos(1, 2, 1), owner, network);

            // ownership: owner only, with a Controller; the old owner becomes a User
            helper.assertTrue(network.changeMembership(owner, admin.getUUID(), DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getOwnerUUID().equals(admin.getUUID())
                    && network.getPlayerAccess(owner) == AccessLevel.USER, "Ownership did not move to the Admin");
        } finally {
            scoreboard.removePlayerTeam(team);
            for (var player : server.getPlayerList().getPlayers().stream()
                    .filter(p -> p.getGameProfile().name().startsWith("Access")).toList()) {
                server.getPlayerList().remove(player);
            }
        }
        helper.succeed();
    }

    /**
     * Every player charged by a Controller gets the slot groups the network owner chose in the Controller's Wireless
     * tab; a per-player rule only sets the FE/t. A plain User cannot change those groups: the server answers
     * RESPONSE_NO_PERMISSION and keeps the mode.
     */
    private static void memberChargingSlots(GameTestHelper helper) {
        var owner = tester(helper, "SlotsOwner");
        var user = onlineTester(helper, "SlotsUser");
        var server = helper.getLevel().getServer();
        var network = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Member slots", 0x44AA77, SecurityLevel.PRIVATE, "");
        int handsOnly = dimensionalflux.api.network.WirelessType.fromSelection(
                1 << dimensionalflux.api.network.WirelessType.MAIN_HAND.ordinal());
        int handsAndArmor = dimensionalflux.api.network.WirelessType.fromSelection(
                (1 << dimensionalflux.api.network.WirelessType.MAIN_HAND.ordinal())
                        | (1 << dimensionalflux.api.network.WirelessType.ARMOR.ordinal()));
        try {
            var controller = linkController(helper, new BlockPos(1, 2, 1), owner, network);
            helper.assertTrue(network.changeMembership(owner, user.getUUID(), DimensionalConstants.MEMBERSHIP_SET_USER)
                    == DimensionalConstants.RESPONSE_SUCCESS && network.getPlayerAccess(user) == AccessLevel.USER,
                    "The member was not a plain User");
            helper.assertTrue(network.editInventoryLimit(owner, user.getUUID(), 1000) == DimensionalConstants.RESPONSE_SUCCESS
                    && network.controllerInventoryLimit(user) == 1000, "The member's 1,000 FE/t rule was not saved");
            network.setControllerWirelessMode(handsOnly);

            user.getInventory().setSelectedSlot(0);
            user.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BREEZE_ROD));
            user.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            long hand0 = HAND_CELL.getAmountAsLong(), armor0 = ARMOR_CELL.getAmountAsLong();
            var targets = new dimensionalflux.common.util.WirelessCharging.Targets();
            var players = List.of(user);
            long sent = targets.charge(1, players, network::controllerInventoryLimit, network.getControllerWirelessMode(),
                    20_000, false, (player, accepted) -> {});
            long handGain = HAND_CELL.getAmountAsLong() - hand0, armorGain = ARMOR_CELL.getAmountAsLong() - armor0;
            helper.assertTrue(handGain > 0 && armorGain == 0 && sent == handGain && sent <= 1000,
                    "Hands only: expected the main hand to charge and the armor not, got hand " + handGain + ", armor " + armorGain);

            // a User asks the Controller to add the armor: refused, mode unchanged
            int token = 77;
            user.containerMenu = new dimensionalflux.common.connection.DimensionalMenu(token, user.getInventory(), controller);
            var channel = (io.netty.channel.embedded.EmbeddedChannel) user.connection.getConnection().channel();
            while (channel.readOutbound() != null) {
                // drop what was sent before the request
            }
            var context = (net.neoforged.neoforge.network.handling.IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(
                    DimensionalFluxGameTests.class.getClassLoader(),
                    new Class<?>[]{net.neoforged.neoforge.network.handling.IPayloadContext.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "player" -> user;
                        case "toString" -> "test context";
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
            try {
                var handle = Class.forName("dimensionalflux.network.ServerPayloads").getDeclaredMethod("onWirelessMode",
                        dimensionalflux.network.c2s.WirelessModeRequest.class, net.neoforged.neoforge.network.handling.IPayloadContext.class);
                handle.setAccessible(true);
                handle.invoke(null, new dimensionalflux.network.c2s.WirelessModeRequest(token, handsAndArmor, network.getNetworkID(), 5000), context);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Could not call the wireless request handler", e);
            }
            Integer code = null;
            for (Object sentPacket; (sentPacket = channel.readOutbound()) != null; ) {
                if (sentPacket instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof dimensionalflux.network.s2c.ResponsePayload response
                        && response.token() == token) {
                    code = response.code();
                }
            }
            helper.assertTrue(code != null && code == DimensionalConstants.RESPONSE_NO_PERMISSION,
                    "A User's wireless request was not answered with RESPONSE_NO_PERMISSION: " + code);
            helper.assertTrue(network.getControllerWirelessMode() == handsOnly,
                    "A User changed the Controller's wireless mode");

            // the owner adds the armor: now the member's helmet charges too
            network.setControllerWirelessMode(handsAndArmor);
            long hand1 = HAND_CELL.getAmountAsLong(), armor1 = ARMOR_CELL.getAmountAsLong();
            for (int tick = 2; tick <= 3; tick++) {
                targets.charge(tick, players, network::controllerInventoryLimit, network.getControllerWirelessMode(),
                        20_000, false, (player, accepted) -> {});
            }
            helper.assertTrue(HAND_CELL.getAmountAsLong() == HAND_CELL.getCapacityAsLong()
                    && ARMOR_CELL.getAmountAsLong() > armor1,
                    "Hands and armor: the armor did not charge (hand " + (HAND_CELL.getAmountAsLong() - hand1)
                            + ", armor " + (ARMOR_CELL.getAmountAsLong() - armor1) + ")");
            helper.assertTrue(ARMOR_CELL.getAmountAsLong() - armor1 + HAND_CELL.getAmountAsLong() - hand1 <= 2000,
                    "The member got more than the 1,000 FE/t rule per tick");

            // the owner unticks every slot group: nobody is charged, but the per-player rule stays saved
            network.setControllerWirelessMode(dimensionalflux.api.network.WirelessType.fromSelection(0));
            long armor2 = ARMOR_CELL.getAmountAsLong();
            long none = 0;
            for (int tick = 4; tick <= 5; tick++) {
                none += targets.charge(tick, players, network::controllerInventoryLimit, network.getControllerWirelessMode(),
                        20_000, false, (player, accepted) -> {});
            }
            helper.assertTrue(none == 0 && ARMOR_CELL.getAmountAsLong() == armor2,
                    "A member was charged while the owner had no slot group ticked: " + none);
            helper.assertTrue(network.controllerInventoryLimit(user) == 1000,
                    "Unticking every slot group lost the member's 1,000 FE/t rule");

            // ticked again: charging resumes with the same per-player limit
            network.setControllerWirelessMode(handsAndArmor);
            long resumed = targets.charge(6, players, network::controllerInventoryLimit, network.getControllerWirelessMode(),
                    20_000, false, (player, accepted) -> {});
            helper.assertTrue(resumed == 1000 && ARMOR_CELL.getAmountAsLong() - armor2 == 1000,
                    "Charging did not resume at the saved 1,000 FE/t after the slots were ticked again: " + resumed);
            user.containerMenu = user.inventoryMenu;
        } finally {
            server.getPlayerList().remove(user);
        }
        helper.succeed();
    }

    private static void teslaVisitors(GameTestHelper helper) {
        var owner = tester(helper, "TeslaOwner");
        var visitor = onlineTester(helper, "TeslaVisitor");
        var level = helper.getLevel();
        var pos = new BlockPos(3, 1, 3);
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Tesla visitors", 0x339988, SecurityLevel.PRIVATE, "");
        helper.setBlock(pos, RegistryBlocks.TESLA_BROADCASTER.get());
        var tesla = helper.getBlockEntity(pos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.getUUID());
        helper.assertTrue(tesla.connect(network), "Tesla could not link");
        tesla.setWirelessLimit(200);
        int mode = dimensionalflux.api.network.WirelessType.fromSelection(
                1 << dimensionalflux.api.network.WirelessType.HOT_BAR.ordinal());
        tesla.setWirelessMode(mode);
        visitor.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        visitor.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.BLAZE_ROD));
        var handler = tesla.getTransferHandler();
        try {
            handler.onCycleStart();
            helper.assertTrue(handler.getCycleDemand() == 0, "Tesla visitor charging was on by default");
            tesla.setWirelessMode(dimensionalflux.api.network.WirelessType.withSharing(mode, true));
            handler.onCycleStart();
            helper.assertTrue(handler.getCycleDemand() == 200 && !network.canPlayerAccess(visitor),
                    "A private Tesla did not offer visitor charging independently of a network role");
            handler.addToBuffer(80);
            handler.onCycleEnd();
            helper.assertTrue(handler.backupDemand(120) == 0, "A visitor's inventory made the Tesla request backup energy");
            for (int i = 0; i < 20; i++) {
                network.getStatistics().startProfiling();
                network.getStatistics().stopProfiling();
            }
            var primaryEntry = network.getStatistics().ranking(false, 0).getFirst();
            helper.assertTrue(primaryEntry.rate() == 4 && primaryEntry.player().orElseThrow().equals(visitor.getUUID()),
                    "The primary did not record the energy accepted by the visitor's items");
            helper.assertTrue(network.changeMembership(owner, visitor.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_NO_CONTROLLER, "A block worked without a Controller on the network");
            linkController(helper, new BlockPos(1, 1, 1), owner, network);
            helper.assertTrue(network.changeMembership(owner, visitor.getUUID(), DimensionalConstants.MEMBERSHIP_BLOCK)
                    == DimensionalConstants.RESPONSE_SUCCESS, "Owner could not block the visitor");
            handler.onCycleStart();
            helper.assertTrue(handler.getCycleDemand() == 0, "An explicitly blocked visitor kept charging");
        } finally {
            level.getServer().getPlayerList().remove(visitor);
        }
        helper.succeed();
    }

    /**
     * An assembled Bigger Reactors Rework battery is one machine for a Tesla Broadcaster, like the Dimensional Flux
     * Miner: its two input ports become a single target, the battery is listed under its own name with the terminal
     * as its icon, and the area preview receives every block of it. A Receiver on one port keeps the broadcaster off the
     * whole battery until it is removed. Switching it off stops every port.
     * Registered only when Bigger Reactors Rework is present.
     */
    private static void teslaBatteryGroup(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = tester(helper, "PortBatteryGroup");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Battery group", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network,
                new ServerPlayerRef(player.getUUID()), 0, Long.MAX_VALUE / 4);
        java.util.function.Function<String, net.minecraft.world.level.block.Block> brr = name ->
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("biggerreactorsrework", name));
        for (int x = 3; x <= 5; x++) for (int y = 1; y <= 3; y++) for (int z = 2; z <= 4; z++)
            helper.setBlock(new BlockPos(x, y, z), brr.apply(x == 4 && y == 2 && z == 3 ? "battery_cell" : "battery_casing"));
        helper.setBlock(new BlockPos(3, 2, 3), brr.apply("battery_terminal"));
        // two input ports, both inside the area
        helper.setBlock(new BlockPos(4, 2, 4), brr.apply("battery_energy_port"));
        helper.setBlock(new BlockPos(4, 2, 2), brr.apply("battery_energy_port"));
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(new BlockPos(6, 1, 6), lower);
        helper.setBlock(new BlockPos(6, 2, 6), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(new BlockPos(6, 1, 6), dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(player.getUUID());
        tesla.getTransferHandler().setLimit(Long.MAX_VALUE / 4);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        var handler = (dimensionalflux.common.device.TeslaBroadcasterHandler) tesla.getTransferHandler();
        TileDimensionalReceiver[] receiverOnPort = {connector(helper, new BlockPos(4, 2, 5), RegistryBlocks.DIMENSIONAL_RECEIVER.get(),
                Direction.NORTH, TileDimensionalReceiver.class, player, network)};
        long[] given = new long[2];
        long start = helper.getTick();
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start;
            if (tick > 50 && tick <= 60) given[0] += -tesla.getTransferChange();
            if (tick > 75 && tick <= 95) given[1] += -tesla.getTransferChange();
        });
        helper.runAfterDelay(45, () -> {
            var targets = handler.getTargets();
            helper.assertTrue(targets.size() == 1, "The battery is not one machine of the broadcaster: " + targets.size() + " targets");
            var machines = tesla.snapshotMachines(false);
            // this test's battery: the machine listed at one of its ports (a neighboring test may have its own)
            var ports = List.of(helper.absolutePos(new BlockPos(4, 2, 4)), helper.absolutePos(new BlockPos(4, 2, 2)));
            var battery = machines.stream().filter(m -> ports.contains(tesla.getBlockPos().offset(m.offset()))).toList();
            helper.assertTrue(battery.size() == 1, "The battery is not listed once in the preview: " + battery.size());
            helper.assertTrue(battery.getFirst().parts().size() == 27, "The preview did not get the whole battery: "
                    + battery.getFirst().parts().size() + " blocks");
            var state = net.minecraft.world.level.block.Block.stateById(battery.getFirst().stateId());
            helper.assertTrue(dimensionalflux.common.integration.MultiblockCompat.nameKey(state)
                    .equals(dimensionalflux.common.integration.BatteryCompat.BATTERY_NAME), "The battery is not listed under its own name: " + state);
            // a Receiver on one of its ports lists the battery too, not the port
            var attached = receiverOnPort[0].attachedMachines();
            helper.assertTrue(attached.size() == 1 && attached.getFirst().nameKey().equals(dimensionalflux.common.integration.BatteryCompat.BATTERY_NAME),
                    "A Receiver on a battery port does not list the battery: " + attached);
            // that Receiver keeps the broadcaster off the whole battery, also through its other port
            helper.assertTrue(battery.getFirst().receiver() && handler.getPoweredTargets().isEmpty() && tesla.getTransferChange() == 0,
                    "The broadcaster feeds a battery with a Receiver on one of its ports: " + tesla.getTransferChange());
            helper.setBlock(new BlockPos(4, 2, 5), Blocks.AIR);
        });
        helper.runAfterDelay(62, () -> {
            helper.assertTrue(given[0] > 0, "The battery got no energy while it was on");
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putLong(dimensionalflux.common.device.TileTeslaBroadcaster.TOGGLE_TARGET,
                    handler.getTargets().getFirst().entity().getBlockPos().asLong());
            tesla.applySettings(tag);
        });
        helper.runAfterDelay(100, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION tesla battery group: on={} off={}", given[0], given[1]);
            helper.assertTrue(given[1] == 0, "A switched-off battery still got energy through another port: " + given[1]);
            helper.succeed();
        });
    }

    /**
     * A formed Dimensional Flux Miner switched off in Machines in area gets no energy from a Tesla Broadcaster through
     * any of its blocks: its terminal and ports share one energy store, and the switch applies to the whole machine.
     * Registered only when Dimensional Flux Miner is present; the miner is built through its public classes by
     * reflection, without a compile dependency.
     */
    private static void teslaMinerOff(GameTestHelper helper) {
        var player = tester(helper, "PortMinerOff");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Miner off", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(0, 1, 0), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(1, 1, 0), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network,
                new ServerPlayerRef(player.getUUID()), 0, Long.MAX_VALUE / 4);
        BlockPos terminal = new BlockPos(4, 1, 5);
        Object controller;
        try {
            Class<?> structure = Class.forName("dimensionalfluxminer.miner.MinerStructure");
            Object layout = structure.getMethod("layout", BlockPos.class, Direction.class).invoke(null, helper.absolutePos(terminal), Direction.SOUTH);
            var blockFor = structure.getMethod("blockFor", Class.forName("dimensionalfluxminer.miner.MinerLayout$Part"));
            for (Object member : (List<?>) layout.getClass().getMethod("members").invoke(layout)) {
                BlockPos pos = (BlockPos) member.getClass().getMethod("pos").invoke(member);
                Object slot = member.getClass().getMethod("slot").invoke(member);
                Object part = slot.getClass().getMethod("part").invoke(slot);
                if (((Enum<?>) part).name().equals("MINER_TERMINAL")) continue;
                helper.getLevel().setBlockAndUpdate(pos, ((net.minecraft.world.level.block.Block) blockFor.invoke(null, part)).defaultBlockState());
            }
            var terminalBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(
                    Identifier.fromNamespaceAndPath("dimensionalfluxminer", "miner_terminal"));
            helper.setBlock(terminal, terminalBlock.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            controller = helper.getLevel().getBlockEntity(helper.absolutePos(terminal));
            controller.getClass().getMethod("tryForm").invoke(controller);
            helper.assertTrue(Boolean.TRUE.equals(controller.getClass().getMethod("formed").invoke(controller)), "The miner did not form");
            controller.getClass().getMethod("setRate", int.class).invoke(controller, 1);
            // a running miner wants energy: room for ten operations, as its own tests do
            Object buffer = controller.getClass().getMethod("energyBuffer").invoke(controller);
            long limit = (long) controller.getClass().getMethod("powerLimit").invoke(controller);
            buffer.getClass().getMethod("setTarget", long.class).invoke(buffer, Math.max(1_000_000L, limit * 10));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(9, 1, 2);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(player.getUUID());
        tesla.getTransferHandler().setLimit(Long.MAX_VALUE / 4);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        // the miner spends what it gets: its store is emptied every tick, so it keeps asking
        Object minerBuffer;
        try {
            minerBuffer = controller.getClass().getMethod("energyBuffer").invoke(controller);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        var drain = minerBuffer;
        long[] given = new long[2];
        long start = helper.getTick();
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start;
            if (tick > 20 && tick <= 40) given[0] += -tesla.getTransferChange();
            if (tick > 55 && tick <= 90) given[1] += -tesla.getTransferChange();
            try {
                drain.getClass().getMethod("setStored", long.class).invoke(drain, 0L);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        helper.runAfterDelay(42, () -> {
            var handler = (dimensionalflux.common.device.TeslaBroadcasterHandler) tesla.getTransferHandler();
            var miner = handler.getTargets().stream()
                    .filter(t -> dimensionalflux.common.integration.MinerCompat.groupKey(t.entity()) != null).toList();
            helper.assertTrue(miner.size() == 1, "The miner is not one machine of the broadcaster: " + miner.size());
            helper.assertTrue(given[0] > 0, "The broadcaster gave the miner nothing while it was on");
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putLong(dimensionalflux.common.device.TileTeslaBroadcaster.TOGGLE_TARGET, miner.getFirst().entity().getBlockPos().asLong());
            tesla.applySettings(tag);
        });
        helper.runAfterDelay(95, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION tesla miner off: on={} off={}", given[0], given[1]);
            helper.assertTrue(given[1] == 0, "The broadcaster still powered the switched-off miner: " + given[1] + " FE");
            helper.succeed();
        });
    }

    /**
     * A device cannot draw on a backup network its owner may not use: a backup set on a Receiver whose owner has no
     * access to that private network, as a forged request could, gives nothing and is cleared, and edits through the
     * Connections list never set a backup.
     */
    private static void backupAccess(GameTestHelper helper) {
        var thief = tester(helper, "PortBackupThief");
        var victim = tester(helper, "PortBackupVictim");
        var data = DimensionalNetworkData.getInstance();
        var own = data.createNetwork(thief, "Thief own", 0xAA8833, SecurityLevel.PUBLIC, "");
        var guarded = data.createNetwork(victim, "Guarded", 0x33AA55, SecurityLevel.PRIVATE, "");
        var victimSource = machine(helper, new BlockPos(1, 2, 1), 10_000_000, 0, 1000);
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, victim, guarded);
        var sink = machine(helper, new BlockPos(6, 2, 2), 0, 600, 0);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, thief, own);
        long before = victimSource.getAmountAsLong();
        receiver.applySettings(setting(DimensionalConstants.BACKUP_NETWORK, guarded.getNetworkID()));
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(sink.getAmountAsLong() == 0, "The Receiver drew from a private backup: " + sink.getAmountAsLong());
            helper.assertTrue(victimSource.getAmountAsLong() == before, "The guarded network lost energy");
            helper.assertTrue(receiver.getBackupNetworkID() == DimensionalConstants.INVALID_NETWORK_ID,
                    "A backup the owner may not use was kept");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A neighbor that pulls 4,000 FE every tick from a Receiver whose own network gives only 1,000 FE/t gets the rest
     * from the backup network: once its pull demand has climbed it takes the full 4,000 FE every tick.
     */
    private static void backupPull(GameTestHelper helper) {
        var player = tester(helper, "PortBackupPull");
        var data = DimensionalNetworkData.getInstance();
        var own = data.createNetwork(player, "Pull own", 0xAA8833, SecurityLevel.PUBLIC, "");
        var backup = data.createNetwork(player, "Pull backup", 0x33AA55, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 4), 100_000_000, 0, 1_000);
        connector(helper, new BlockPos(2, 2, 4), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, own);
        machine(helper, new BlockPos(1, 2, 1), 100_000_000, 0, 1_000_000);
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, backup);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, own);
        receiver.applySettings(setting(DimensionalConstants.BACKUP_NETWORK, backup.getNetworkID()));
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(5, 2, 2));
        List<Long> pulls = new java.util.ArrayList<>();
        long start = helper.getTick();
        helper.onEachTick(() -> {
            long tick = helper.getTick() - start;
            if (tick < 4) return;
            long moved = MachineEnergy.extract(level.getCapability(Capabilities.Energy.BLOCK, at, Direction.EAST), 4_000, false);
            if (tick > 40 && tick <= 70) pulls.add(moved);
        });
        helper.runAfterDelay(75, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION backup pull: {} state={}", pulls, receiver.getBackupState());
            helper.assertTrue(pulls.stream().allMatch(v -> v == 4_000), "The puller did not get backup energy every tick: " + pulls);
            helper.assertTrue(receiver.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_SHARED,
                    "The Receiver does not show Shared while the backup feeds its puller");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * The Name field on the Home screen of a Receiver mounted on a machine renames the machine, not the Receiver: the
     * connections list shows the new machine name and the Receiver keeps its own name.
     */
    private static void homeMachineName(GameTestHelper helper) {
        var player = tester(helper, "PortHomeName");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Names", 0x6444BA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(6, 2, 2), 0, 1000, 0);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        receiver.applySettings(setting(DimensionalConstants.CUSTOM_NAME, "Old"));
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString(dimensionalflux.common.device.TileDimensionalDevice.MACHINE_NAME_KEY, " Forno ");
        tag.putString(DimensionalConstants.CUSTOM_NAME, "");
        receiver.applySettings(tag);
        var machines = receiver.attachedMachines();
        helper.assertTrue(machines.size() == 1 && machines.getFirst().customName().equals("Forno"),
                "The machine was not renamed from Home: " + machines);
        helper.assertTrue(receiver.getCustomName().isEmpty(), "The Receiver did not keep its own name");
        releaseMachines(helper);
        helper.succeed();
    }

    /**
     * A neighbor pulls from a Receiver through its base only: the first pull starts the demand, later pulls get
     * what they ask for every tick, other faces and queries without a side get nothing, and once the pulls stop the
     * Receiver keeps at most one tick of energy.
     */
    private static void receiverPull(GameTestHelper helper) {
        var player = tester(helper, "PortPull");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Pull", 0x33AA88, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 2), 10_000_000, 0, 100_000);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(5, 2, 2));
        long[] pulled = new long[2];
        for (int tick = 5; tick <= 40; tick++) {
            int t = tick;
            helper.runAfterDelay(tick, () -> {
                var base = level.getCapability(Capabilities.Energy.BLOCK, at, Direction.EAST);
                helper.assertTrue(base != null, "The Receiver base exposes no energy");
                helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, at, Direction.WEST) == null,
                        "A face other than the base exposes energy");
                helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, at, Direction.UP) == null,
                        "The top exposes energy");
                helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, at, null) == null,
                        "A query without a side got energy");
                helper.assertTrue(MachineEnergy.insert(base, 1000, false) == 0, "The Receiver accepted energy");
                long got = MachineEnergy.extract(base, 500, false);
                if (t >= 20) {
                    helper.assertTrue(got == 500, "A steady pull got " + got + " instead of 500 FE");
                    pulled[1] += got;
                }
                pulled[0] += got;
            });
        }
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(pulled[1] == 500L * 21, "Steady pulls got " + pulled[1] + " FE");
            helper.assertTrue(receiver.getTransferBuffer() <= 500,
                    "The Receiver kept " + receiver.getTransferBuffer() + " FE after the pulls stopped");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A puller that asks for everything it could ever move (as Logistics Network nodes do) but whose destination
     * takes 3,000,000 FE a tick, on a Receiver that ignores its limit: the Receiver settles above the 1,000,000 FE
     * ceiling at what is really taken, and the source gives only that, so no energy is pulled out and thrown away.
     */
    private static void greedyPull(GameTestHelper helper) {
        var player = tester(helper, "PortGreedy");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Greedy", 0xAA33AA, SecurityLevel.PUBLIC, "");
        var source = machine(helper, new BlockPos(1, 2, 2), Integer.MAX_VALUE, 0, Integer.MAX_VALUE);
        var emitter = connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, network);
        emitter.applySettings(setting(DimensionalConstants.DISABLE_LIMIT, true));
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        receiver.applySettings(setting(DimensionalConstants.DISABLE_LIMIT, true));
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(5, 2, 2));
        long[] pulled = new long[1];
        for (int tick = 4; tick <= 100; tick++) {
            int t = tick;
            helper.runAfterDelay(tick, () -> {
                var base = level.getCapability(Capabilities.Energy.BLOCK, at, Direction.EAST);
                MachineEnergy.extract(base, Integer.MAX_VALUE, true);
                long moved = MachineEnergy.extract(base, 3_000_000, false);
                pulled[0] += moved;
                if (t >= 60) {
                    helper.assertTrue(moved == 3_000_000, "A steady greedy pull got " + moved + " FE on tick " + t);
                    helper.assertTrue(emitter.getTransferBuffer() <= 1_000_000,
                            "The Emitter holds " + emitter.getTransferBuffer() + " FE");
                }
            });
        }
        helper.runAfterDelay(101, () -> {
            long given = Integer.MAX_VALUE - source.getAmountAsLong();
            long inFlight = given - pulled[0];
            helper.assertTrue(inFlight <= 12_000_000, "The source gave " + inFlight + " FE more than was pulled");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A puller that comes only every other tick, on a network with a battery, still finds its full amount each time:
     * the energy a Receiver holds for its pullers is not moved into the battery as an idle reserve.
     */
    private static void steadyPull(GameTestHelper helper) {
        var player = tester(helper, "PortSteady");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Steady", 0x33AAAA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 2), 100_000_000, 0, 1_000_000);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        helper.setBlock(new BlockPos(1, 2, 4), RegistryBlocks.DIMENSIONAL_BATTERY.get());
        var battery = helper.getBlockEntity(new BlockPos(1, 2, 4), TileDimensionalBattery.class);
        battery.setOwnerUUID(player.getUUID());
        helper.assertTrue(battery.connect(network), "The battery did not link");
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, network);
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(5, 2, 2));
        long[] got = new long[2];
        for (int tick = 4; tick <= 80; tick += 2) {
            int t = tick;
            helper.runAfterDelay(tick, () -> {
                long moved = MachineEnergy.extract(level.getCapability(Capabilities.Energy.BLOCK, at, Direction.EAST), 400_000, false);
                if (t >= 30) {
                    got[0] += moved;
                    got[1]++;
                    helper.assertTrue(moved == 400_000, "A pull every other tick got " + moved + " FE on tick " + t);
                }
            });
        }
        helper.runAfterDelay(82, () -> {
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * Batteries of one priority work as one battery: three empty ones charged with 30,000 FE/t take 10,000 FE/t
     * each, and three full ones limited to 70,000 FE/t feed a 210,000 FE/t machine together, 70,000 FE/t each.
     */
    private static void batteryPool(GameTestHelper helper) {
        var player = tester(helper, "PortPool");
        var data = DimensionalNetworkData.getInstance();
        var draining = data.createNetwork(player, "PoolOut", 0x33AA33, SecurityLevel.PUBLIC, "");
        var charging = data.createNetwork(player, "PoolIn", 0xAA33AA, SecurityLevel.PUBLIC, "");
        var full = new TileDimensionalBattery[3];
        var empty = new TileDimensionalBattery[3];
        for (int i = 0; i < 3; i++) {
            full[i] = pooledBattery(helper, new BlockPos(1 + i, 2, 1), player, draining);
            full[i].fillUp();
            full[i].applySettings(setting(DimensionalConstants.LIMIT, 70_000L));
            empty[i] = pooledBattery(helper, new BlockPos(4 + i, 2, 4), player, charging);
        }
        var sink = machine(helper, new BlockPos(6, 2, 1), 0, 210_000, 0);
        var receiver = connector(helper, new BlockPos(5, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, draining);
        receiver.applySettings(setting(DimensionalConstants.DISABLE_LIMIT, true));
        machine(helper, new BlockPos(1, 2, 4), 100_000_000, 0, 30_000);
        connector(helper, new BlockPos(2, 2, 4), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, charging);
        long[] start = new long[1];
        helper.runAfterDelay(30, () -> start[0] = sink.getAmountAsLong());
        helper.runAfterDelay(40, () -> {
            for (int i = 0; i < 3; i++) {
                helper.assertTrue(full[i].getTransferChange() == -70_000,
                        "Pooled battery " + i + " gave " + -full[i].getTransferChange() + " FE/t instead of 70,000");
                helper.assertTrue(empty[i].getTransferChange() == 10_000,
                        "Pooled battery " + i + " took " + empty[i].getTransferChange() + " FE/t instead of 10,000");
                helper.assertTrue(full[i].getTransferBuffer() == full[0].getTransferBuffer()
                        && empty[i].getTransferBuffer() == empty[0].getTransferBuffer(), "Pooled battery levels drifted apart");
            }
            long fed = sink.getAmountAsLong() - start[0];
            helper.assertTrue(fed == 2_100_000, "The pool fed " + fed + " FE in 10 ticks instead of 2,100,000");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A puller that takes energy only every third tick, as a Logistics Network node backing off does, asking for
     * 10,000 FE each time: the pull demand reaches it within a few pulls (growing up to four times what was taken),
     * and the transfer the screens show is the one-second average, about -3,333 FE/t, instead of 0 or -10,000.
     */
    private static void spacedPull(GameTestHelper helper) {
        var player = tester(helper, "PortSpaced");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Spaced", 0x3388AA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 2), 100_000_000, 0, 100_000);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        var receiver = connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        var level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(5, 2, 2));
        long start = helper.getTick();
        long[] firstFull = {-1};
        long[] firstPull = {-1};
        long[] shown = {Long.MAX_VALUE, Long.MIN_VALUE};
        helper.onEachTick(() -> {
            long t = helper.getTick() - start;
            if (t % 3 == 0) {
                long got = MachineEnergy.extract(level.getCapability(Capabilities.Energy.BLOCK, at, Direction.EAST), 10_000, false);
                if (got > 0 && firstPull[0] < 0) firstPull[0] = t;
                if (got >= 10_000 && firstFull[0] < 0) firstFull[0] = t;
            }
            if (t >= 50 && t < 80) {
                long display = receiver.getTransferHandler().getDisplayChange();
                shown[0] = Math.min(shown[0], display);
                shown[1] = Math.max(shown[1], display);
            }
        });
        helper.runAfterDelay(82, () -> {
            releaseMachines(helper);
            DimensionalFlux.LOGGER.info("VALIDATION spaced pull: first pull {} full {} shown {}..{}", firstPull[0], firstFull[0], shown[0], shown[1]);
            helper.assertTrue(firstPull[0] >= 0 && firstFull[0] >= 0 && firstFull[0] - firstPull[0] <= 9,
                    "Full rate came " + (firstFull[0] - firstPull[0]) + " ticks after the first pull, expected at most 9");
            helper.assertTrue(shown[0] >= -3_700 && shown[1] <= -3_000,
                    "The shown transfer moved between " + shown[0] + " and " + shown[1] + " instead of about -3,333 FE/t");
            helper.succeed();
        });
    }

    /**
     * The wrench picks a device up with its network and settings: refused for a player who may not edit the network,
     * both halves of a Tesla Broadcaster from its upper half, and the Configurator switches into wrench mode.
     */
    private static void wrenchPickup(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = tester(helper, "PortWrenchOwner");
        var stranger = tester(helper, "PortWrenchStranger");
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Wrench", 0xAA8833, SecurityLevel.PRIVATE, "");
        var receiver = connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, owner, network);
        receiver.applySettings(setting(DimensionalConstants.PRIORITY, 42));
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.assertTrue(!dimensionalflux.common.item.WrenchPickup.pickUp((net.minecraft.server.level.ServerPlayer) stranger, level, at),
                "A player outside the network picked the Receiver up");
        helper.assertTrue(level.getBlockEntity(at) instanceof TileDimensionalReceiver, "A refused pickup removed the Receiver");
        helper.assertTrue(dimensionalflux.common.item.WrenchPickup.pickUp((net.minecraft.server.level.ServerPlayer) owner, level, at),
                "The owner could not pick the Receiver up");
        helper.assertTrue(level.getBlockState(at).isAir(), "The picked-up Receiver is still in the world");
        ItemStack item = ItemStack.EMPTY;
        for (int i = 0; i < owner.getInventory().getContainerSize(); i++) {
            if (owner.getInventory().getItem(i).is(RegistryBlocks.DIMENSIONAL_RECEIVER.get().asItem())) item = owner.getInventory().getItem(i);
        }
        var config = item.get(dimensionalflux.api.DimensionalDataComponents.DIMENSIONAL_CONFIG);
        helper.assertTrue(config != null && config.networkId() == network.getNetworkID() && config.priority().orElse(0) == 42,
                "The picked-up Receiver lost its network or priority: " + config);
        // a Tesla Broadcaster, taken by its upper half
        BlockPos tesla = new BlockPos(4, 2, 4);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(tesla, lower);
        helper.setBlock(tesla.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        helper.getBlockEntity(tesla, dimensionalflux.common.device.TileTeslaBroadcaster.class).setOwnerUUID(owner.getUUID());
        helper.assertTrue(dimensionalflux.common.item.WrenchPickup.pickUp((net.minecraft.server.level.ServerPlayer) owner, level,
                helper.absolutePos(tesla.above())), "The Tesla Broadcaster could not be picked up by its upper half");
        helper.assertTrue(level.getBlockState(helper.absolutePos(tesla)).isAir() && level.getBlockState(helper.absolutePos(tesla.above())).isAir(),
                "A half of the Tesla Broadcaster stayed in the world");
        helper.assertTrue(owner.getInventory().countItem(RegistryBlocks.TESLA_BROADCASTER.get().asItem()) == 1,
                "The Tesla Broadcaster did not reach the inventory once");
        for (int slot = 0; slot < 36; slot++) {
            owner.getInventory().setItem(slot, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        }
        owner.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        var full = connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, owner, network);
        full.applySettings(setting(DimensionalConstants.PRIORITY, 42));
        var rules = level.getGameRules();
        var blockDrops = net.minecraft.world.level.gamerules.GameRules.BLOCK_DROPS;
        boolean oldDrops = rules.get(blockDrops);
        rules.set(blockDrops, false, level.getServer());
        try {
            helper.assertTrue(dimensionalflux.common.item.WrenchPickup.pickUp(owner, level, at) && level.getBlockState(at).isAir(),
                    "The wrench did not pick up the block with a full inventory");
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(owner.blockPosition()).inflate(1),
                    entity -> entity.getItem().is(RegistryBlocks.DIMENSIONAL_RECEIVER.get().asItem()));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
                            && drops.getFirst().position().equals(owner.position()),
                    "The wrench did not drop exactly one device at the player's feet");
            var droppedConfig = drops.getFirst().getItem().get(DimensionalDataComponents.DIMENSIONAL_CONFIG);
            helper.assertTrue(droppedConfig != null && droppedConfig.networkId() == network.getNetworkID()
                            && droppedConfig.priority().orElse(0) == 42,
                    "The dropped device lost its network or priority");
            drops.getFirst().discard();
        } finally {
            rules.set(blockDrops, oldDrops, level.getServer());
        }
        // the Configurator switches to wrench mode and back
        var wand = new ItemStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get());
        dimensionalflux.common.item.ItemDimensionalConfigurator.toggleMode((net.minecraft.server.level.ServerPlayer) owner, wand);
        helper.assertTrue(dimensionalflux.common.item.ItemDimensionalConfigurator.isWrench(wand), "The Configurator did not enter wrench mode");
        dimensionalflux.common.item.ItemDimensionalConfigurator.toggleMode((net.minecraft.server.level.ServerPlayer) owner, wand);
        helper.assertTrue(!dimensionalflux.common.item.ItemDimensionalConfigurator.isWrench(wand), "The Configurator did not leave wrench mode");
        helper.succeed();
    }

    /**
     * With the online rule of chunk loading, a network whose owner and members are all offline may not hold chunks,
     * while the Load Chunk switch of its device keeps its value; without the rule it may. Network membership counts
     * the owner and listed members, not anyone a public network lets in.
     */
    private static void chunkOnlineRule(GameTestHelper helper) {
        var player = tester(helper, "PortChunkRule");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "ChunkRule", 0x55AA55, SecurityLevel.PUBLIC, "");
        var device = connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        var server = helper.getLevel().getServer();
        var before = dimensionalflux.DimensionalConfig.overrides();
        try {
            helper.assertTrue(network.hasMember(player), "The owner is not a member of the network");
            helper.assertTrue(!network.hasMember(tester(helper, "PortStranger")), "A stranger counts as a member of a public network");
            helper.assertTrue(dimensionalflux.common.level.DimensionalChunkLoading.mayLoad(server, network),
                    "Without the online rule a network may not hold its chunks");
            var rule = new java.util.HashMap<String, Object>(before);
            rule.put("general.chunkLoadingOnlyOnline", true);
            dimensionalflux.DimensionalConfig.setOverrides(rule);
            device.applySettings(setting(DimensionalConstants.FORCED_LOADING, true));
            helper.assertTrue(device.isForcedLoading(), "The Load Chunk switch lost its value under the online rule");
            // the switch is saved with the block and with the network's copy of an unloaded device, so released
            // chunks load again after a restart
            helper.assertTrue(device.saveWithoutMetadata(helper.getLevel().registryAccess()).getBooleanOr("forced_loading", false),
                    "The Load Chunk switch is not saved with the device");
            var saved = dimensionalflux.common.connection.DeviceSnapshot.CODEC.encodeStart(
                    net.minecraft.nbt.NbtOps.INSTANCE, device.snapshot().unloaded()).getOrThrow();
            helper.assertTrue(dimensionalflux.common.connection.DeviceSnapshot.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved)
                    .getOrThrow().forcedLoading(), "The network forgets the Load Chunk switch of an unloaded device");
            helper.assertTrue(!dimensionalflux.common.level.DimensionalChunkLoading.mayLoad(server, network),
                    "A network with nobody online may hold its chunks under the online rule");
            dimensionalflux.common.level.DimensionalChunkLoading.refresh(server);
            device.applySettings(setting(DimensionalConstants.FORCED_LOADING, false));
        } finally {
            dimensionalflux.DimensionalConfig.setOverrides(before);
        }
        helper.succeed();
    }

    /**
     * Priority holds across dimensions and with a battery on the network: an Emitter in the Nether limited to
     * 500 FE/t feeds a priority 700 Receiver in the Overworld, while a priority 0 Receiver in the Nether and a
     * priority -10 battery in the Overworld get nothing; raising the Nether Receiver to 900 moves the supply to it.
     */
    private static void crossDimensionPriority(GameTestHelper helper) {
        var player = tester(helper, "PortDimensions");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Dimensions", 0x3377AA, SecurityLevel.PUBLIC, "");
        var nether = helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        helper.assertTrue(nether != null, "The test server has no Nether");
        // a spot of the Nether near its center, held loaded the way a device with Load Chunk holds its chunk
        BlockPos base = new BlockPos(2_000, 64, 2_000);
        BlockPos farMachine = base.offset(4, 0, 0);
        dimensionalflux.common.level.DimensionalChunkLoading.setLoaded(nether, base, true);
        var farSink = new SimpleEnergyHandler(Integer.MAX_VALUE, 500, 0);
        TileDimensionalReceiver[] far = new TileDimensionalReceiver[1];
        // the high-priority Receiver and a low-priority battery in the Overworld
        var nearSink = machine(helper, new BlockPos(5, 2, 2), 0, 500, 0);
        var near = connector(helper, new BlockPos(4, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        near.applySettings(setting(DimensionalConstants.PRIORITY, 700));
        var battery = pooledBattery(helper, new BlockPos(1, 2, 1), player, network);
        battery.applySettings(setting(DimensionalConstants.PRIORITY, -10));
        Runnable cleanup = () -> {
            EMITTERS.remove(farMachine);
            EMITTERS.remove(base);
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-1, -1, -1), base.offset(4, 2, 1))) {
                nether.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
            dimensionalflux.common.level.DimensionalChunkLoading.setLoaded(nether, base, false);
            releaseMachines(helper);
        };
        // the test server does not load the entities of a Nether chunk in time for its block entities to tick, so
        // the Nether devices bind to their machines here as their first tick would; the network cycle runs for
        // every dimension from the server tick
        long[] mark = new long[3];
        long[] start = {-1};
        helper.onEachTick(() -> {
            long now = helper.getTick();
            if (start[0] < 0) {
                if (now < 10) return;
                start[0] = now;
                for (BlockPos p : BlockPos.betweenClosed(base.offset(-1, -1, -1), base.offset(4, 2, 1))) {
                    nether.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                }
                // source in the Nether: a generator with plenty of energy under an Emitter limited to 500 FE/t
                EMITTERS.put(base, new SimpleEnergyHandler(Integer.MAX_VALUE, 0, 100_000, 1_000_000_000));
                nether.setBlockAndUpdate(base, Blocks.FURNACE.defaultBlockState());
                nether.setBlockAndUpdate(base.east(), mounted(RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST));
                var emitter = (TileDimensionalEmitter) nether.getBlockEntity(base.east());
                emitter.setOwnerUUID(player.getUUID());
                emitter.getTransferHandler().setLimit(500);
                helper.assertTrue(emitter.connect(network), "The Nether Emitter did not link");
                emitter.refreshMountingSide();
                // the low-priority Receiver in the Nether, on a machine that accepts 500 FE/t
                EMITTERS.put(farMachine, farSink);
                nether.setBlockAndUpdate(farMachine, Blocks.FURNACE.defaultBlockState());
                nether.setBlockAndUpdate(farMachine.west(), mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
                far[0] = (TileDimensionalReceiver) nether.getBlockEntity(farMachine.west());
                far[0].setOwnerUUID(player.getUUID());
                helper.assertTrue(far[0].connect(network), "The Nether Receiver did not link");
                far[0].refreshMountingSide();
                return;
            }
            long t = now - start[0];
            if (t == 40 || t == 180) {
                mark[0] = nearSink.getAmountAsLong();
                mark[1] = farSink.getAmountAsLong();
                mark[2] = battery.getTransferBuffer();
            } else if (t == 140) {
                long nearGot = nearSink.getAmountAsLong() - mark[0];
                long farGot = farSink.getAmountAsLong() - mark[1];
                long stored = battery.getTransferBuffer() - mark[2];
                DimensionalFlux.LOGGER.info("VALIDATION cross-dimension priority: overworld={} nether={} battery={}", nearGot, farGot, stored);
                if (nearGot < 500L * 95 || farGot * 20 > nearGot + farGot || stored * 20 > nearGot + farGot) {
                    cleanup.run();
                    helper.fail("Priority across dimensions: Overworld 700 got " + nearGot + ", Nether 0 got " + farGot
                            + ", battery -10 stored " + stored);
                }
                // as from the screen: the setting also reorders the network
                far[0].applySettings(setting(DimensionalConstants.PRIORITY, 900));
            } else if (t == 280) {
                long nearGot = nearSink.getAmountAsLong() - mark[0];
                long farGot = farSink.getAmountAsLong() - mark[1];
                DimensionalFlux.LOGGER.info("VALIDATION cross-dimension priority swapped: overworld={} nether={}", nearGot, farGot);
                cleanup.run();
                helper.assertTrue(farGot >= 500L * 95, "The priority 900 Receiver in the Nether got only " + farGot + " FE in 100 ticks");
                helper.assertTrue(nearGot * 20 <= nearGot + farGot, "The priority 700 Receiver still got " + nearGot + " FE");
                helper.succeed();
            }
        });
    }

    /**
     * A battery draining at a steady 500 FE/t: the time left matches the stored energy over that drain and counts
     * down one second per second.
     */
    private static void reserveEstimate(GameTestHelper helper) {
        var player = tester(helper, "PortReserve");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Reserve", 0xAA7733, SecurityLevel.PUBLIC, "");
        var battery = pooledBattery(helper, new BlockPos(1, 2, 1), player, network);
        battery.fillUp();
        machine(helper, new BlockPos(6, 2, 1), 0, 500, 0);
        connector(helper, new BlockPos(5, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        var stats = network.getStatistics();
        long[] first = new long[1];
        helper.runAfterDelay(30 * 20 + 10, () -> {
            helper.assertTrue(stats.deficit, "A battery-only network shows no deficit");
            long stored = stats.totalEnergy + stats.totalBuffer;
            long expected = (stored + 9_999) / 10_000;
            helper.assertTrue(Math.abs(stats.reserveSeconds - expected) <= 2,
                    "Reserve shows " + stats.reserveSeconds + " s, expected about " + expected + " s");
            first[0] = stats.reserveSeconds;
        });
        helper.runAfterDelay(40 * 20 + 10, () -> {
            long fell = first[0] - stats.reserveSeconds;
            helper.assertTrue(fell >= 9 && fell <= 11, "In 10 s the reserve time fell by " + fell + " s");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    private static TileDimensionalBattery pooledBattery(GameTestHelper helper, BlockPos pos,
            net.minecraft.world.entity.player.Player owner, dimensionalflux.common.connection.DimensionalNetwork network) {
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_BATTERY.get());
        var battery = helper.getBlockEntity(pos, TileDimensionalBattery.class);
        battery.setOwnerUUID(owner.getUUID());
        helper.assertTrue(battery.connect(network), "A battery did not link");
        return battery;
    }

    /**
     * A Receiver of network A mounted base to base on an Emitter of network B carries A's energy into B, where a
     * Receiver delivers it; on the same network the pair moves nothing.
     */
    private static void networkBridge(GameTestHelper helper) {
        var player = tester(helper, "PortBridge");
        var data = DimensionalNetworkData.getInstance();
        var a = data.createNetwork(player, "BridgeA", 0xAA3333, SecurityLevel.PUBLIC, "");
        var b = data.createNetwork(player, "BridgeB", 0x3333AA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 1), 10_000_000, 0, 1000);
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, a);
        var bridgeIn = connector(helper, new BlockPos(4, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, b);
        var bridgeOut = connector(helper, new BlockPos(3, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, a);
        var sink = machine(helper, new BlockPos(6, 2, 1), 0, Integer.MAX_VALUE, 0);
        connector(helper, new BlockPos(5, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, b);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(bridgeOut.getBridgeState() == TileDimensionalReceiver.BRIDGE_OPEN, "The bridge is paused");
            helper.assertTrue(sink.getAmountAsLong() > 0, "Energy from network A did not reach network B");
            helper.assertTrue(bridgeIn.getTransferBuffer() <= 1_000_000, "The bridge Emitter stores energy");
            helper.assertTrue(bridgeIn.connect(a), "The bridge Emitter did not relink");
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(bridgeOut.getBridgeState() == TileDimensionalReceiver.BRIDGE_SAME_NETWORK,
                    "A pair on one network is not paused");
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(bridgeOut.getTransferChange() == 0, "A pair on one network still moves energy");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** Bridges from A to B and from B to A form a loop and both pause; breaking one lets the other carry energy. */
    private static void bridgeLoop(GameTestHelper helper) {
        var player = tester(helper, "PortLoop");
        var data = DimensionalNetworkData.getInstance();
        var a = data.createNetwork(player, "LoopA", 0xAA3333, SecurityLevel.PUBLIC, "");
        var b = data.createNetwork(player, "LoopB", 0x3333AA, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 1), 10_000_000, 0, 1000);
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, a);
        connector(helper, new BlockPos(4, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, b);
        var forward = connector(helper, new BlockPos(3, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, a);
        connector(helper, new BlockPos(4, 2, 3), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, a);
        var back = connector(helper, new BlockPos(3, 2, 3), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, b);
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(forward.getBridgeState() == TileDimensionalReceiver.BRIDGE_LOOP
                    && back.getBridgeState() == TileDimensionalReceiver.BRIDGE_LOOP, "A loop of bridges is not paused");
            helper.assertTrue(forward.getTransferChange() == 0 && back.getTransferChange() == 0, "A paused bridge moves energy");
            helper.setBlock(new BlockPos(3, 2, 3), Blocks.AIR);
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(forward.getBridgeState() == TileDimensionalReceiver.BRIDGE_OPEN, "The bridge stayed paused after the loop broke");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /**
     * A Tesla Broadcaster feeding a machine whose input is capped per game tick (a Bigger Reactors Rework battery,
     * 300,000 FE/t with one cell) delivers the same amount every tick: the area scan, which runs while the input is
     * still full from the last delivery, keeps the machine as a target. The broadcaster's own limit caps the delivery.
     * Registered only when Bigger Reactors Rework is present.
     */
    private static void teslaPerTickInput(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortTeslaTick"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Tesla tick", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        java.util.function.Function<String, net.minecraft.world.level.block.Block> brr = name ->
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("biggerreactorsrework", name));
        for (int x = 3; x <= 5; x++) for (int y = 1; y <= 3; y++) for (int z = 2; z <= 4; z++)
            helper.setBlock(new BlockPos(x, y, z), brr.apply(x == 4 && y == 2 && z == 3 ? "battery_cell" : "battery_casing"));
        helper.setBlock(new BlockPos(3, 2, 3), brr.apply("battery_terminal"));
        BlockPos port = new BlockPos(4, 2, 4);
        helper.setBlock(port, brr.apply("battery_energy_port"));
        // a battery needs two energy ports; both start as inputs
        helper.setBlock(new BlockPos(4, 2, 2), brr.apply("battery_energy_port"));
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(new BlockPos(6, 1, 6), lower);
        helper.setBlock(new BlockPos(6, 2, 6), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(new BlockPos(6, 1, 6), dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.uuid());
        tesla.getTransferHandler().setLimit(800_000);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        java.util.function.LongSupplier stored = () -> {
            var handler = level.getCapability(Capabilities.Energy.BLOCK, helper.absolutePos(port), Direction.SOUTH);
            return handler == null ? -1 : handler.getAmountAsLong();
        };
        long[] last = {-1};
        List<Long> fast = new java.util.ArrayList<>(), capped = new java.util.ArrayList<>();
        long start = helper.getTick();
        helper.onEachTick(() -> {
            long now = stored.getAsLong();
            long tick = helper.getTick() - start;
            if (last[0] >= 0 && now >= 0) {
                if (tick > 60 && tick <= 100) fast.add(now - last[0]);
                if (tick > 140 && tick <= 180) capped.add(now - last[0]);
            }
            last[0] = now;
            if (tick == 110) tesla.getTransferHandler().setLimit(80_000);
        });
        helper.runAfterDelay(185, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION tesla per-tick input: limit 800000 {} | limit 80000 {}", fast, capped);
            helper.assertTrue(fast.size() >= 30 && fast.stream().allMatch(v -> v == 300_000),
                    "The battery did not take a steady 300,000 FE every tick: " + fast);
            helper.assertTrue(capped.size() >= 30 && capped.stream().allMatch(v -> v == 80_000),
                    "The Tesla limit of 80,000 FE/t was not a steady cap: " + capped);
            helper.succeed();
        });
    }

    /**
     * A Logistics Network node attached to a Receiver encloses it: while the node is there every face can be pulled
     * from, and an Emitter with a node takes energy in on every face; without it only the base works. Needs the
     * Logistics Networks mod on the test server.
     */
    private static void logisticsNode(GameTestHelper helper) {
        var player = tester(helper, "PortNode");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Node", 0x88AA33, SecurityLevel.PUBLIC, "");
        machine(helper, new BlockPos(1, 2, 2), 10_000_000, 0, 100_000);
        connector(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.STONE);
        connector(helper, new BlockPos(5, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST, TileDimensionalReceiver.class, player, network);
        helper.setBlock(new BlockPos(3, 2, 4), Blocks.STONE);
        connector(helper, new BlockPos(4, 2, 4), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST, TileDimensionalEmitter.class, player, network);
        var level = helper.getLevel();
        BlockPos receiverAt = helper.absolutePos(new BlockPos(5, 2, 2));
        BlockPos emitterAt = helper.absolutePos(new BlockPos(4, 2, 4));
        helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, receiverAt, Direction.UP) == null,
                "A Receiver without a node exposes its top");
        var nodes = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
        for (BlockPos at : List.of(receiverAt, emitterAt)) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getValue(Identifier.fromNamespaceAndPath("logisticsnetworks", "logistics_node"));
            var node = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            helper.assertTrue(node != null, "The Logistics Network node could not be created");
            try {
                node.getClass().getMethod("setAttachedPos", BlockPos.class).invoke(node, at);
                node.getClass().getMethod("setValid", boolean.class).invoke(node, true);
            } catch (ReflectiveOperationException e) {
                helper.fail("The node API changed: " + e);
            }
            node.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(at));
            helper.assertTrue(level.addFreshEntity(node), "The node was not added to the level");
            nodes.add(node);
        }
        var receiverDevice = helper.getBlockEntity(new BlockPos(5, 2, 2), TileDimensionalReceiver.class);
        helper.runAfterDelay(29, () -> {
            var node = nodes.get(0);
            var found = level.getEntities((net.minecraft.world.entity.Entity) null,
                    new net.minecraft.world.phys.AABB(receiverAt).inflate(1), e -> true);
            helper.assertTrue(receiverDevice.isWrappedByNode(), "The Receiver did not see its node: alive=" + node.isAlive()
                    + " added=" + node.isAddedToLevel() + " pos=" + node.position() + " block=" + node.blockPosition()
                    + " receiver=" + receiverAt + " box=" + node.getBoundingBox() + " found=" + found);
        });
        long[] pulled = new long[1];
        for (int tick = 30; tick <= 50; tick++) {
            helper.runAfterDelay(tick, () -> {
                helper.assertTrue(nodes.stream().allMatch(net.minecraft.world.entity.Entity::isAlive), "A node was removed");
                for (Direction side : Direction.values()) {
                    helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, receiverAt, side) != null,
                            "The Receiver with a node hides its " + side + " face");
                    helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, emitterAt, side) != null,
                            "The Emitter with a node hides its " + side + " face");
                }
                pulled[0] += MachineEnergy.extract(level.getCapability(Capabilities.Energy.BLOCK, receiverAt, Direction.UP), 300, false);
            });
        }
        helper.runAfterDelay(52, () -> {
            helper.assertTrue(pulled[0] >= 300L * 15, "The node pulled only " + pulled[0] + " FE through the top");
            nodes.forEach(n -> n.discard());
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, receiverAt, Direction.UP) == null,
                    "The Receiver still exposes its top after the node left");
            helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, receiverAt, Direction.EAST) != null,
                    "The Receiver base closed");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** Wireless charging reaches an item that holds energy in a Curios slot (needs Curios on the test server). */
    private static void curiosCharging(GameTestHelper helper) {
        var player = tester(helper, "PortCurios");
        var curios = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player);
        helper.assertTrue(curios.isPresent(), "The player has no Curios inventory");
        // a real player gets its slots when it joins; a test player builds them here
        curios.get().reset();
        var ring = curios.get().getStacksHandler("ring");
        helper.assertTrue(ring.isPresent(), "The player has no ring slot; slots: " + curios.get().getCurios().keySet());
        ring.get().getStacks().setStackInSlot(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        long before = CURIO_BATTERY.getAmountAsLong();
        long simulated = dimensionalflux.common.integration.CuriosIntegration.charge(player, 5000, true);
        helper.assertTrue(simulated == 5000, "Simulated Curios charging took " + simulated + " FE instead of 5000");
        helper.assertTrue(CURIO_BATTERY.getAmountAsLong() == before, "A simulation changed the item");
        int mode = (1 << dimensionalflux.api.network.WirelessType.ENABLE_WIRELESS.ordinal())
                | (1 << dimensionalflux.api.network.WirelessType.CURIOS.ordinal());
        long charged = dimensionalflux.common.util.WirelessCharging.chargePlayer(player, mode, 5000, false);
        helper.assertTrue(charged == 5000 && CURIO_BATTERY.getAmountAsLong() == before + 5000,
                "Wireless charging gave " + charged + " FE to the curio instead of 5000");
        helper.succeed();
    }

    private static void transfer(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Port validation", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.assertTrue(network != null, "Network creation failed");
        var plugPos = new BlockPos(2, 2, 2);
        var pointPos = new BlockPos(4, 2, 2);
        var sinkPos = pointPos.east();
        var emitter = new SimpleEnergyHandler(1000);
        EMITTERS.put(helper.absolutePos(sinkPos), emitter);
        helper.setBlock(sinkPos, Blocks.FURNACE);
        helper.setBlock(plugPos, mounted(RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST));
        helper.setBlock(pointPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
        var plug = helper.getBlockEntity(plugPos, TileDimensionalEmitter.class);
        var point = helper.getBlockEntity(pointPos, TileDimensionalReceiver.class);
        plug.setOwnerUUID(player.getUUID());
        point.setOwnerUUID(player.getUUID());
        helper.assertTrue(plug.connect(network) && point.connect(network), "Could not link both nodes");

        helper.runAfterDelay(5, () -> {
            var port = level.getCapability(Capabilities.Energy.BLOCK, helper.absolutePos(plugPos), Direction.WEST);
            helper.assertTrue(port != null, "Plug did not expose the FE capability");
            try (Transaction transaction = Transaction.openRoot()) {
                helper.assertTrue(port.insert(120, transaction) == 120, "Plug did not accept a simulated transfer");
            }
            helper.assertTrue(plug.getTransferBuffer() == 0, "Rolled-back energy remained in the Plug");
            try (Transaction transaction = Transaction.openRoot()) {
                helper.assertTrue(port.insert(120, transaction) == 120, "Plug did not accept the committed FE");
                transaction.commit();
            }
            helper.assertTrue(plug.getTransferBuffer() == 120, "Committed FE did not enter the device buffer");
        });
        helper.runAfterDelay(11, () -> {
            helper.assertTrue(emitter.getAmountAsLong() == 120, "Point did not deliver exactly 120 FE");
            helper.assertTrue(plug.getTransferBuffer() + point.getTransferBuffer() == 0, "Delivered FE remained in a buffer");
            EMITTERS.remove(helper.absolutePos(sinkPos));
            helper.succeed();
        });
    }

    /**
     * The Dimensional Battery replaces the three storages with the capacity of the largest one, keeps its energy
     * through a real save and load, lights its gauge and shows the network link; the old controller and storage
     * ids are gone.
     */
    private static void storage(GameTestHelper helper) {
        for (String old : List.of("flux_controller", "basic_flux_storage", "herculean_flux_storage", "gargantuan_flux_storage")) {
            helper.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(DimensionalFlux.location(old)),
                    "Old block still registered: " + old);
        }
        helper.assertTrue(dimensionalflux.DimensionalConfig.batteryCapacity == 256_000_000L,
                "Battery capacity is not 256M FE: " + dimensionalflux.DimensionalConfig.batteryCapacity);
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_BATTERY.get());
        var original = helper.getBlockEntity(pos, TileDimensionalBattery.class);
        original.fillUp();
        var level = helper.getLevel();
        var saved = original.saveWithoutMetadata(level.registryAccess());
        var decoded = new TileDimensionalBattery(helper.absolutePos(pos), original.getBlockState());
        decoded.setLevel(level);
        decoded.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        helper.assertTrue(decoded.getTransferBuffer() == 256_000_000L, "Battery failed a real block-entity save/load round trip");
        helper.assertTrue(decoded.collectComponents().get(DimensionalDataComponents.STORED_ENERGY) == 256_000_000L, "Stored FE missing from item components");
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortBattery"));
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Battery", 0x6444BA, SecurityLevel.PUBLIC, "");
        original.setOwnerUUID(player.getUUID());
        helper.assertTrue(original.connect(network), "Battery did not link");
        BlockPos cpos = new BlockPos(4, 2, 2);
        helper.setBlock(cpos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        var controller = helper.getBlockEntity(cpos, dimensionalflux.common.device.TileDimensionalController.class);
        controller.setOwnerUUID(player.getUUID());
        helper.runAfterDelay(25, () -> {
            var state = level.getBlockState(helper.absolutePos(pos));
            helper.assertTrue(state.getValue(dimensionalflux.common.block.DimensionalBatteryBlock.CHARGE) == 8, "Full battery does not light all bars: " + state);
            helper.assertTrue(state.getValue(dimensionalflux.common.block.DimensionalBatteryBlock.CONNECTED), "Linked battery does not show the link");
            var cstate = level.getBlockState(helper.absolutePos(cpos));
            helper.assertTrue(!cstate.getValue(dimensionalflux.common.block.DimensionalControllerBlock.CONNECTED), "Unlinked controller shows a link");
            helper.assertTrue(state.getAnalogOutputSignal(level, helper.absolutePos(pos), net.minecraft.core.Direction.NORTH) == 15, "Comparator does not read a full battery");
            var hide = new net.minecraft.nbt.CompoundTag();
            hide.putBoolean(dimensionalflux.common.device.TileDimensionalDevice.HIDDEN_KEY, true);
            original.applySettings(hide);
            controller.applySettings(hide);
            helper.assertTrue(!original.isHidden() && !controller.isHidden(), "The battery or the controller accepted Hide Block");
            helper.succeed();
        });
    }

    private static void security(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.getMinecraft(level);
        var guest = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortGuest"));
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Locked validation", 0x4533BA, SecurityLevel.ENCRYPTED, "energy");
        helper.assertTrue(network != null, "Encrypted network creation failed");
        helper.assertTrue(network.getPlayerAccess(owner) == AccessLevel.OWNER, "Owner role not recognized");
        helper.assertTrue(!network.canPlayerAccess(guest, "wrong"), "Invalid password was accepted");
        helper.assertTrue(network.canPlayerAccess(guest, "energy"), "Valid password was rejected");
        helper.succeed();
    }

    private static void cell(GameTestHelper helper) {
        var pos = new BlockPos(2, 2, 2);
        var sink = pos.east();
        var emitter = new SimpleEnergyHandler(1000);
        EMITTERS.put(helper.absolutePos(sink), emitter);
        helper.setBlock(sink, Blocks.FURNACE);
        helper.setBlock(pos, RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        for (Direction direction : Direction.values()) {
            var source = helper.getLevel().getCapability(Capabilities.Energy.BLOCK, helper.absolutePos(pos), direction);
            helper.assertTrue(source != null, "Creative Cell side missing " + direction);
            try (Transaction transaction = Transaction.openRoot()) {
                helper.assertTrue(source.extract(Integer.MAX_VALUE, transaction) == Integer.MAX_VALUE, "Creative Cell extraction capped");
                helper.assertTrue(source.insert(1, transaction) == 0, "Creative Cell received external FE");
                transaction.commit();
            }
        }
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(emitter.getAmountAsLong() == 1000, "Creative Cell did not charge an adjacent emitter");
            EMITTERS.remove(helper.absolutePos(sink));
            helper.succeed();
        });
    }

    private static void materials(GameTestHelper helper) {
        var level = helper.getLevel();
        var stone = RegistryBlocks.FLUX_SHARD_ORE.get().defaultBlockState();
        var deepslate = RegistryBlocks.DEEPSLATE_FLUX_SHARD_ORE.get().defaultBlockState();
        for (var ore : List.of(stone, deepslate)) {
            helper.assertTrue(ore.requiresCorrectToolForDrops(), "Ore drops without the correct tool");
            helper.assertTrue(ore.is(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL), "Ore is missing the iron tool tag");
            helper.assertTrue(ore.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), "Ore is missing the pickaxe tag");
            helper.assertTrue(!new ItemStack(net.minecraft.world.item.Items.STONE_PICKAXE).isCorrectToolForDrops(ore), "Stone pickaxe can mine the ore");
            helper.assertTrue(new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE).isCorrectToolForDrops(ore), "Iron pickaxe cannot mine the ore");
        }
        var placed = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
        for (String id : List.of("dimensional_flux_shard_shallow", "dimensional_flux_shard_deep", "dimensional_flux_shard_deep_peak")) {
            helper.assertTrue(placed.get(ResourceKey.create(Registries.PLACED_FEATURE, steelframe.api.Steelframe.id(id))).isPresent(),
                    "Placed feature missing: " + id);
        }
        // the ores are the library's; this mod asks it to generate them while its own ore option is on
        helper.assertTrue(steelframe.api.material.Materials.requested(steelframe.api.material.Materials.DIMENSIONAL_FLUX_SHARD)
                == dimensionalflux.DimensionalConfig.enableOreGeneration, "The shard ore request does not follow the ore option");
        helper.assertTrue(dimensionalflux.register.RegistryItems.DIMENSIONAL_FLUX_SHARD.get() != null, "Shard item missing");
        helper.succeed();
    }

    private static <T extends dimensionalflux.common.device.TileDimensionalDevice> T device(GameTestHelper helper, BlockPos pos,
            net.minecraft.world.level.block.Block block, Class<T> type, dimensionalflux.common.connection.DimensionalNetwork network,
            ServerPlayerRef owner, int priority, long limit) {
        Direction mount = block == RegistryBlocks.DIMENSIONAL_EMITTER.get() ? Direction.WEST : Direction.EAST;
        helper.setBlock(pos, mounted(block, mount));
        T d = helper.getBlockEntity(pos, type);
        d.setOwnerUUID(owner.uuid());
        d.getTransferHandler().setPriority(priority);
        d.getTransferHandler().setLimit(limit);
        helper.assertTrue(d.connect(network), "Could not link " + pos);
        return d;
    }

    private record ServerPlayerRef(UUID uuid) {}

    /** Two Plugs with unlimited sources and opposite priorities feed one Point limited by its machine to 500 FE/t. */
    private static void plugPriority(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Plug priority", 0x6444BA, SecurityLevel.PUBLIC, "");
        var sink = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        EMITTERS.put(helper.absolutePos(new BlockPos(5, 2, 2)), sink);
        helper.setBlock(new BlockPos(5, 2, 2), Blocks.FURNACE);
        helper.setBlock(new BlockPos(1, 2, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        helper.setBlock(new BlockPos(1, 2, 3), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        var high = device(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 100, Long.MAX_VALUE / 4);
        var low = device(helper, new BlockPos(2, 2, 3), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, -100, Long.MAX_VALUE / 4);
        device(helper, new BlockPos(4, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), TileDimensionalReceiver.class, network, owner, 0, Long.MAX_VALUE / 4);
        long[] received = new long[2];
        long start = helper.getTick();
        helper.onEachTick(() -> {
            if (helper.getTick() - start >= 40) {
                received[0] += high.getTransferChange();
                received[1] += low.getTransferChange();
            }
        });
        helper.runAfterDelay(140, () -> {
            DimensionalFlux.LOGGER.info("VALIDATION plug priority: high={} low={} delivered={}", received[0], received[1], sink.getAmountAsLong());
            EMITTERS.remove(helper.absolutePos(new BlockPos(5, 2, 2)));
            helper.assertTrue(sink.getAmountAsLong() > 0, "No energy reached the machine");
            helper.assertTrue(received[1] * 20 <= received[0] + received[1],
                    "Low-priority Plug supplied " + received[1] + " of " + (received[0] + received[1]) + " FE");
            helper.succeed();
        });
    }

    /** One Plug limited to 500 FE/t feeds two Points whose machines each accept 500 FE/t. */
    private static void pointPriority(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.getMinecraft(level);
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Point priority", 0x6444BA, SecurityLevel.PUBLIC, "");
        var sinkHigh = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        var sinkLow = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        EMITTERS.put(helper.absolutePos(new BlockPos(5, 2, 1)), sinkHigh);
        EMITTERS.put(helper.absolutePos(new BlockPos(5, 2, 3)), sinkLow);
        helper.setBlock(new BlockPos(5, 2, 1), Blocks.FURNACE);
        helper.setBlock(new BlockPos(5, 2, 3), Blocks.FURNACE);
        helper.setBlock(new BlockPos(1, 2, 2), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, 500);
        device(helper, new BlockPos(4, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), TileDimensionalReceiver.class, network, owner, 700, Long.MAX_VALUE / 4);
        device(helper, new BlockPos(4, 2, 3), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), TileDimensionalReceiver.class, network, owner, 0, Long.MAX_VALUE / 4);
        long[] base = new long[2];
        helper.runAfterDelay(40, () -> {
            base[0] = sinkHigh.getAmountAsLong();
            base[1] = sinkLow.getAmountAsLong();
        });
        helper.runAfterDelay(140, () -> {
            long high = sinkHigh.getAmountAsLong() - base[0];
            long low = sinkLow.getAmountAsLong() - base[1];
            DimensionalFlux.LOGGER.info("VALIDATION point priority: high={} low={}", high, low);
            EMITTERS.remove(helper.absolutePos(new BlockPos(5, 2, 1)));
            EMITTERS.remove(helper.absolutePos(new BlockPos(5, 2, 3)));
            helper.assertTrue(high >= 500L * 95, "High-priority Point received only " + high + " FE in 100 ticks");
            helper.assertTrue(low * 20 <= high + low, "Low-priority Point received " + low + " FE");
            helper.succeed();
        });
    }

    private static ItemStack configuredStack(net.minecraft.world.item.Item item, int networkId, int priority) {
        var stack = new ItemStack(item);
        stack.set(DimensionalDataComponents.DIMENSIONAL_CONFIG, new dimensionalflux.common.data.DimensionalDeviceConfigComponent(networkId,
                java.util.Optional.empty(), java.util.Optional.of(priority),
                java.util.Optional.of(1000L), java.util.Optional.of(false)));
        return stack;
    }

    /** A device item carrying a private network must not join that network when an outsider places it. */
    private static void placementAccess(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortPlacer"));
        var guest = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortIntruder"));
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Private placement", 0x4533BA, SecurityLevel.ENCRYPTED, "secret");
        var guestPos = new BlockPos(2, 2, 2);
        var ownerPos = new BlockPos(4, 2, 2);
        for (var entry : List.of(java.util.Map.entry(guestPos, (net.minecraft.world.entity.player.Player) guest),
                java.util.Map.entry(ownerPos, (net.minecraft.world.entity.player.Player) owner))) {
            helper.setBlock(entry.getKey(), RegistryBlocks.DIMENSIONAL_RECEIVER.get());
            var abs = helper.absolutePos(entry.getKey());
            var state = level.getBlockState(abs);
            state.getBlock().setPlacedBy(level, abs, state, entry.getValue(),
                    configuredStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_RECEIVER.get(), network.getNetworkID(), 0));
        }
        helper.runAfterDelay(5, () -> {
            var guestDevice = helper.getBlockEntity(guestPos, TileDimensionalReceiver.class);
            var ownerDevice = helper.getBlockEntity(ownerPos, TileDimensionalReceiver.class);
            helper.assertTrue(!guestDevice.getNetwork().isValid(), "Outsider placement joined a private network");
            helper.assertTrue(ownerDevice.getNetwork() == network, "Owner placement did not join the network");
            helper.succeed();
        });
    }

    /** Pasting configurator settings links the placed device and applies settings without breaking it. */
    private static void configuratorPaste(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortPaster"));
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Paste target", 0x6444BA, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_EMITTER.get());
        var plug = helper.getBlockEntity(pos, TileDimensionalEmitter.class);
        plug.setOwnerUUID(owner.getUUID());
        helper.runAfterDelay(2, () -> {
            var stack = configuredStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get(), network.getNetworkID(), 42);
            helper.assertTrue(plug.pasteConfiguration(stack, owner), "Paste was rejected for the owner");
            helper.assertTrue(plug.getNetwork() == network, "Pasted network was not linked in place");
            helper.assertTrue(plug.getRawPriority() == 42, "Pasted priority was not applied");
            helper.succeed();
        });
    }

    /** Pasting configurator settings onto a filled Dimensional Battery keeps all stored FE intact. */
    private static void pastePreservesBatteryEnergy(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PasteBattery"));
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Paste battery", 0x3B82F6, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_BATTERY.get());
        var battery = helper.getBlockEntity(pos, TileDimensionalBattery.class);
        battery.setOwnerUUID(owner.getUUID());
        battery.fillUp();
        long before = battery.getTransferBuffer();
        helper.assertTrue(before > 0, "Battery should hold energy before paste");
        helper.runAfterDelay(2, () -> {
            var stack = configuredStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get(), network.getNetworkID(), 17);
            helper.assertTrue(battery.pasteConfiguration(stack, owner), "Paste onto battery was rejected");
            helper.assertTrue(battery.getNetwork() == network, "Battery was not linked to pasted network");
            helper.assertTrue(battery.getRawPriority() == 17, "Battery priority was not updated");
            helper.assertTrue(battery.getTransferBuffer() == before,
                    "Battery energy was wiped/changed on paste: " + battery.getTransferBuffer() + " vs " + before);
            helper.succeed();
        });
    }

    /** When pasting fails (e.g. second Controller on a network), existing settings and link remain untouched. */
    private static void pasteDeniedDoesNotMutate(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PasteAtomic"));
        var netA = DimensionalNetworkData.getInstance().createNetwork(owner, "Atomic A", 0x22C55E, SecurityLevel.PUBLIC, "");
        var netB = DimensionalNetworkData.getInstance().createNetwork(owner, "Atomic B", 0xEF4444, SecurityLevel.PUBLIC, "");
        var firstPos = new BlockPos(2, 2, 2);
        var secondPos = new BlockPos(4, 2, 2);
        helper.setBlock(firstPos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        helper.setBlock(secondPos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        var first = helper.getBlockEntity(firstPos, dimensionalflux.common.device.TileDimensionalController.class);
        var second = helper.getBlockEntity(secondPos, dimensionalflux.common.device.TileDimensionalController.class);
        first.setOwnerUUID(owner.getUUID());
        second.setOwnerUUID(owner.getUUID());
        helper.assertTrue(first.connect(netA), "Could not link first controller");
        helper.assertTrue(second.connect(netB), "Could not link second controller");
        var nameTag = new net.minecraft.nbt.CompoundTag();
        nameTag.putString(dimensionalflux.api.DimensionalConstants.CUSTOM_NAME, "KeepMe");
        second.applySettings(nameTag);
        second.getTransferHandler().setPriority(5);
        helper.runAfterDelay(2, () -> {
            var stack = new ItemStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get());
            stack.set(DimensionalDataComponents.DIMENSIONAL_CONFIG, new dimensionalflux.common.data.DimensionalDeviceConfigComponent(
                    netA.getNetworkID(), java.util.Optional.of("Overwrite"), java.util.Optional.of(99), java.util.Optional.of(1234L), java.util.Optional.of(true)));
            int res = second.pasteConfigurationResult(stack, owner);
            helper.assertTrue(res == dimensionalflux.api.DimensionalConstants.RESPONSE_HAS_CONTROLLER, "Expected RESPONSE_HAS_CONTROLLER, got " + res);
            helper.assertTrue(second.getNetwork() == netB, "Network changed despite failure");
            helper.assertTrue("KeepMe".equals(second.getCustomName()), "Custom name mutated despite failure: " + second.getCustomName());
            helper.assertTrue(second.getRawPriority() == 5, "Priority mutated despite failure: " + second.getRawPriority());
            helper.succeed();
        });
    }

    /** A Long.MAX_VALUE backup guest demand must not underflow onEndServerTick() and wipe buffered energy. */
    private static void backupMaxLongGuestNoUnderflow(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "UnderflowOwner"));
        var backup = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Backup Underflow", 0x10B981, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_EMITTER.get());
        var emitter = helper.getBlockEntity(pos, TileDimensionalEmitter.class);
        emitter.setOwnerUUID(owner.getUUID());
        helper.assertTrue(emitter.connect(backup), "Could not link emitter");
        try (var tx = Transaction.openRoot()) {
            emitter.getTransferHandler().insert(50_000, tx, 100_000);
            tx.commit();
        }
        backup.lend(Long.MAX_VALUE);
        backup.onEndServerTick();
        helper.assertTrue(emitter.getTransferBuffer() == 50_000L,
                "Buffered energy was wiped by Long.MAX_VALUE guest demand underflow: " + emitter.getTransferBuffer());
        helper.succeed();
    }

    /** Deleting a network in the same tick a device was queued must disconnect the queued device. */
    private static void deleteDisconnectsQueuedDevice(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "DeleteQueued"));
        var net = DimensionalNetworkData.getInstance().createNetwork(owner, "Delete Me", 0xEF4444, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_RECEIVER.get());
        var receiver = helper.getBlockEntity(pos, TileDimensionalReceiver.class);
        receiver.setOwnerUUID(owner.getUUID());
        helper.assertTrue(receiver.connect(net), "Could not queue receiver");
        DimensionalNetworkData.getInstance().deleteNetwork(net);
        helper.assertTrue(!receiver.getNetwork().isValid(), "Queued device stayed linked to deleted network");
        helper.succeed();
    }

    /** Non-super-admin viewers must not see SUPER_ADMIN status in membersView(). */
    private static void membersViewMasksSuperAdmin(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MaskOwner"));
        var net = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "Mask Test", 0x3B82F6, SecurityLevel.PUBLIC, "");
        var hidden = net.membersView(false);
        helper.assertTrue(hidden.stream().noneMatch(m -> m.getAccessLevel() == AccessLevel.SUPER_ADMIN),
                "membersView(false) leaked SUPER_ADMIN");
        helper.succeed();
    }

    /** ConfigWipeRecipe preserves STORED_ENERGY even when DIMENSIONAL_CONFIG is absent. */
    private static void configWipePreservesEnergyWithoutConfig(GameTestHelper helper) {
        var battery = new ItemStack(RegistryBlocks.DIMENSIONAL_BATTERY.get().asItem());
        battery.set(DimensionalDataComponents.STORED_ENERGY, 777_000L);
        var recipe = new dimensionalflux.common.crafting.ConfigWipeRecipe(
                new net.minecraft.world.item.crafting.ShapelessRecipe(
                        new net.minecraft.world.item.crafting.Recipe.CommonInfo(true),
                        new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(
                                net.minecraft.world.item.crafting.CraftingBookCategory.MISC, ""),
                        new net.minecraft.world.item.ItemStackTemplate(RegistryBlocks.DIMENSIONAL_BATTERY.get().asItem()),
                        List.of(net.minecraft.world.item.crafting.Ingredient.of(RegistryBlocks.DIMENSIONAL_BATTERY.get().asItem()))));
        var input = net.minecraft.world.item.crafting.CraftingInput.of(1, 1, List.of(battery));
        var out = recipe.assemble(input);
        long energy = out.getOrDefault(DimensionalDataComponents.STORED_ENERGY, 0L);
        helper.assertTrue(energy == 777_000L, "ConfigWipeRecipe dropped STORED_ENERGY: " + energy);
        helper.succeed();
    }

    /** fillUp() on an unlinked dormant battery wakes it enough to update charge blockstate and comparator. */
    private static void dormantBatteryFillupUpdatesGauge(GameTestHelper helper) {
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_BATTERY.get());
        var battery = helper.getBlockEntity(pos, TileDimensionalBattery.class);
        helper.runAfterDelay(5, () -> {
            battery.fillUp();
            helper.runAfterDelay(2, () -> {
                int charge = helper.getBlockState(pos).getValue(dimensionalflux.common.block.DimensionalBatteryBlock.CHARGE);
                int comp = battery.getComparatorSignal();
                helper.assertTrue(charge == 8, "Expected gauge charge 8 after fillUp(), got " + charge);
                helper.assertTrue(comp == 15, "Expected comparator 15 after fillUp(), got " + comp);
                helper.succeed();
            });
        });
    }

    /**
     * A generator feeds a consumer for a few seconds: the minute and hour averages report both directions, and the
     * rankings list the generator under generation and the consumer under consumption, by their machine names.
     */
    private static void monitoring(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortMonitor"));
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Monitoring", 0x2A9D8F, SecurityLevel.PUBLIC, "");
        var sourcePos = new BlockPos(1, 2, 2);
        var emitterPos = new BlockPos(2, 2, 2);
        var receiverPos = new BlockPos(4, 2, 2);
        var sinkPos = new BlockPos(5, 2, 2);
        var source = new SimpleEnergyHandler(10_000_000, 0, 500, 10_000_000);
        var sink = new SimpleEnergyHandler(10_000_000, 500, 0);
        EMITTERS.put(helper.absolutePos(sourcePos), source);
        EMITTERS.put(helper.absolutePos(sinkPos), sink);
        helper.setBlock(sourcePos, Blocks.FURNACE);
        helper.setBlock(sinkPos, Blocks.FURNACE);
        helper.setBlock(emitterPos, mounted(RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST));
        helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST));
        var emitter = helper.getBlockEntity(emitterPos, TileDimensionalEmitter.class);
        var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
        emitter.setOwnerUUID(player.getUUID());
        receiver.setOwnerUUID(player.getUUID());
        helper.assertTrue(emitter.connect(network) && receiver.connect(network), "Could not link both nodes");
        // the generator pushes into the Emitter every tick, as real generators do
        helper.onEachTick(() -> {
            var port = level.getCapability(Capabilities.Energy.BLOCK, helper.absolutePos(emitterPos), Direction.WEST);
            if (port == null) return;
            try (Transaction transaction = Transaction.openRoot()) {
                int pushed = port.insert(400, transaction);
                if (pushed > 0) {
                    source.extract(pushed, transaction);
                    transaction.commit();
                }
            }
        });
        helper.runAfterDelay(100, () -> {
            var stats = network.getStatistics();
            DimensionalFlux.LOGGER.info("VALIDATION monitoring: minute {}/{} hour {}/{} generation {} consumption {}",
                    stats.minuteInput, stats.minuteOutput, stats.hourInput, stats.hourOutput, stats.topGeneration, stats.topConsumption);
            helper.assertTrue(sink.getAmountAsLong() > 0, "No energy reached the consumer");
            helper.assertTrue(stats.minuteInput > 0 && stats.minuteOutput > 0, "Minute averages are empty");
            helper.assertTrue(stats.hourInput > 0 && stats.hourOutput > 0, "Hour averages are empty");
            helper.assertTrue(!stats.topGeneration.isEmpty() && stats.topGeneration.get(0).item().equals("minecraft:furnace"),
                    "Generator is not ranked first in generation: " + stats.topGeneration);
            helper.assertTrue(!stats.topConsumption.isEmpty() && stats.topConsumption.get(0).item().equals("minecraft:furnace"),
                    "Consumer is not ranked first in consumption: " + stats.topConsumption);
            // round trip to the client
            var statsBuf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            dimensionalflux.common.connection.StatisticsView.STREAM_CODEC.encode(statsBuf, stats.view());
            var copy = new dimensionalflux.common.connection.NetworkStatistics(network);
            copy.apply(dimensionalflux.common.connection.StatisticsView.STREAM_CODEC.decode(statsBuf));
            statsBuf.release();
            helper.assertTrue(copy.topConsumption.equals(stats.topConsumption) && copy.hourInput == stats.hourInput,
                    "Monitoring figures did not survive the client sync");
            EMITTERS.remove(helper.absolutePos(sourcePos));
            EMITTERS.remove(helper.absolutePos(sinkPos));
            helper.succeed();
        });
    }

    /**
     * The shard ore veins are added to every Overworld biome, and placing the vein feature in stone and in deepslate
     * creates the matching ore; the ores carry the common ore tags.
     */
    private static void oreGeneration(GameTestHelper helper) {
        var level = helper.getLevel();
        var placed = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        for (String id : List.of("dimensional_flux_shard_shallow", "dimensional_flux_shard_deep", "dimensional_flux_shard_deep_peak")) {
            var feature = placed.getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, steelframe.api.Steelframe.id(id)));
            for (var biomeKey : List.of(net.minecraft.world.level.biome.Biomes.PLAINS, net.minecraft.world.level.biome.Biomes.DESERT,
                    net.minecraft.world.level.biome.Biomes.DEEP_DARK)) {
                var biome = biomes.getOrThrow(biomeKey);
                boolean has = biome.value().getGenerationSettings().features().stream().anyMatch(set -> set.contains(feature));
                helper.assertTrue(has, "Biome " + biomeKey.identifier() + " does not generate " + id);
            }
        }
        //? if >=26.3 {
        /*var vein = level.registryAccess().lookupOrThrow(Registries.FEATURE)
                .getOrThrow(ResourceKey.create(Registries.FEATURE, steelframe.api.Steelframe.id("dimensional_flux_shard_vein")));
        *///?} else {
        var vein = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.CONFIGURED_FEATURE, steelframe.api.Steelframe.id("dimensional_flux_shard_vein")));
        //?}
        int[] counts = new int[2];
        var hosts = new net.minecraft.world.level.block.Block[]{Blocks.STONE, Blocks.DEEPSLATE};
        // stone ore forms from Y -16 to 16 and deepslate ore from Y -64 to 0, as in the world: test each at its height
        int[] heights = {4, -40};
        for (int h = 0; h < 2; h++) {
            BlockPos corner = helper.absolutePos(new BlockPos(1, 1, 1)).atY(heights[h]);
            for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(6, 6, 6))) level.setBlockAndUpdate(p, hosts[h].defaultBlockState());
            var random = net.minecraft.util.RandomSource.create(42 + h);
            for (int i = 0; i < 20; i++) {
                vein.value().place(level, level.getChunkSource().getGenerator(), random, corner.offset(3, 3, 3));
            }
            for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(6, 6, 6))) {
                if (level.getBlockState(p).is(h == 0 ? RegistryBlocks.FLUX_SHARD_ORE.get() : RegistryBlocks.DEEPSLATE_FLUX_SHARD_ORE.get())) counts[h]++;
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }
        DimensionalFlux.LOGGER.info("VALIDATION ore veins placed: stone {} deepslate {}", counts[0], counts[1]);
        helper.assertTrue(counts[0] > 0 && counts[1] > 0, "The vein feature placed no ore: " + counts[0] + "/" + counts[1]);
        var ores = net.minecraft.tags.TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", "ores/dimensional_flux_shard"));
        helper.assertTrue(RegistryBlocks.FLUX_SHARD_ORE.get().defaultBlockState().is(ores)
                && RegistryBlocks.DEEPSLATE_FLUX_SHARD_ORE.get().defaultBlockState().is(ores), "The ores are not in #c:ores/dimensional_flux_shard");
        // like redstone ore: dark until touched, lit (light 9) after a use, dark again at a random tick
        var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
        for (var ore : List.of(RegistryBlocks.FLUX_SHARD_ORE.get(), RegistryBlocks.DEEPSLATE_FLUX_SHARD_ORE.get())) {
            helper.assertTrue(ore.defaultBlockState().getLightEmission() == 0, "A resting ore gives off light");
            helper.assertTrue(ore.defaultBlockState().setValue(lit, true).getLightEmission() == 9, "A lit ore does not give off light 9");
        }
        BlockPos orePos = new BlockPos(4, 2, 4);
        helper.setBlock(orePos, RegistryBlocks.FLUX_SHARD_ORE.get());
        var toucher = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortOreToucher"));
        helper.useBlock(orePos, toucher);
        helper.assertTrue(helper.getBlockState(orePos).getValue(lit), "Using the ore did not light it");
        var litState = helper.getBlockState(orePos);
        litState.randomTick(level, helper.absolutePos(orePos), level.getRandom());
        helper.assertTrue(!helper.getBlockState(orePos).getValue(lit), "The ore did not go dark at a random tick");
        helper.succeed();
    }

    /**
     * Map colors: the Dimensional Block is purple, and a device takes the map color closest to its network color
     * (grey without a network), for both a red and a blue network.
     */
    /**
     * Outline and collision shapes follow the block models in every orientation, while the Controller and the
     * batteries keep the support, light and redstone behavior of the full blocks they were.
     */
    private static void batteryReserve(GameTestHelper helper) {
        var player = tester(helper, "BatteryReserve");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Battery reserve", 0xAA7733,
                SecurityLevel.PUBLIC, "");
        var source = new BlockPos(1, 2, 1);
        helper.setBlock(source, RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        var emitter = connector(helper, source.east(), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, network);
        emitter.applySettings(setting(DimensionalConstants.DISABLE_LIMIT, true));
        var battery = pooledBattery(helper, new BlockPos(1, 2, 4), player, network);
        battery.fillUp();
        long full = battery.getTransferBuffer();
        var sink = new BlockPos(6, 2, 1);
        machine(helper, sink, 0, 1_539_001, 0);
        var receiver = connector(helper, sink.west(), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        receiver.applySettings(setting(DimensionalConstants.LIMIT, 1_539_000L));

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(receiver.getTransferChange() == -1_539_000, "The push source did not reach steady transfer");
            receiver.applySettings(setting(DimensionalConstants.LIMIT, 1_539_001L));
        });
        helper.runAfterDelay(31, () -> {
            helper.assertTrue(receiver.getTransferChange() == -1_539_001, "The load did not receive its extra FE");
            helper.assertTrue(battery.getTransferBuffer() == full && battery.getTransferChange() == 0,
                    "The reserve supplied energy even though the Creative Battery could cover the new demand");
        });
        helper.runAfterDelay(40, () -> {
            emitter.applySettings(setting(DimensionalConstants.LIMIT, 1_539_000L));
            emitter.applySettings(setting(DimensionalConstants.DISABLE_LIMIT, false));
        });
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(receiver.getTransferChange() == -1_539_001 && battery.getTransferChange() == -1,
                    "The reserve did not supply the actual 1 FE/t shortfall");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    private static void controllerLights(GameTestHelper helper) {
        var player = tester(helper, "ControllerLights");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Controller lights", 0x33AAAA,
                SecurityLevel.PUBLIC, "");
        BlockPos source = new BlockPos(1, 1, 1);
        BlockPos sink = new BlockPos(6, 1, 1);
        BlockPos teslaSink = new BlockPos(8, 1, 6);
        BlockPos controllerPos = new BlockPos(3, 1, 3);
        BlockPos teslaPos = new BlockPos(6, 1, 6);
        helper.setBlock(source, Blocks.STONE);
        helper.setBlock(sink, Blocks.STONE);
        var emitter = connector(helper, source.east(), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, network);
        connector(helper, sink.west(), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, network);
        pooledBattery(helper, new BlockPos(1, 1, 4), player, network);
        helper.setBlock(controllerPos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        var controller = helper.getBlockEntity(controllerPos, dimensionalflux.common.device.TileDimensionalController.class);
        controller.setOwnerUUID(player.getUUID());
        helper.assertTrue(controller.connect(network), "Controller did not link");
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(teslaPos, lower);
        helper.setBlock(teslaPos.above(), lower.setValue(
                dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(teslaPos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(player.getUUID());
        helper.assertTrue(tesla.connect(network), "Tesla did not link");

        helper.runAfterDelay(12, () -> {
            helper.assertTrue(!controller.hasDeviceActivity(31), "A merely linked device lit the panel");
            machine(helper, source, 100_000, 0, 1_000);
        });
        helper.runAfterDelay(35, () -> {
            helper.assertTrue(controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.EMITTER_ACTIVE),
                    "Emitter stayed dark during transfer");
            helper.assertTrue(controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.BATTERY_CHARGING),
                    "Battery did not show green during charge");
            emitter.disconnect();
            machine(helper, sink, 0, 100, 0);
            machine(helper, teslaSink, 0, 100, 0);
        });
        helper.runAfterDelay(75, () -> {
            helper.assertTrue(controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.RECEIVER_ACTIVE),
                    "Receiver stayed dark during delivery");
            helper.assertTrue(controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.TESLA_ACTIVE),
                    "Tesla stayed dark during delivery");
            helper.assertTrue(controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.BATTERY_DISCHARGING),
                    "Battery did not switch to red during discharge");
            helper.assertTrue(!controller.hasDeviceActivity(dimensionalflux.common.connection.NetworkStatistics.BATTERY_CHARGING
                    | dimensionalflux.common.connection.NetworkStatistics.EMITTER_ACTIVE), "Old activity remained lit");
            helper.setBlock(sink, Blocks.STONE);
            helper.setBlock(teslaSink, Blocks.AIR);
        });
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(!controller.hasDeviceActivity(31), "The panel did not return to idle");
            releaseMachines(helper);
            helper.succeed();
        });
    }

    private static void deviceShapes(GameTestHelper helper) {
        var empty = net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        for (var block : List.of(RegistryBlocks.DIMENSIONAL_EMITTER.get(), RegistryBlocks.DIMENSIONAL_RECEIVER.get())) {
            for (Direction facing : Direction.values()) {
                for (int rotation = 0; rotation < 4; rotation++) {
                    var state = block.defaultBlockState()
                            .setValue(dimensionalflux.common.block.DimensionalConnectorBlock.FACING, facing)
                            .setValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION, rotation);
                    var shape = state.getShape(empty, BlockPos.ZERO);
                    var bounds = shape.bounds();
                    String where = block.getName().getString() + " facing " + facing + " rotation " + rotation;
                    helper.assertTrue(bounds.minX >= 0 && bounds.minY >= 0 && bounds.minZ >= 0
                            && bounds.maxX <= 1 && bounds.maxY <= 1 && bounds.maxZ <= 1, where + " leaves its block: " + bounds);
                    Direction mount = facing.getOpposite();
                    helper.assertTrue(shapeHas(shape, 8 + mount.getStepX() * 7.5, 8 + mount.getStepY() * 7.5, 8 + mount.getStepZ() * 7.5),
                            where + " does not cover its mounting plate");
                    helper.assertTrue(!shapeHas(shape, 8 + facing.getStepX() * 7.5, 8 + facing.getStepY() * 7.5, 8 + facing.getStepZ() * 7.5),
                            where + " reaches the opposite face");
                    helper.assertTrue(bounds.getXsize() * bounds.getYsize() * bounds.getZsize() < 0.5,
                            where + " is not fitted to its model: " + bounds);
                }
            }
        }
        // the receiver hub sits off center, so a turn of the floor rotation must turn the shape
        var receiver = RegistryBlocks.DIMENSIONAL_RECEIVER.get().defaultBlockState()
                .setValue(dimensionalflux.common.block.DimensionalConnectorBlock.FACING, Direction.UP);
        var turned0 = receiver.getShape(empty, BlockPos.ZERO);
        var turned1 = receiver.setValue(dimensionalflux.common.block.DimensionalConnectorBlock.ROTATION, 1).getShape(empty, BlockPos.ZERO);
        helper.assertTrue(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(turned0, turned1,
                        net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST),
                "The floor rotation does not turn the Receiver shape");

        // the Controller wiring panel is at the back: south when it faces north, west when it faces east
        var controller = RegistryBlocks.DIMENSIONAL_CONTROLLER.get().defaultBlockState();
        var north = controller.getShape(empty, BlockPos.ZERO);
        // the junction box of the wiring sits at x 12.5-13.5, z 12.75-14.75 of the north-facing model
        helper.assertTrue(shapeHas(north, 13, 8, 14) && !shapeHas(north, 8, 8, 2), "The Controller shape facing north is not open at the front");
        var east = controller.setValue(dimensionalflux.common.block.DimensionalControllerBlock.FACING, Direction.EAST).getShape(empty, BlockPos.ZERO);
        helper.assertTrue(shapeHas(east, 2, 8, 13) && !shapeHas(east, 14, 8, 8), "The Controller shape facing east is not turned");
        // The upper indicators are recessed into the front rail. The former light strip is gone.
        helper.assertTrue(shapeHas(north, 3.75, 14.25, 0.3915) && !shapeHas(north, 3.75, 14.25, 0.30)
                        && shapeHas(north, 4.25, 14.25, 0.30) && !shapeHas(north, 10, 15.1, 1.5),
                "The Controller shape does not follow the recessed front rail");
        helper.assertTrue(!shapeHas(north, 1.5, 8, 8), "The Controller sides are not open");

        for (var block : List.of(RegistryBlocks.DIMENSIONAL_CONTROLLER.get(), RegistryBlocks.DIMENSIONAL_BATTERY.get(),
                RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get())) {
            var pos = new BlockPos(2, 2, 2);
            helper.setBlock(pos, block);
            var state = helper.getBlockState(pos);
            var abs = helper.absolutePos(pos);
            var level = helper.getLevel();
            String name = block.getName().getString();
            helper.assertTrue(!net.minecraft.world.level.block.Block.isShapeFullBlock(state.getCollisionShape(level, abs)),
                    name + " still collides as a full block");
            for (Direction side : Direction.values()) {
                helper.assertTrue(state.isFaceSturdy(level, abs, side), name + " lost its sturdy " + side + " face");
            }
            helper.assertTrue(!state.propagatesSkylightDown(), name + " lets skylight through");
            helper.assertTrue(state.isRedstoneConductor(level, abs), name + " no longer conducts redstone");
        }
        var battery = RegistryBlocks.DIMENSIONAL_BATTERY.get().defaultBlockState().getShape(empty, BlockPos.ZERO);
        helper.assertTrue(shapeHas(battery, 1, 1, 1) && !shapeHas(battery, 0.1, 8, 8), "The Battery shape misses its corner brackets or covers its coils' gap");

        // the Tesla outline joins both halves and ends at the crystal
        var tesla = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState().getShape(empty, BlockPos.ZERO);
        helper.assertTrue(shapeHas(tesla, 8, 26.5, 8) && !shapeHas(tesla, 8, 28, 8) && !shapeHas(tesla, 2, 18, 2),
                "The Tesla Broadcaster outline does not follow its model");
        helper.succeed();
    }

    /** Whether the shape covers the point given in pixels of the block. */
    private static boolean shapeHas(net.minecraft.world.phys.shapes.VoxelShape shape, double x, double y, double z) {
        return shape.toAabbs().stream().anyMatch(box -> box.contains(x / 16, y / 16, z / 16));
    }

    /**
     * Requests about a device are honored only from the screen of that very device: a client with any Dimensional
     * Flux screen open cannot link, rename or set up another device elsewhere.
     */
    private static void deviceRequests(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortRequests"));
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Requests", 0x2F6FED, SecurityLevel.PUBLIC, "");
        var shown = new BlockPos(1, 2, 1);
        var other = new BlockPos(3, 2, 1);
        helper.setBlock(shown, RegistryBlocks.DIMENSIONAL_RECEIVER.get());
        helper.setBlock(other, RegistryBlocks.DIMENSIONAL_RECEIVER.get());
        var shownDevice = helper.getBlockEntity(shown, dimensionalflux.common.device.TileDimensionalDevice.class);
        var otherDevice = helper.getBlockEntity(other, dimensionalflux.common.device.TileDimensionalDevice.class);
        var menu = new dimensionalflux.common.connection.DimensionalMenu(77, player.getInventory(), shownDevice);
        player.containerMenu = menu;
        try {
            var context = (net.neoforged.neoforge.network.handling.IPayloadContext) java.lang.reflect.Proxy.newProxyInstance(
                    DimensionalFluxGameTests.class.getClassLoader(),
                    new Class<?>[]{net.neoforged.neoforge.network.handling.IPayloadContext.class},
                    (proxy, method, args) -> method.getName().equals("player") ? player : null);
            var handlers = Class.forName("dimensionalflux.network.ServerPayloads");
            var link = handlers.getDeclaredMethod("onLinkDevice", dimensionalflux.network.c2s.LinkDeviceRequest.class,
                    net.neoforged.neoforge.network.handling.IPayloadContext.class);
            var edit = handlers.getDeclaredMethod("onEditDevice", dimensionalflux.network.c2s.EditDeviceRequest.class,
                    net.neoforged.neoforge.network.handling.IPayloadContext.class);
            link.setAccessible(true);
            edit.setAccessible(true);
            var name = new net.minecraft.nbt.CompoundTag();
            name.putString(dimensionalflux.api.DimensionalConstants.CUSTOM_NAME, "Renamed");

            link.invoke(null, new dimensionalflux.network.c2s.LinkDeviceRequest(menu.containerId, helper.absolutePos(other),
                    network.getNetworkID(), ""), context);
            edit.invoke(null, new dimensionalflux.network.c2s.EditDeviceRequest(menu.containerId, helper.absolutePos(other), name), context);
            helper.assertTrue(!otherDevice.getNetwork().isValid(), "A device the screen does not show was linked");
            helper.assertTrue(otherDevice.getCustomName().isEmpty(), "A device the screen does not show was renamed");

            link.invoke(null, new dimensionalflux.network.c2s.LinkDeviceRequest(menu.containerId, helper.absolutePos(shown),
                    network.getNetworkID(), ""), context);
            edit.invoke(null, new dimensionalflux.network.c2s.EditDeviceRequest(menu.containerId, helper.absolutePos(shown), name), context);
            helper.assertTrue(shownDevice.getNetworkID() == network.getNetworkID(), "The device of the screen was not linked");
            helper.assertTrue(shownDevice.getCustomName().equals("Renamed"), "The device of the screen was not renamed");

            // a wrong token is refused even for the device of the screen
            name.putString(dimensionalflux.api.DimensionalConstants.CUSTOM_NAME, "Forged");
            edit.invoke(null, new dimensionalflux.network.c2s.EditDeviceRequest(menu.containerId + 1, helper.absolutePos(shown), name), context);
            helper.assertTrue(shownDevice.getCustomName().equals("Renamed"), "A request with a wrong token was applied");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            player.containerMenu = player.inventoryMenu;
            shownDevice.onPlayerClosed(player);
        }
        helper.succeed();
    }

    private static void mapColors(GameTestHelper helper) {
        var level = helper.getLevel();
        var block = new BlockPos(1, 2, 1);
        helper.setBlock(block, RegistryBlocks.DIMENSIONAL_BLOCK.get());
        helper.assertTrue(helper.getBlockState(block).getMapColor(level, helper.absolutePos(block)) == net.minecraft.world.level.material.MapColor.COLOR_PURPLE,
                "The Dimensional Block is not purple on maps");
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortMapper"));
        var pos = new BlockPos(3, 2, 3);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_CONTROLLER.get());
        var controller = helper.getBlockEntity(pos, dimensionalflux.common.device.TileDimensionalDevice.class);
        controller.setOwnerUUID(owner.getUUID());
        var abs = helper.absolutePos(pos);
        helper.assertTrue(helper.getBlockState(pos).getMapColor(level, abs) == net.minecraft.world.level.material.MapColor.COLOR_GRAY,
                "A device without a network is not grey on maps");
        var red = DimensionalNetworkData.getInstance().createNetwork(owner, "Map red", 0xB02E26, SecurityLevel.PUBLIC, "");
        controller.connect(red);
        var redColor = helper.getBlockState(pos).getMapColor(level, abs);
        controller.connect(DimensionalNetworkData.getInstance().createNetwork(owner, "Map blue", 0x3C44AA, SecurityLevel.PUBLIC, ""));
        var blueColor = helper.getBlockState(pos).getMapColor(level, abs);
        DimensionalFlux.LOGGER.info("VALIDATION map colors: red network -> {} ({}), blue network -> {} ({})",
                redColor.id, Integer.toHexString(redColor.col), blueColor.id, Integer.toHexString(blueColor.col));
        helper.assertTrue((redColor.col >> 16 & 255) > (redColor.col & 255) + 40, "A red network is not reddish on maps");
        helper.assertTrue((blueColor.col & 255) > (blueColor.col >> 16 & 255) + 40, "A blue network is not bluish on maps");
        helper.succeed();
    }

    /** Battery capacity and the device recipes set by the author on 2026-11-08, checked slot by slot. */
    private static void deviceRecipes(GameTestHelper helper) {
        helper.assertTrue(dimensionalflux.DimensionalConfig.batteryCapacity == 256_000_000L,
                "Battery capacity is " + dimensionalflux.DimensionalConfig.batteryCapacity);
        var recipes = helper.getLevel().getServer().getRecipeManager();
        expectGrid(helper, recipes, "dimensional_battery", new String[]{
                "dimensional_block", "dimensional_block", "dimensional_block",
                "minecraft:copper_block", "dimensional_core", "minecraft:copper_block",
                "dimensional_block", "dimensional_block", "dimensional_block"});
        expectGrid(helper, recipes, "dimensional_controller", new String[]{
                "dimensional_block", "minecraft:diamond_block", "dimensional_block",
                "minecraft:redstone_block", "dimensional_core", "minecraft:redstone_block",
                "dimensional_block", "dimensional_block", "dimensional_block"});
        expectGrid(helper, recipes, "dimensional_core", new String[]{
                "minecraft:copper_block", "minecraft:obsidian", "minecraft:copper_block",
                "minecraft:ender_eye", "dimensional_flux_shard", "minecraft:ender_eye",
                "minecraft:copper_block", "minecraft:obsidian", "minecraft:copper_block"});
        expectGrid(helper, recipes, "dimensional_configurator", new String[]{
                null, "dimensional_flux_shard", "dimensional_core",
                null, "minecraft:copper_block", "dimensional_flux_shard",
                "minecraft:copper_block", null, null});
        var core = recipes.byKey(ResourceKey.create(Registries.RECIPE, DimensionalFlux.location("dimensional_core")));
        helper.assertTrue(core.isPresent() && core.get().value() instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped
                && shaped.assemble(net.minecraft.world.item.crafting.CraftingInput.EMPTY).getCount() <= 1,
                "The Dimensional Core recipe makes more than one core");
        expectGrid(helper, recipes, "tesla_broadcaster", new String[]{
                "minecraft:copper_block", "minecraft:copper_block", "minecraft:copper_block",
                "dimensional_receiver", "minecraft:redstone_block", "dimensional_emitter",
                "dimensional_block", "dimensional_block", "dimensional_block"});
        helper.succeed();
    }

    private static void expectGrid(GameTestHelper helper, net.minecraft.world.item.crafting.RecipeManager recipes,
                                   String id, String[] grid) {
        var key = ResourceKey.create(Registries.RECIPE, DimensionalFlux.location(id));
        var holder = recipes.byKey(key);
        helper.assertTrue(holder.isPresent(), "Recipe missing: " + id);
        var items = new java.util.ArrayList<ItemStack>();
        for (String name : grid) {
            if (name == null) {
                items.add(ItemStack.EMPTY);
            } else {
                var itemId = name.contains(":") ? Identifier.parse(name) : DimensionalFlux.location(name);
                items.add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(itemId)));
            }
        }
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, items);
        var recipe = (net.minecraft.world.item.crafting.CraftingRecipe) holder.get().value();
        helper.assertTrue(recipe.matches(input, helper.getLevel()), "Recipe " + id + " does not match the expected grid");
        var result = recipe.assemble(input);
        helper.assertTrue(result.is(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(DimensionalFlux.location(id))),
                "Recipe " + id + " makes " + result);
    }

    /** The wand copies a device with its network color, clears on sneak-use in the air, and the admin wand is gone. */
    private static void configuratorWand(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(DimensionalFlux.location("admin_configurator")),
                "The admin configurator is still registered");
        var owner = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortWand"));
        var network = DimensionalNetworkData.getInstance().createNetwork(owner, "Wand source", 0x2A9D8F, SecurityLevel.PUBLIC, "");
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, RegistryBlocks.DIMENSIONAL_EMITTER.get());
        var plug = helper.getBlockEntity(pos, TileDimensionalEmitter.class);
        plug.setOwnerUUID(owner.getUUID());
        helper.runAfterDelay(2, () -> {
            plug.connect(network);
            var item = dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get();
            var stack = new ItemStack(item);
            owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            owner.setShiftKeyDown(true);
            var abs = helper.absolutePos(pos);
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs),
                    Direction.UP, abs, false);
            item.onItemUseFirst(stack, new net.minecraft.world.item.context.UseOnContext(owner,
                    net.minecraft.world.InteractionHand.MAIN_HAND, hit));
            var config = stack.get(DimensionalDataComponents.DIMENSIONAL_CONFIG);
            helper.assertTrue(config != null && config.networkId() == network.getNetworkID(), "The wand did not copy the device");
            var color = stack.get(DimensionalDataComponents.DIMENSIONAL_COLOR);
            helper.assertTrue(color != null && color.orElse(0) == (network.getNetworkColor() & 0xFFFFFF),
                    "The wand did not keep the network color");
            item.use(level, owner, net.minecraft.world.InteractionHand.MAIN_HAND);
            helper.assertTrue(!stack.has(DimensionalDataComponents.DIMENSIONAL_CONFIG) &&
                    !stack.has(DimensionalDataComponents.DIMENSIONAL_COLOR), "Sneak-use in the air did not clear the wand");
            owner.setShiftKeyDown(false);
            helper.succeed();
        });
    }

    private static void saturation(GameTestHelper helper) {
        helper.assertTrue(dimensionalflux.common.util.SaturatingMath.add(Long.MAX_VALUE, 5) == Long.MAX_VALUE, "Sum wrapped");
        helper.assertTrue(dimensionalflux.common.util.SaturatingMath.subtract(Long.MIN_VALUE + 1, 5) == Long.MIN_VALUE, "Difference wrapped");
        helper.assertTrue(dimensionalflux.common.util.SaturatingMath.add(10, -3) == 7, "Plain sum changed");
        helper.succeed();
    }

    /** Flux Dust is gone, the shard replaces it in every recipe, and both ores drop shards like diamond ore. */
    private static void shardRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(DimensionalFlux.location("flux_dust")),
                "Flux Dust is still registered");
        var shard = new ItemStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_FLUX_SHARD.get());
        var recipes = level.getServer().getRecipeManager();
        for (String id : List.of("dimensional_block", "dimensional_configurator", "dimensional_core")) {
            var key = ResourceKey.create(Registries.RECIPE, DimensionalFlux.location(id));
            var holder = recipes.byKey(key);
            helper.assertTrue(holder.isPresent(), "Recipe missing: " + id);
            boolean usesShard = holder.get().value().placementInfo().ingredients().stream().anyMatch(i -> i.test(shard));
            helper.assertTrue(usesShard, "Recipe does not use the shard: " + id);
        }
        var pickaxe = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        for (var ore : List.of(RegistryBlocks.FLUX_SHARD_ORE.get(), RegistryBlocks.DEEPSLATE_FLUX_SHARD_ORE.get())) {
            var drops = net.minecraft.world.level.block.Block.getDrops(ore.defaultBlockState(), level,
                    helper.absolutePos(new BlockPos(1, 2, 1)), null, null, pickaxe);
            long shards = drops.stream().filter(s -> s.is(shard.getItem())).mapToLong(ItemStack::getCount).sum();
            helper.assertTrue(shards == 1, "Ore dropped " + shards + " shards without Fortune: " + ore);
        }
        // Fortune III gives more than one shard often enough to show within a few tries
        var fortune = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
        var lucky = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        lucky.enchant(fortune, 3);
        long most = 0;
        for (int i = 0; i < 40; i++) {
            var drops = net.minecraft.world.level.block.Block.getDrops(RegistryBlocks.FLUX_SHARD_ORE.get().defaultBlockState(), level,
                    helper.absolutePos(new BlockPos(1, 2, 1)), null, null, lucky);
            most = Math.max(most, drops.stream().filter(st -> st.is(shard.getItem())).mapToLong(ItemStack::getCount).sum());
        }
        helper.assertTrue(most > 1, "Fortune III never dropped more than one shard in 40 tries");
        helper.succeed();
    }

    /** Block state of a Emitter or Receiver mounted on the neighbor in {@code mountSide}. */
    private static net.minecraft.world.level.block.state.BlockState mounted(net.minecraft.world.level.block.Block block, Direction mountSide) {
        return block.defaultBlockState().setValue(dimensionalflux.common.block.DimensionalConnectorBlock.FACING, mountSide.getOpposite());
    }

    /** Energy is exposed only on the mounting face. */
    private static void mountingFace(GameTestHelper helper) {
        var pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos, mounted(RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST));
        var level = helper.getLevel();
        var abs = helper.absolutePos(pos);
        helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, abs, (Direction) null) == null,
                "Emitter exposed an unsided energy handler");
        for (Direction d : Direction.values()) {
            var cap = level.getCapability(Capabilities.Energy.BLOCK, abs, d);
            if (d == Direction.WEST) {
                helper.assertTrue(cap != null, "Mounting face does not expose energy");
            } else {
                helper.assertTrue(cap == null, "Energy exposed on side " + d);
            }
        }
        helper.setBlock(pos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.WEST));
        helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, abs, (Direction) null) == null,
                "Receiver exposed an unsided energy handler");
        helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, abs, Direction.WEST) != null,
                "Receiver mounting-face capability was removed");
        helper.setBlock(pos, RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, abs, (Direction) null) == null,
                "Creative battery exposed an unsided energy handler");
        for (Direction face : Direction.values()) helper.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, abs, face) != null,
                "Creative battery lost its energy output on " + face);
        helper.succeed();
    }

    /** A Receiver reports activity only while it delivers energy on a network; an unlinked one stays idle. */
    private static void activeState(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortActive"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Active", 0x6444BA, SecurityLevel.PUBLIC, "");
        var sink = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        EMITTERS.put(helper.absolutePos(new BlockPos(5, 2, 2)), sink);
        helper.setBlock(new BlockPos(5, 2, 2), Blocks.FURNACE);
        helper.setBlock(new BlockPos(1, 2, 2), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 2, 2), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        var receiver = device(helper, new BlockPos(4, 2, 2), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), TileDimensionalReceiver.class, network, owner, 0, Long.MAX_VALUE / 4);
        // Simulate a Receiver saved with its active model before the transfer timer was reset.
        helper.setBlock(new BlockPos(4, 2, 4), mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST)
                .setValue(dimensionalflux.common.block.DimensionalConnectorBlock.ACTIVE, true));
        var idle = helper.getBlockEntity(new BlockPos(4, 2, 4), TileDimensionalReceiver.class);
        helper.runAfterDelay(20, () -> {
            EMITTERS.remove(helper.absolutePos(new BlockPos(5, 2, 2)));
            helper.assertTrue(receiver.isTransferring(), "Delivering Receiver is not active");
            helper.assertTrue(receiver.getBlockState().getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ACTIVE),
                    "Delivering Receiver block state is not active");
            helper.assertTrue(!idle.getBlockState().getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ACTIVE),
                    "Unlinked Receiver block state is active");
            helper.assertTrue(!idle.isTransferring(), "Unlinked Receiver reports activity");
            helper.setBlock(new BlockPos(5, 2, 2), Blocks.AIR);
        });
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(!receiver.isTransferring(), "Receiver still reports activity after its sink stopped");
            helper.assertTrue(!receiver.getBlockState().getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ACTIVE),
                    "Receiver did not return to the idle model after transfer stopped");
            helper.succeed();
        });
    }

    /**
     * With equal sharing explicitly enabled, the Tesla Broadcaster splits its limit between machines inside its area, ignores machines outside
     * it, and reaches them once the area grows.
     */
    private static void teslaArea(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortTesla"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Tesla", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        helper.setBlock(new BlockPos(6, 1, 6), lower);
        helper.setBlock(new BlockPos(6, 2, 6), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(new BlockPos(6, 1, 6), dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.uuid());
        tesla.getTransferHandler().setLimit(600);
        var sharing = new net.minecraft.nbt.CompoundTag();
        sharing.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.SHARE_EQUALLY, true);
        tesla.applySettings(sharing);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        BlockPos[] inside = {new BlockPos(3, 1, 6), new BlockPos(9, 1, 6)}; // 3 blocks away
        BlockPos outside = new BlockPos(11, 1, 6);                          // 5 blocks away, outside 9x9
        BlockPos sided = new BlockPos(6, 1, 9);                             // accepts only from below
        var sinks = new SimpleEnergyHandler[4];
        BlockPos[] all = {inside[0], inside[1], outside, sided};
        for (int i = 0; i < 4; i++) {
            sinks[i] = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
            EMITTERS.put(helper.absolutePos(all[i]), sinks[i]);
            helper.setBlock(all[i], i == 3 ? Blocks.BLAST_FURNACE : Blocks.FURNACE);
        }
        long[] base = new long[2];
        helper.runAfterDelay(40, () -> {
            base[0] = sinks[0].getAmountAsLong();
            base[1] = sinks[1].getAmountAsLong();
        });
        helper.runAfterDelay(80, () -> {
            long a = sinks[0].getAmountAsLong() - base[0], b = sinks[1].getAmountAsLong() - base[1];
            DimensionalFlux.LOGGER.info("VALIDATION tesla split: a={} b={} outside={} area={}", a, b,
                    sinks[2].getAmountAsLong(), tesla.getAreaSize());
            helper.assertTrue(a > 0 && b > 0, "Machines inside the area got no energy");
            helper.assertTrue(Math.abs(a - b) <= 40 * 2, "Energy was not split equally: " + a + " vs " + b);
            helper.assertTrue(a + b <= 600L * 40, "Broadcaster exceeded its limit");
            helper.assertTrue(sinks[2].getAmountAsLong() == 0, "Machine outside the area received energy");
            helper.assertTrue(sinks[3].getAmountAsLong() > 0, "Machine that accepts energy on one face only got nothing");
            helper.assertTrue(tesla.getBlockState().getValue(dimensionalflux.common.block.DimensionalConnectorBlock.ACTIVE),
                    "Broadcaster is not active while delivering");
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putInt(dimensionalflux.common.device.TileTeslaBroadcaster.AREA_SIZE, 11);
            tesla.applySettings(tag);
        });
        helper.runAfterDelay(130, () -> {
            for (BlockPos pos : all) EMITTERS.remove(helper.absolutePos(pos));
            helper.assertTrue(tesla.getAreaSize() == 11, "Area did not grow to 11");
            helper.assertTrue(sinks[2].getAmountAsLong() > 0, "Machine inside the grown area got no energy");
            helper.succeed();
        });
    }

    /**
     * Moving the area along X keeps the broadcaster inside: at the largest offset the broadcaster sits on the west
     * border, so a machine 8 blocks east is covered and one 1 block west is not. Offsets are clamped to the size.
     */
    private static void teslaOffset(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortOffset"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Offset", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(3, 1, 6);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.uuid());
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt(dimensionalflux.common.device.TileTeslaBroadcaster.AREA_OFFSET[0], 99);
        tesla.applySettings(tag);
        helper.assertTrue(tesla.getOffset(0) == 4, "Offset was not clamped to 4 for a 9 block area: " + tesla.getOffset(0));
        BlockPos east = tpos.offset(8, 0, 0), west = tpos.offset(-1, 0, 0);
        var sinkEast = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        var sinkWest = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        EMITTERS.put(helper.absolutePos(east), sinkEast);
        EMITTERS.put(helper.absolutePos(west), sinkWest);
        helper.setBlock(east, Blocks.FURNACE);
        helper.setBlock(west, Blocks.FURNACE);
        helper.runAfterDelay(60, () -> {
            EMITTERS.remove(helper.absolutePos(east));
            EMITTERS.remove(helper.absolutePos(west));
            var min = tesla.getAreaMin();
            helper.assertTrue(min.getX() == helper.absolutePos(tpos).getX(), "Broadcaster is not on the west border");
            helper.assertTrue(sinkEast.getAmountAsLong() > 0, "Machine 8 blocks east, inside the moved area, got no energy");
            helper.assertTrue(sinkWest.getAmountAsLong() == 0, "Machine west of the moved area received energy");
            var shrink = new net.minecraft.nbt.CompoundTag();
            shrink.putInt(dimensionalflux.common.device.TileTeslaBroadcaster.AREA_SIZE, 9);
            shrink.putInt(dimensionalflux.common.device.TileTeslaBroadcaster.AREA_OFFSET[1], -99);
            tesla.applySettings(shrink);
            helper.assertTrue(tesla.getOffset(1) == -4, "Y offset was not clamped to -4: " + tesla.getOffset(1));
            helper.succeed();
        });
    }

    /**
     * The area preview lists the machines that accept energy within the largest reach of the broadcaster, also on
     * a single face and outside the current area, and leaves out blocks without energy and Dimensional Flux devices.
     */
    private static void teslaPreview(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortPreview"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Preview", 0x6444BA, SecurityLevel.PUBLIC, "");
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(6, 1, 6);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        BlockPos near = new BlockPos(6, 1, 3), sided = new BlockPos(8, 1, 8), far = new BlockPos(6, 1, 6 + 20);
        BlockPos chest = new BlockPos(4, 1, 6), emitter = new BlockPos(2, 1, 1);
        for (BlockPos pos : List.of(near, sided, far)) {
            EMITTERS.put(helper.absolutePos(pos), new SimpleEnergyHandler(10000, 500, 0));
        }
        helper.setBlock(near, Blocks.FURNACE);
        helper.setBlock(sided, Blocks.BLAST_FURNACE);
        helper.setBlock(far, Blocks.FURNACE);
        helper.setBlock(chest, Blocks.CHEST);
        device(helper, emitter, RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, 1000);
        helper.runAfterDelay(2, () -> {
            var found = new java.util.HashSet<BlockPos>();
            for (var be : tesla.findMachinesInReach()) found.add(be.getBlockPos());
            for (BlockPos pos : List.of(near, sided, far)) EMITTERS.remove(helper.absolutePos(pos));
            DimensionalFlux.LOGGER.info("VALIDATION tesla preview: {} machines in reach", found.size());
            helper.assertTrue(TileTeslaBroadcaster_MAX_REACH() == 31, "Largest reach is not 31 blocks");
            helper.assertTrue(found.contains(helper.absolutePos(near)), "Machine inside the area is missing");
            helper.assertTrue(found.contains(helper.absolutePos(sided)), "Machine that accepts energy on one face is missing");
            helper.assertTrue(found.contains(helper.absolutePos(far)), "Machine within reach but outside the area is missing");
            helper.assertTrue(!found.contains(helper.absolutePos(chest)), "Chest without energy was listed");
            helper.assertTrue(!found.contains(helper.absolutePos(emitter)), "Dimensional Flux device was listed");
            helper.assertTrue(!found.contains(helper.absolutePos(tpos)), "Broadcaster listed itself");
            helper.succeed();
        });
    }

    private static int TileTeslaBroadcaster_MAX_REACH() {
        return dimensionalflux.common.device.TileTeslaBroadcaster.maxReach();
    }

    /**
     * Hide Block makes a device invisible (both halves of the Tesla Broadcaster) while it keeps its shape, so it can
     * still be targeted, and showing it again restores the model.
     */
    private static void hideBlock(GameTestHelper helper) {
        var hidden = dimensionalflux.common.block.DimensionalDeviceBlock.HIDDEN;
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(4, 1, 4);
        helper.assertTrue(!lower.getValue(hidden), "Devices are hidden by default");
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putBoolean(dimensionalflux.common.device.TileDimensionalDevice.HIDDEN_KEY, true);
        tesla.applySettings(tag);
        var level = helper.getLevel();
        var lowerState = level.getBlockState(helper.absolutePos(tpos));
        var upperState = level.getBlockState(helper.absolutePos(tpos.above()));
        helper.assertTrue(lowerState.getValue(hidden) && upperState.getValue(hidden), "Both halves did not hide");
        helper.assertTrue(lowerState.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE,
                "Hidden broadcaster is still drawn");
        helper.assertTrue(!lowerState.getShape(level, helper.absolutePos(tpos)).isEmpty(),
                "Hidden broadcaster lost its shape");
        helper.assertTrue(tesla.isHidden(), "Device does not report itself hidden");
        var receiverPos = new BlockPos(1, 1, 1);
        helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.NORTH));
        var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
        receiver.applySettings(tag);
        helper.assertTrue(receiver.isHidden(), "Receiver did not hide");
        var show = new net.minecraft.nbt.CompoundTag();
        show.putBoolean(dimensionalflux.common.device.TileDimensionalDevice.HIDDEN_KEY, false);
        tesla.applySettings(show);
        helper.assertTrue(!level.getBlockState(helper.absolutePos(tpos.above())).getValue(hidden) &&
                level.getBlockState(helper.absolutePos(tpos)).getRenderShape() ==
                        net.minecraft.world.level.block.RenderShape.MODEL, "Broadcaster did not show again");
        helper.succeed();
    }

    /**
     * A machine switched off in the Tesla machine list stops receiving energy and leaves the attached machines the
     * network connections list shows, while the other machine keeps both. A Receiver lists the machine it is
     * mounted on.
     */
    private static void teslaTargets(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortTargets"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Targets", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(6, 1, 6);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.uuid());
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        BlockPos kept = new BlockPos(4, 1, 6), off = new BlockPos(8, 1, 6);
        var sinkKept = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        var sinkOff = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 500, 0);
        EMITTERS.put(helper.absolutePos(kept), sinkKept);
        EMITTERS.put(helper.absolutePos(off), sinkOff);
        helper.setBlock(kept, Blocks.FURNACE);
        helper.setBlock(off, Blocks.FURNACE);
        var toggle = new net.minecraft.nbt.CompoundTag();
        toggle.putLong(dimensionalflux.common.device.TileTeslaBroadcaster.TOGGLE_TARGET, helper.absolutePos(off).asLong());
        tesla.applySettings(toggle);
        helper.assertTrue(!tesla.isTargetEnabled(helper.absolutePos(off)), "Machine was not switched off");
        // a Receiver mounted on a furnace lists that furnace
        BlockPos furnace = new BlockPos(3, 1, 9), receiverPos = new BlockPos(3, 1, 8);
        helper.setBlock(furnace, Blocks.FURNACE);
        EMITTERS.put(helper.absolutePos(furnace), new SimpleEnergyHandler(100_000, 1000, 0));
        helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.SOUTH));
        var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
        helper.runAfterDelay(60, () -> {
            EMITTERS.remove(helper.absolutePos(kept));
            EMITTERS.remove(helper.absolutePos(off));
            helper.assertTrue(sinkKept.getAmountAsLong() > 0, "Machine left on got no energy");
            helper.assertTrue(sinkOff.getAmountAsLong() == 0, "Machine switched off received energy");
            var attached = tesla.attachedMachines();
            boolean listsKept = false, listsOff = false;
            for (var e : attached) {
                listsKept |= e.pos().equals(helper.absolutePos(kept));
                listsOff |= e.pos().equals(helper.absolutePos(off));
            }
            DimensionalFlux.LOGGER.info("VALIDATION tesla attached: {}", attached);
            // machines can be named; the name travels with the connections list and an empty name restores it
            helper.assertTrue(tesla.renameMachine(helper.absolutePos(kept), "Kitchen furnace"), "Broadcaster refused a machine name");
            helper.assertTrue(!tesla.renameMachine(helper.absolutePos(kept).offset(100, 0, 0), "Far"), "Broadcaster named a machine out of reach");
            var namedList = tesla.attachedMachines();
            helper.assertTrue(namedList.stream().anyMatch(e -> e.customName().equals("Kitchen furnace")),
                    "Machine name missing from the connections list: " + namedList);
            var savedOutput = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                    net.minecraft.util.ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
            tesla.saveWithoutMetadata(savedOutput);
            var saved = savedOutput.buildResult();
            helper.assertTrue(saved.getListOrEmpty("machine_names").size() == 1, "Machine name is not saved: " + saved);
            helper.assertTrue(receiver.renameMachine(helper.absolutePos(furnace), "Smelter"), "Receiver refused its machine name");
            helper.assertTrue(!receiver.renameMachine(helper.absolutePos(kept), "Other"), "Receiver named a machine it is not on");
            helper.assertTrue(listsKept && !listsOff, "Broadcaster connections list is wrong: " + attached);
            var rlist = receiver.attachedMachines();
            helper.assertTrue(rlist.size() == 1 && rlist.getFirst().item().toString().equals("minecraft:furnace"),
                    "Receiver does not list its machine: " + rlist);
            helper.succeed();
        });
    }

    /**
     * The broadcaster lists inputs only: an empty input and a full input-only machine count, a source that gives
     * energy out (an output port or a generator) does not. Port names take the role of the machine.
     */
    private static void teslaInputs(GameTestHelper helper) {
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(6, 1, 6);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        BlockPos empty = new BlockPos(4, 1, 6), full = new BlockPos(8, 1, 6), source = new BlockPos(6, 1, 4);
        EMITTERS.put(helper.absolutePos(empty), new SimpleEnergyHandler(1000, 500, 0, 0));
        EMITTERS.put(helper.absolutePos(full), new SimpleEnergyHandler(1000, 500, 0, 1000));
        EMITTERS.put(helper.absolutePos(source), new SimpleEnergyHandler(1000, 0, 500, 800));
        for (BlockPos pos : List.of(empty, full, source)) helper.setBlock(pos, Blocks.FURNACE);
        helper.runAfterDelay(2, () -> {
            var found = new java.util.HashSet<BlockPos>();
            for (var be : tesla.findMachinesInReach()) found.add(be.getBlockPos());
            for (BlockPos pos : List.of(empty, full, source)) EMITTERS.remove(helper.absolutePos(pos));
            helper.assertTrue(found.contains(helper.absolutePos(empty)), "Empty input is missing");
            helper.assertTrue(found.contains(helper.absolutePos(full)), "Full input-only machine is missing");
            helper.assertTrue(!found.contains(helper.absolutePos(source)), "Energy source was listed as a target");
            helper.assertTrue(dimensionalflux.common.util.NetworkNames.withRole("Battery Energy Port", true)
                    .equals("Battery Energy Input"), "Port name did not take the input role");
            helper.assertTrue(dimensionalflux.common.util.NetworkNames.withRole("Battery Energy Port", false)
                    .equals("Battery Energy Output"), "Port name did not take the output role");
            helper.assertTrue(dimensionalflux.common.util.NetworkNames.withRole("Electric Furnace", true)
                    .equals("Electric Furnace"), "A name without a port changed");
            helper.succeed();
        });
    }

    /**
     * The edit window of a broadcaster machine: a machine with a higher priority is served first, a machine with its own limit gets
     * no more than it, and switching it off stops it; on a Receiver row the name goes to the machine and the
     * settings to the Receiver.
     */
    private static void machineEdit(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "PortEdit"));
        var owner = new ServerPlayerRef(player.getUUID());
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "Edit", 0x6444BA, SecurityLevel.PUBLIC, "");
        helper.setBlock(new BlockPos(1, 1, 1), RegistryBlocks.CREATIVE_DIMENSIONAL_BATTERY.get());
        device(helper, new BlockPos(2, 1, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), TileDimensionalEmitter.class, network, owner, 0, Long.MAX_VALUE / 4);
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        BlockPos tpos = new BlockPos(6, 1, 6);
        helper.setBlock(tpos, lower);
        helper.setBlock(tpos.above(), lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var tesla = helper.getBlockEntity(tpos, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        tesla.setOwnerUUID(owner.uuid());
        tesla.getTransferHandler().setLimit(300);
        helper.assertTrue(tesla.connect(network), "Broadcaster did not link");
        BlockPos first = new BlockPos(4, 1, 6), capped = new BlockPos(8, 1, 6), off = new BlockPos(6, 1, 4);
        var sFirst = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 1000, 0);
        var sCapped = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 1000, 0);
        var sOff = new SimpleEnergyHandler(Integer.MAX_VALUE / 2, 1000, 0);
        EMITTERS.put(helper.absolutePos(first), sFirst);
        EMITTERS.put(helper.absolutePos(capped), sCapped);
        EMITTERS.put(helper.absolutePos(off), sOff);
        for (BlockPos pos : List.of(first, capped, off)) helper.setBlock(pos, Blocks.FURNACE);
        var c = new net.minecraft.nbt.CompoundTag();
        c.putInt(dimensionalflux.api.DimensionalConstants.PRIORITY, 5);
        helper.assertTrue(tesla.editMachine(helper.absolutePos(first), c), "Broadcaster refused a machine edit");
        var limit = new net.minecraft.nbt.CompoundTag();
        limit.putLong(dimensionalflux.api.DimensionalConstants.LIMIT, 40);
        limit.putBoolean(dimensionalflux.api.DimensionalConstants.DISABLE_LIMIT, false);
        limit.putString(dimensionalflux.common.device.TileDimensionalDevice.MACHINE_NAME_KEY, "Capped");
        tesla.editMachine(helper.absolutePos(capped), limit);
        var stop = new net.minecraft.nbt.CompoundTag();
        stop.putBoolean(dimensionalflux.common.device.TileTeslaBroadcaster.TARGET_ENABLED, false);
        tesla.editMachine(helper.absolutePos(off), stop);
        // a Receiver row: the name goes to the machine, the priority to the Receiver
        BlockPos furnace = new BlockPos(3, 1, 9), receiverPos = new BlockPos(3, 1, 8);
        helper.setBlock(furnace, Blocks.FURNACE);
        EMITTERS.put(helper.absolutePos(furnace), new SimpleEnergyHandler(100_000, 1000, 0));
        helper.setBlock(receiverPos, mounted(RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.SOUTH));
        var receiver = helper.getBlockEntity(receiverPos, TileDimensionalReceiver.class);
        var rtag = new net.minecraft.nbt.CompoundTag();
        rtag.putString(dimensionalflux.common.device.TileDimensionalDevice.MACHINE_NAME_KEY, "Smelter");
        rtag.putInt(dimensionalflux.api.DimensionalConstants.PRIORITY, 7);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(receiver.editMachine(helper.absolutePos(furnace), rtag), "Receiver refused its machine edit");
        });
        long[] base = new long[2];
        helper.runAfterDelay(40, () -> {
            base[0] = sFirst.getAmountAsLong();
            base[1] = sCapped.getAmountAsLong();
        });
        helper.runAfterDelay(80, () -> {
            for (BlockPos pos : List.of(first, capped, off)) EMITTERS.remove(helper.absolutePos(pos));
            long a = sFirst.getAmountAsLong() - base[0], b = sCapped.getAmountAsLong() - base[1];
            DimensionalFlux.LOGGER.info("VALIDATION machine edit: first={} capped={} off={}", a, b, sOff.getAmountAsLong());
            helper.assertTrue(b <= 40L * 40, "Machine went over its own limit: " + b);
            helper.assertTrue(a >= b, "Higher-priority machine was not served first: " + a + " vs " + b);
            helper.assertTrue(sOff.getAmountAsLong() == 0, "Switched-off machine received energy");
            helper.assertTrue(tesla.getMachineName(helper.absolutePos(capped)).equals("Capped"), "Machine name not set");
            long[] firstHistory = tesla.getTransferHandler().getMachineHistory(helper.absolutePos(first));
            long[] cappedHistory = tesla.getTransferHandler().getMachineHistory(helper.absolutePos(capped));
            helper.assertTrue(firstHistory.length > 0 && cappedHistory.length > 0, "Machine histories were not collected on the server");
            helper.assertTrue(java.util.Arrays.stream(cappedHistory).allMatch(v -> v <= 40), "Machine history exceeds its committed rate cap");
            helper.assertTrue(java.util.Arrays.stream(firstHistory).max().orElse(0) > 0, "Powered machine history is empty");
            helper.assertTrue(network.getStatistics().history.input().length > 0 && network.getStatistics().energyOutput >= 0, "Network rate history was not recorded");
            helper.assertTrue(receiver.getRawPriority() == 7, "Receiver priority not set from its machine row: " + receiver.getRawPriority());
            helper.succeed();
        });
    }

    /** The Dimensional Configurator stays valid when held in the off-hand. */
    private static void offhandConfiguratorWorks(GameTestHelper helper) {
        var player = tester(helper, "OffhandCfg");
        var stack = new ItemStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack);
        var provider = new dimensionalflux.common.item.ItemDimensionalConfigurator.Provider(stack);
        var menu = new dimensionalflux.common.connection.DimensionalMenu(1, player.getInventory(), provider);
        helper.assertTrue(menu.stillValid(player), "Off-hand configurator menu was rejected by stillValid");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        helper.assertTrue(!menu.stillValid(player), "Menu stayed valid after removing the configurator from off-hand");
        helper.succeed();
    }

    /** Configure-mode Configurator copies from and pastes onto the upper half of a Tesla Broadcaster. */
    private static void teslaUpperHalfConfigureCopyPaste(GameTestHelper helper) {
        var player = tester(helper, "TeslaUpperCfg");
        var network = DimensionalNetworkData.getInstance().createNetwork(player, "TeslaCfgNet", 0x6444BA, SecurityLevel.PUBLIC, "");
        var lower = RegistryBlocks.TESLA_BROADCASTER.get().defaultBlockState();
        var upper = lower.setValue(dimensionalflux.common.block.TeslaBroadcasterBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
        BlockPos a = new BlockPos(3, 1, 3), b = new BlockPos(7, 1, 3);
        helper.setBlock(a, lower);
        helper.setBlock(a.above(), upper);
        helper.setBlock(b, lower);
        helper.setBlock(b.above(), upper);
        var teslaA = helper.getBlockEntity(a, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        var teslaB = helper.getBlockEntity(b, dimensionalflux.common.device.TileTeslaBroadcaster.class);
        teslaA.setOwnerUUID(player.getUUID());
        teslaB.setOwnerUUID(player.getUUID());
        helper.assertTrue(teslaA.connect(network), "Tesla A did not link");
        teslaA.getTransferHandler().setPriority(42);
        teslaA.getTransferHandler().setLimit(12_345L);
        var nameTag = new net.minecraft.nbt.CompoundTag();
        nameTag.putString(dimensionalflux.api.DimensionalConstants.CUSTOM_NAME, "SourceTesla");
        teslaA.applySettings(nameTag);

        ItemStack wand = new ItemStack(dimensionalflux.register.RegistryItems.DIMENSIONAL_CONFIGURATOR.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, wand);
        player.setShiftKeyDown(true);
        var hitA = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(helper.absolutePos(a.above())),
                Direction.NORTH, helper.absolutePos(a.above()), false);
        var ctxA = new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hitA);
        var copyResult = wand.getItem().onItemUseFirst(wand, ctxA);
        helper.assertTrue(copyResult.consumesAction(), "Copy on Tesla upper half did not succeed: " + copyResult);
        helper.assertTrue(dimensionalflux.common.item.ItemDimensionalConfigurator.hasConfig(wand),
                "Configurator did not capture settings from Tesla upper half");

        player.setShiftKeyDown(false);
        var hitB = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(helper.absolutePos(b.above())),
                Direction.NORTH, helper.absolutePos(b.above()), false);
        var ctxB = new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hitB);
        var pasteResult = wand.getItem().onItemUseFirst(wand, ctxB);
        helper.assertTrue(pasteResult.consumesAction(), "Paste on Tesla upper half did not succeed: " + pasteResult);
        helper.assertTrue(teslaB.getRawPriority() == 42 && teslaB.getTransferHandler().getLimit() == 12_345L
                        && teslaB.getCustomName().equals("SourceTesla")
                        && teslaB.getNetworkID() == network.getNetworkID(),
                "Paste on Tesla upper half did not apply settings: prio=" + teslaB.getRawPriority()
                        + " limit=" + teslaB.getTransferHandler().getLimit()
                        + " name=" + teslaB.getCustomName() + " net=" + teslaB.getNetworkID());
        helper.succeed();
    }

    /** Loop detection includes backup network edges: A (backup B) -> C and C -> B forms a loop. */
    private static void backupBridgeLoopDetected(GameTestHelper helper) {
        var player = tester(helper, "BackupLoopTest");
        var data = DimensionalNetworkData.getInstance();
        var netA = data.createNetwork(player, "BackupLoopA", 0xFF0000, SecurityLevel.PUBLIC, "");
        var netB = data.createNetwork(player, "BackupLoopB", 0x00FF00, SecurityLevel.PUBLIC, "");
        var netC = data.createNetwork(player, "BackupLoopC", 0x0000FF, SecurityLevel.PUBLIC, "");
        // Bridge 1: Receiver on A (with backup B) mounted base-to-base with Emitter on C
        connector(helper, new BlockPos(2, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, netC);
        var recvA = connector(helper, new BlockPos(1, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, netA);
        var backupTag = new net.minecraft.nbt.CompoundTag();
        backupTag.putInt(dimensionalflux.api.DimensionalConstants.BACKUP_NETWORK, netB.getNetworkID());
        recvA.applySettings(backupTag);
        // Bridge 2: Receiver on C mounted base-to-base with Emitter on B
        connector(helper, new BlockPos(6, 2, 1), RegistryBlocks.DIMENSIONAL_EMITTER.get(), Direction.WEST,
                TileDimensionalEmitter.class, player, netB);
        var recvC = connector(helper, new BlockPos(5, 2, 1), RegistryBlocks.DIMENSIONAL_RECEIVER.get(), Direction.EAST,
                TileDimensionalReceiver.class, player, netC);
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(recvA.getBridgeState() == TileDimensionalReceiver.BRIDGE_LOOP
                            && recvC.getBridgeState() == TileDimensionalReceiver.BRIDGE_LOOP,
                    "Backup bridge loop was not detected: recvA=" + recvA.getBridgeState()
                            + " recvC=" + recvC.getBridgeState());
            releaseMachines(helper);
            helper.succeed();
        });
    }

    /** When batteryCapacity is temporarily 0, editing a battery limit does not permanently clamp it to 0. */
    private static void batteryZeroCapacityLimitClamp(GameTestHelper helper) {
        var before = dimensionalflux.DimensionalConfig.overrides();
        try {
            dimensionalflux.DimensionalConfig.setOverrides(Map.of("energy.batteryCapacity", 0));
            var battery = new dimensionalflux.common.device.DimensionalBatteryHandler();
            battery.setLimit(50_000L);
            helper.assertTrue(battery.getLimit() == 50_000L,
                    "Battery limit was clamped to " + battery.getLimit() + " when batteryCapacity=0");
        } finally {
            dimensionalflux.DimensionalConfig.setOverrides(before);
        }
        helper.succeed();
    }

    /** Encrypted passwords are stored as salted PBKDF2 hashes, and legacy plaintext saves migrate on load. */
    private static void passwordHashAndLegacyMigration(GameTestHelper helper) {
        var owner = tester(helper, "PwdOwner");
        var guest = tester(helper, "PwdGuest");
        var net = (dimensionalflux.common.connection.ServerDimensionalNetwork) DimensionalNetworkData.getInstance()
                .createNetwork(owner, "HashedNet", 0x3366FF, SecurityLevel.ENCRYPTED, "secret123");
        var saved = net.toSave();
        helper.assertTrue(saved.password().startsWith("pbkdf2$") && !saved.password().contains("secret123"),
                "Password was not stored as a PBKDF2 hash: " + saved.password());
        helper.assertTrue(net.canPlayerAccess(guest, "secret123"), "Correct password was rejected");
        helper.assertTrue(!net.canPlayerAccess(guest, "wrong"), "Wrong password was accepted");

        var legacy = new dimensionalflux.common.connection.NetworkSave(
                saved.id(), saved.name(), saved.color(), saved.owner(), saved.security(),
                saved.alerts(), saved.wirelessMode(), saved.wirelessLimit(), saved.sharedTeam(),
                "oldpass", saved.members(), saved.connections(), saved.passwordLinks(),
                saved.revokedLinks(), saved.scoreboardTeam(), saved.shareByDemand());
        var migrated = dimensionalflux.common.connection.ServerDimensionalNetwork.fromSave(legacy);
        helper.assertTrue(migrated.toSave().password().startsWith("pbkdf2$")
                        && !migrated.toSave().password().contains("oldpass"),
                "Legacy plaintext password was not migrated on load: " + migrated.toSave().password());
        helper.assertTrue(migrated.canPlayerAccess(guest, "oldpass"), "Migrated legacy password was rejected");
        helper.assertTrue(!migrated.canPlayerAccess(guest, "secret123"), "Old hash remained active after legacy load");
        helper.succeed();
    }
}
