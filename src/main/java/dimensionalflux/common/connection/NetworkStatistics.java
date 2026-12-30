package dimensionalflux.common.connection;

import dimensionalflux.api.device.DimensionalDeviceType;
import dimensionalflux.common.util.SaturatingMath;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.common.integration.MultiblockCompat;

import net.minecraft.world.level.block.entity.BlockEntity;
import dimensionalflux.common.device.TileDimensionalDevice;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class NetworkStatistics {

    public static final int CHANGE_COUNT = 60;
    public static final int EMITTER_ACTIVE = 1;
    public static final int RECEIVER_ACTIVE = 1 << 1;
    public static final int TESLA_ACTIVE = 1 << 2;
    public static final int BATTERY_CHARGING = 1 << 3;
    public static final int BATTERY_DISCHARGING = 1 << 4;
    private static final int ACTIVITY_HOLD_TICKS = 20;

    private final DimensionalNetwork network;

    private int timer;

    public int emitterCount;
    public int receiverCount;
    public int controllerCount;
    public int batteryCount;

    public long energyInput;
    public long energyOutput;

    public final dimensionalflux.common.util.TransferHistory history = new dimensionalflux.common.util.TransferHistory(CHANGE_COUNT);
    /** One-second samples of the last hour, for the hourly average; kept on the server only. */
    private final dimensionalflux.common.util.TransferHistory hourHistory = new dimensionalflux.common.util.TransferHistory(3600);

    /** Moving averages of the completed one-second samples of the last minute and the last hour, in FE/t. */
    public long minuteInput, minuteOutput, hourInput, hourOutput;

    /** Demand the network could not cover, sampled like the transfers; kept on the server only. */
    private final dimensionalflux.common.util.TransferHistory unmetHistory = new dimensionalflux.common.util.TransferHistory(CHANGE_COUNT);
    private long mUnmet;

    // The alert timings come from the server settings (networks.alertShortfallSeconds, alertReserveSeconds and
    // alertCooldownSeconds): 30 seconds of shortfall, a reserve of at most 2 minutes, one alert every 5 minutes.
    private int mOverSeconds;
    /** Whether the consumption of the last minute is above the generation, whether or not alerts are on. */
    public boolean deficit;
    public long reserveSeconds;

    public boolean isReserveLow() {
        return deficit && reserveSeconds <= dimensionalflux.DimensionalConfig.alertReserveSeconds;
    }

    public String reserveTime() {
        long seconds = reserveSeconds % 60;
        return reserveSeconds / 60 + (seconds < 10 ? ":0" : ":") + seconds;
    }
    private int mSecondsSinceAlert = dimensionalflux.DimensionalConfig.alertCooldownSeconds;

    /** Seconds over which the reserve estimate averages how fast the stored energy falls. */
    public static final int DRAIN_WINDOW_SECONDS = 20;
    /** The stored energy at each of the last seconds of the current deficit, oldest first in ring order. */
    private final long[] mStoredSamples = new long[DRAIN_WINDOW_SECONDS + 1];
    private int mStoredCount;
    private int mStoredNext;

    /** How many machines each ranking keeps. */
    public static final int RANKING_SIZE = 10;
    public static final String INVENTORY_CONSUMPTION = "gui.dimensionalflux.stats.inventory_consumption";
    public static final int[] RANKING_MINUTES = RankingHistory.MINUTES;

    /** A machine and its amount, in FE/t for the current ranking or total FE for a period. */
    public record RankEntry(String item, String name, String custom, long rate, java.util.Optional<java.util.UUID> player) {
        public RankEntry(String item, String name, String custom, long rate) {
            this(item, name, custom, rate, java.util.Optional.empty());
        }

        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, RankEntry> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, RankEntry::item,
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, RankEntry::name,
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8, RankEntry::custom,
                        net.minecraft.network.codec.ByteBufCodecs.LONG, RankEntry::rate,
                        net.minecraft.network.codec.ByteBufCodecs.optional(net.minecraft.core.UUIDUtil.STREAM_CODEC), RankEntry::player,
                        RankEntry::new);

        RankEntry withAmount(long amount) {
            return new RankEntry(item, name, custom, amount, player);
        }
    }

    /** The machines that generate the most energy for the network and those that consume the most, highest first. */
    public java.util.List<RankEntry> topGeneration = java.util.List.of(), topConsumption = java.util.List.of();

    private static final class TeslaSample {
        final TileTeslaBroadcaster tesla;
        long energy;

        TeslaSample(TileTeslaBroadcaster tesla) {
            this.tesla = tesla;
        }
    }

    private final RankingHistory mRankingHistory = new RankingHistory();
    /** Energy each connector moved over the ranking period, without boxing a value per device and tick. */
    private final it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap<TileDimensionalDevice> mConnectorEnergy =
            new it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap<>();
    private final Map<BlockEntity, TeslaSample> mTeslaEnergy = new IdentityHashMap<>();
    private final Map<Integer, List<RankEntry>> mHistoricalGeneration = new HashMap<>();
    private final Map<Integer, List<RankEntry>> mHistoricalConsumption = new HashMap<>();
    private int mRecordedSeconds;
    private final Map<java.util.UUID, InventorySample> mInventoryEnergy = new HashMap<>();

    private static final class InventorySample {
        String name;
        long energy;
    }

    public int recordedRankingSeconds() {
        return mRecordedSeconds;
    }

    public List<RankEntry> ranking(boolean generating, int minutes) {
        if (minutes == 0) return generating ? topGeneration : topConsumption;
        return (generating ? mHistoricalGeneration : mHistoricalConsumption).getOrDefault(minutes, List.of());
    }

    public void recordTeslaConsumption(TileTeslaBroadcaster tesla, BlockEntity machine, long energy) {
        if (energy <= 0) return;
        var sample = mTeslaEnergy.computeIfAbsent(machine, unused -> new TeslaSample(tesla));
        sample.energy = SaturatingMath.add(sample.energy, energy);
    }

    /** Counts energy actually accepted by items, excluding demand simulations. */
    public void recordInventoryConsumption(net.minecraft.server.level.ServerPlayer player, long energy) {
        if (energy <= 0) return;
        var sample = mInventoryEnergy.computeIfAbsent(player.getUUID(), unused -> new InventorySample());
        sample.name = player.getGameProfile().name();
        sample.energy = SaturatingMath.add(sample.energy, energy);
    }

    /** Energy given to devices that use this network as their backup, counted as consumption in the next sample. */
    private long mBackupEnergy;

    public void recordBackupSupply(long energy) {
        mBackupEnergy = SaturatingMath.add(mBackupEnergy, energy);
    }

    public long totalBuffer;
    public long bufferCapacity;
    public long totalEnergy;

    public int averageTickMicro;
    private long runningTotalNano;

    private long startNanoTime;
    private int mActivityTicks;
    private long mTick;
    private long mEmitterUntil, mReceiverUntil, mTeslaUntil, mBatteryUntil;
    private int mBatteryActivity;

    public NetworkStatistics(DimensionalNetwork network) {
        this.network = network;
    }

    public void startProfiling() {
        startNanoTime = System.nanoTime();
        mTick++;
    }

    /** A device transfer keeps its lens blinking long enough to show a complete pulse. */
    void recordDeviceActivity(DimensionalDeviceType type) {
        long until = mTick + ACTIVITY_HOLD_TICKS;
        switch (type) {
            case EMITTER -> mEmitterUntil = until;
            case RECEIVER -> mReceiverUntil = until;
            case BROADCASTER -> mTeslaUntil = until;
            default -> { }
        }
    }

    void recordBatteryActivity(int direction) {
        mBatteryActivity = direction < 0 ? BATTERY_DISCHARGING : BATTERY_CHARGING;
        mBatteryUntil = mTick + ACTIVITY_HOLD_TICKS;
    }

    public int deviceActivity() {
        int activity = 0;
        if (mTick < mEmitterUntil) activity |= EMITTER_ACTIVE;
        if (mTick < mReceiverUntil) activity |= RECEIVER_ACTIVE;
        if (mTick < mTeslaUntil) activity |= TESLA_ACTIVE;
        if (mTick < mBatteryUntil) activity |= mBatteryActivity;
        return activity;
    }

    public void stopProfiling() {
        long in = 0, out = 0;
        boolean batteryActive = false;
        for (TileDimensionalDevice device : network.getLogicalDevices(DimensionalNetwork.ANY)) {
            long change = device.getTransferChange();
            var type = device.getDeviceType();
            if (type.isStorage()) {
                batteryActive |= change != 0;
                continue;
            }
            if (change != 0) {
                recordDeviceActivity(type);
                if (type.isEmitter() || type == DimensionalDeviceType.RECEIVER) {
                    mConnectorEnergy.put(device, SaturatingMath.add(mConnectorEnergy.getLong(device), change));
                }
            }
            if (change > 0) in = SaturatingMath.add(in, change);
            else if (change < 0) out = SaturatingMath.add(out, change == Long.MIN_VALUE ? Long.MAX_VALUE : -change);
        }
        out = SaturatingMath.add(out, mBackupEnergy);
        if (in != 0 || out != 0 || batteryActive) {
            mActivityTicks = ACTIVITY_HOLD_TICKS;
        } else if (mActivityTicks > 0) {
            --mActivityTicks;
        }
        mBackupEnergy = 0;
        history.record(in, out);
        hourHistory.record(in, out);
        unmetHistory.record(mUnmet, 0);
        mUnmet = 0;
        runningTotalNano += System.nanoTime() - startNanoTime;
        if (++timer == 20) {
            timer = 0;
            long[] inputs = history.input(), outputs = history.output();
            energyInput = inputs[inputs.length - 1];
            energyOutput = outputs[outputs.length - 1];
            weakerTick();
        }
    }

    /** Keep activity visible for a full light sequence between short bursts of energy transfer. */
    public boolean hasRecentTransfer() {
        return mActivityTicks > 0;
    }

    /**
     * Called every 20 ticks
     */
    private void weakerTick() {
        totalBuffer = 0;
        bufferCapacity = network.getBufferCapacity();
        totalEnergy = 0;
        List<TileDimensionalDevice> devices = network.getLogicalDevices(DimensionalNetwork.ANY);
        devices.forEach(p -> {
            if (!p.getDeviceType().isStorage()) {
                totalBuffer = SaturatingMath.add(totalBuffer, p.getTransferBuffer());
            }
        });
        List<TileDimensionalDevice> storages = network.getLogicalDevices(DimensionalNetwork.STORAGE);
        storages.forEach(p -> totalEnergy = SaturatingMath.add(totalEnergy, p.getTransferBuffer()));
        controllerCount = network.getLogicalDevices(DimensionalNetwork.CONTROLLER).size();
        batteryCount = storages.size();
        emitterCount = network.getLogicalDevices(DimensionalNetwork.EMITTER).size() - batteryCount;
        receiverCount = network.getLogicalDevices(DimensionalNetwork.RECEIVER).size() - batteryCount - controllerCount;
        averageTickMicro = (int) Math.min(runningTotalNano / 20000, Integer.MAX_VALUE);
        runningTotalNano = 0;
        minuteInput = history.averageInput();
        minuteOutput = history.averageOutput();
        hourInput = hourHistory.averageInput();
        hourOutput = hourHistory.averageOutput();
        updateRanking();
        checkDeficit();
    }

    /** Demand left unmet by deliveries made after the cycle, counted in the next one. */
    private long mLateUnmet;

    /** Adds demand a delivery after the cycle could not cover. Server only. */
    public void recordLateUnmet(long unmet) {
        mLateUnmet = SaturatingMath.add(mLateUnmet, Math.max(0, unmet));
    }

    /** Records the demand the network could not cover in the current tick. Server only. */
    public void recordUnmet(long unmet) {
        // both may count the same machine, asked for by its Receiver and by a broadcaster: the larger one is the demand
        mUnmet = Math.max(Math.max(0, unmet), mLateUnmet);
        mLateUnmet = 0;
    }

    /**
     * Warns the online members when the consumption of the last minute (energy delivered plus demand left unmet)
     * stays above the generation for the configured shortfall time, at most once per the configured cooldown.
     */
    private void checkDeficit() {
        if (!(network instanceof ServerDimensionalNetwork)) return;
        long unmet = unmetHistory.averageInput();
        long consumption = SaturatingMath.add(minuteOutput, unmet);
        deficit = consumption > 0 && consumption > minuteInput;
        long stored = SaturatingMath.add(totalBuffer, totalEnergy);
        reserveSeconds = deficit ? reserveSeconds(stored, consumption - minuteInput) : 0;
        if (!deficit) mStoredCount = 0;
        // alerts are a controller feature: they warn only while the network has a Dimensional Controller
        boolean over = network.isAlertsEnabled() && controllerCount > 0 && deficit;
        mOverSeconds = over ? Math.min(mOverSeconds + 1, dimensionalflux.DimensionalConfig.alertShortfallSeconds) : 0;
        if (mSecondsSinceAlert < dimensionalflux.DimensionalConfig.alertCooldownSeconds) mSecondsSinceAlert++;
        if (isReserveLow() && mOverSeconds >= dimensionalflux.DimensionalConfig.alertShortfallSeconds && mSecondsSinceAlert >= dimensionalflux.DimensionalConfig.alertCooldownSeconds) {
            mSecondsSinceAlert = 0;
            alertMembers(consumption);
        }
    }

    /**
     * How long the stored energy lasts. While the deficit lasts, the estimate follows how fast the stored energy
     * actually fell over the last {@link #DRAIN_WINDOW_SECONDS} seconds, so per-tick swings in input and output
     * average out and a steady drain counts down one second per second; until a few seconds of deficit are
     * recorded, or while the stored energy is not falling, it uses the shortfall of the last minute instead.
     */
    private long reserveSeconds(long stored, long shortfallPerTick) {
        if (mStoredCount == 0) mStoredNext = 0;
        mStoredSamples[mStoredNext] = stored;
        mStoredNext = (mStoredNext + 1) % mStoredSamples.length;
        if (mStoredCount < mStoredSamples.length) mStoredCount++;
        if (mStoredCount >= 3) {
            int oldest = (mStoredNext - mStoredCount + mStoredSamples.length) % mStoredSamples.length;
            long drop = mStoredSamples[oldest] - stored;
            if (drop > 0) {
                return measuredReserveSeconds(stored, drop, mStoredCount - 1);
            }
        }
        return estimateReserveSeconds(stored, shortfallPerTick);
    }

    /** Seconds until {@code stored} runs out when it fell by {@code drop} over the last {@code seconds}, rounded up. */
    static long measuredReserveSeconds(long stored, long drop, int seconds) {
        if (stored <= 0) return 0;
        if (Math.multiplyHigh(stored, seconds) == 0 && stored * seconds >= 0) {
            long scaled = stored * seconds;
            return scaled / drop + (scaled % drop != 0 ? 1 : 0);
        }
        return (long) Math.ceil(stored * ((double) seconds / drop));
    }

    static long estimateReserveSeconds(long stored, long deficitPerTick) {
        long ticks = stored / deficitPerTick;
        return ticks / 20 + (ticks % 20 != 0 || stored % deficitPerTick != 0 ? 1 : 0);
    }

    /** Number of deficit warnings sent, for tests. */
    public int alertsSent;

    private void alertMembers(long consumption) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        // the network name in the network color; the rest of the warning stays gold
        var name = net.minecraft.network.chat.Component.literal(network.getNetworkName())
                .withStyle(style -> style.withColor(network.getNetworkColor() & 0xFFFFFF));
        var message = net.minecraft.network.chat.Component.translatable("gui.dimensionalflux.alert.deficit",
                name,
                dimensionalflux.common.util.EnergyFormat.rate(consumption),
                dimensionalflux.common.util.EnergyFormat.rate(minuteInput),
                net.minecraft.network.chat.Component.translatable(reserveSeconds == 0
                        ? "gui.dimensionalflux.stat.reserve_empty" : "gui.dimensionalflux.stat.reserve_remaining", reserveTime()))
                .withStyle(net.minecraft.ChatFormatting.GOLD);
        java.util.Set<java.util.UUID> players = new java.util.HashSet<>();
        players.add(network.getOwnerUUID());
        network.getAllMembers().stream().filter(m -> !m.isListedOnly()).forEach(m -> players.add(m.getPlayerUUID()));
        alertsSent++;
        for (java.util.UUID uuid : players) {
            var player = server.getPlayerList().getPlayer(uuid);
            if (player != null) {
                player.sendSystemMessage(message);
                player.sendOverlayMessage(message);
            }
        }
    }

    private void updateRanking() {
        Map<String, RankEntry> generation = new HashMap<>();
        Map<String, RankEntry> consumption = new HashMap<>();
        for (var connector : mConnectorEnergy.reference2LongEntrySet()) {
            TileDimensionalDevice device = connector.getKey();
            long change = connector.getLongValue();
            if (device.getLevel() == null || change == 0) continue;
            List<AttachedMachine> attached = device.attachedMachines();
            long amount = change == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(change);
            var entries = change > 0 ? generation : consumption;
            String dimension = device.getLevel().dimension().identifier().toString();
            if (attached.isEmpty()) {
                var item = device.getDisplayStack().getItem();
                var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
                addRanking(entries, dimension, device.getBlockPos().asLong(),
                        new RankEntry(id.toString(), item.getDescriptionId(), device.getCustomName(), amount));
            } else {
                AttachedMachine machine = attached.getFirst();
                addRanking(entries, dimension, machine.pos().asLong(), entryOf(machine, amount));
            }
        }
        mTeslaEnergy.forEach((machine, sample) -> {
            if (machine.getLevel() == null) return;
            var pos = machine.getBlockPos();
            var entry = AttachedMachine.of(MultiblockCompat.displayState(machine), pos, 0, sample.tesla.getMachineName(pos));
            addRanking(consumption, machine.getLevel().dimension().identifier().toString(), pos.asLong(),
                    entryOf(entry, sample.energy));
        });
        mInventoryEnergy.forEach((player, sample) -> consumption.put("inventory/" + player,
                new RankEntry("", INVENTORY_CONSUMPTION, sample.name, sample.energy, java.util.Optional.of(player))));
        mConnectorEnergy.clear();
        mTeslaEnergy.clear();
        mInventoryEnergy.clear();

        generation.forEach((key, entry) -> mRankingHistory.add(key, entry, true));
        consumption.forEach((key, entry) -> mRankingHistory.add(key, entry, false));
        topGeneration = currentRanking(generation);
        topConsumption = currentRanking(consumption);
        if (mRankingHistory.completeSecond()) {
            mRecordedSeconds = mRankingHistory.recordedSeconds();
            for (int minutes : RANKING_MINUTES) {
                mHistoricalGeneration.put(minutes, mRankingHistory.rank(true, minutes));
                mHistoricalConsumption.put(minutes, mRankingHistory.rank(false, minutes));
            }
        }
    }

    private static RankEntry entryOf(AttachedMachine machine, long amount) {
        return new RankEntry(machine.item().toString(), machine.nameKey(), machine.customName(), amount);
    }

    private static void addRanking(Map<String, RankEntry> entries, String dimension, long pos, RankEntry entry) {
        String key = dimension + "@" + pos + "/" + entry.item();
        entries.merge(key, entry, (old, added) -> added.withAmount(SaturatingMath.add(old.rate(), added.rate())));
    }

    private static List<RankEntry> currentRanking(Map<String, RankEntry> entries) {
        var rates = entries.values().stream().map(e -> e.withAmount(Math.round(e.rate() / 20.0)))
                .filter(e -> e.rate() > 0);
        return sortedRanking(rates);
    }

    static List<RankEntry> sortedRanking(java.util.stream.Stream<RankEntry> entries) {
        var byAmount = java.util.Comparator.comparingLong(RankEntry::rate).reversed()
                .thenComparing(RankEntry::name).thenComparing(RankEntry::custom);
        var sorted = entries.sorted(byAmount).toList();
        if (sorted.size() <= RANKING_SIZE) return sorted;
        var top = sorted.subList(0, RANKING_SIZE);
        if (top.stream().anyMatch(entry -> entry.player().isPresent())) return List.copyOf(top);
        // Keep inventory charging visible when all of the highest consumers are machines.
        return sorted.stream().filter(entry -> entry.player().isPresent()).findFirst()
                .map(entry -> java.util.stream.Stream.concat(top.stream().limit(RANKING_SIZE - 1), java.util.stream.Stream.of(entry)).toList())
                .orElseGet(() -> List.copyOf(top));
    }

    /** The figures as the server sends them to the Statistics window. */
    public StatisticsView view() {
        return new StatisticsView(
                new StatisticsView.DeviceCounts(emitterCount, receiverCount, controllerCount, batteryCount),
                new StatisticsView.Flow(energyInput, minuteInput, hourInput),
                new StatisticsView.Flow(energyOutput, minuteOutput, hourOutput),
                new StatisticsView.Reserve(totalBuffer, bufferCapacity, totalEnergy, deficit, reserveSeconds),
                averageTickMicro, topGeneration, topConsumption, history.input(), history.output());
    }

    /** Client: takes the figures the server sent. */
    public void apply(StatisticsView view) {
        emitterCount = view.counts().emitters();
        receiverCount = view.counts().receivers();
        controllerCount = view.counts().controllers();
        batteryCount = view.counts().batteries();
        energyInput = view.input().now();
        minuteInput = view.input().minute();
        hourInput = view.input().hour();
        energyOutput = view.output().now();
        minuteOutput = view.output().minute();
        hourOutput = view.output().hour();
        totalBuffer = view.reserve().totalBuffer();
        bufferCapacity = view.reserve().bufferCapacity();
        totalEnergy = view.reserve().totalEnergy();
        deficit = view.reserve().deficit();
        reserveSeconds = view.reserve().reserveSeconds();
        averageTickMicro = view.averageTickMicro();
        topGeneration = List.copyOf(view.topGeneration());
        topConsumption = List.copyOf(view.topConsumption());
        history.replace(view.inputHistory(), view.outputHistory());
    }

    /** The rankings as the server sends them to the ranking windows. */
    public RankingView rankingView() {
        Map<Integer, List<RankEntry>> generation = new HashMap<>();
        Map<Integer, List<RankEntry>> consumption = new HashMap<>();
        for (int minutes : RANKING_MINUTES) {
            generation.put(minutes, ranking(true, minutes));
            consumption.put(minutes, ranking(false, minutes));
        }
        return new RankingView(mRecordedSeconds, topGeneration, topConsumption, generation, consumption);
    }

    void clearTransient() {
        mConnectorEnergy.clear();
        mTeslaEnergy.clear();
        mInventoryEnergy.clear();
    }

    /** Client: takes the rankings the server sent. */
    public void applyRankings(RankingView view) {
        mRecordedSeconds = view.recordedSeconds();
        topGeneration = List.copyOf(view.topGeneration());
        topConsumption = List.copyOf(view.topConsumption());
        mHistoricalGeneration.clear();
        view.generation().forEach((minutes, entries) -> mHistoricalGeneration.put(minutes, List.copyOf(entries)));
        mHistoricalConsumption.clear();
        view.consumption().forEach((minutes, entries) -> mHistoricalConsumption.put(minutes, List.copyOf(entries)));
    }
}
