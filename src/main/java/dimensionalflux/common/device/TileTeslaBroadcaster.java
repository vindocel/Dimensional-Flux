package dimensionalflux.common.device;

import dimensionalflux.api.device.DimensionalDeviceType;
import dimensionalflux.common.util.MachineEnergy;
import dimensionalflux.register.RegistryBlockEntityTypes;
import dimensionalflux.register.RegistryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;

/**
 * Tesla Broadcaster: a network output that powers every machine inside a square area around it, without one
 * connector per machine. The area is a cube centered on the lower half of the broadcaster.
 */
public class TileTeslaBroadcaster extends TileDimensionalDevice {

    public static final int MIN_AREA = 9;
    public static final int AREA_STEP = 1;
    private static final int RESCAN_TICKS = 20;

    /** The largest area edge, set by the server ({@code energy.teslaMaxAreaSize}, 32 by default). */
    public static int maxArea() {
        return Math.max(MIN_AREA, dimensionalflux.DimensionalConfig.teslaMaxAreaSize);
    }

    /** Farthest block the area can reach from the broadcaster along any axis, with the largest size and offset. */
    public static int maxReach() {
        return centerExtent(maxArea()) - minOffset(maxArea());
    }
    /** Most machines listed for the area preview. */
    public static final int MAX_PREVIEW_MACHINES = 2048;

    public static final String AREA_SIZE = "areaSize";
    public static final String SHOW_AREA = "showArea";
    public static final String SHARE_EQUALLY = "shareEqually";
    private boolean mShareEqually;

    public boolean isSharingEqually() {
        return mShareEqually;
    }
    /** Area offset along X, Y and Z, in blocks from the centered position. */
    public static final String[] AREA_OFFSET = {"areaOffsetX", "areaOffsetY", "areaOffsetZ"};

    private final TeslaBroadcasterHandler mHandler = new TeslaBroadcasterHandler(this);
    private int mWirelessMode;
    private long mWirelessLimit = Long.MAX_VALUE;

    public long getWirelessLimit() {
        return mWirelessLimit;
    }

    public void setWirelessLimit(long limit) {
        mWirelessLimit = Math.max(0, limit);
        setChanged();
        sendBlockUpdate();
    }

    public int getWirelessMode() {
        return mWirelessMode;
    }

    public void setWirelessMode(int mode) {
        mWirelessMode = dimensionalflux.api.network.WirelessType.sanitize(mode);
        setChanged();
        sendBlockUpdate();
    }
    /** Settings key: the machines the player switched off, which the broadcaster leaves alone. */
    public static final String DISABLED_TARGETS = "disabledTargets";
    /** Settings key: toggles one machine on or off, by its packed position. */
    public static final String TOGGLE_TARGET = "toggleTarget";
    private final java.util.Set<BlockPos> mDisabled = new java.util.LinkedHashSet<>();
    /** Settings key: the machines with a Receiver on them that the broadcaster may feed too. */
    private static final String WITH_RECEIVER = "withReceiver";
    private final java.util.Set<BlockPos> mWithReceiver = new java.util.LinkedHashSet<>();
    /** Names the player gave machines in the area. */
    private final java.util.Map<BlockPos, String> mMachineNames = new java.util.LinkedHashMap<>();
    private static final String MACHINE_NAMES = "machineNames";

    @Override
    public boolean renameMachine(BlockPos machine, String name) {
        if (Math.abs(machine.getX() - worldPosition.getX()) > maxReach() ||
                Math.abs(machine.getY() - worldPosition.getY()) > maxReach() ||
                Math.abs(machine.getZ() - worldPosition.getZ()) > maxReach()) {
            return false;
        }
        String trimmed = name.length() > MAX_MACHINE_NAME_LENGTH ? name.substring(0, MAX_MACHINE_NAME_LENGTH) : name;
        if (trimmed.isEmpty()) {
            mMachineNames.remove(machine);
        } else {
            mMachineNames.put(machine.immutable(), trimmed);
        }
        markMachinesChanged();
        return true;
    }

    /**
     * Transfer settings of one machine of the area, like the settings of a Receiver: its priority among the machines
     * (a higher number is served first), and its own limit unless the limit is ignored (the default: only the
     * broadcaster limit applies).
     */
    public record MachineSettings(int priority, long limit, boolean bypass) {
        public static final MachineSettings DEFAULT = new MachineSettings(0, 0, true);

        public static final net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, MachineSettings> STREAM_CODEC =
                net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, MachineSettings::priority,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, MachineSettings::limit,
                        net.minecraft.network.codec.ByteBufCodecs.BOOL, MachineSettings::bypass,
                        MachineSettings::new);

        public static final com.mojang.serialization.Codec<MachineSettings> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                        com.mojang.serialization.Codec.INT.fieldOf("priority").forGetter(MachineSettings::priority),
                        com.mojang.serialization.Codec.LONG.fieldOf("limit").forGetter(MachineSettings::limit),
                        com.mojang.serialization.Codec.BOOL.fieldOf("bypass").forGetter(MachineSettings::bypass)
                ).apply(instance, MachineSettings::new));

        /** The same settings in the form the connections list carries. */
        public dimensionalflux.common.connection.TransferSettings toTransferSettings() {
            return new dimensionalflux.common.connection.TransferSettings(priority, limit, bypass);
        }

        /** Order of service: the higher priority first. */
        public int order() {
            return priority;
        }

        public long cap() {
            return bypass ? Long.MAX_VALUE : Math.max(0, limit);
        }
    }

    private final java.util.Map<BlockPos, MachineSettings> mMachineSettings = new java.util.LinkedHashMap<>();
    private static final String MACHINE_SETTINGS = "machineSettings";

    public MachineSettings getMachineSettings(BlockPos machine) {
        return mMachineSettings.getOrDefault(machine, MachineSettings.DEFAULT);
    }

    @Override
    public boolean editMachine(BlockPos machine, CompoundTag tag) {
        if (Math.abs(machine.getX() - worldPosition.getX()) > maxReach() ||
                Math.abs(machine.getY() - worldPosition.getY()) > maxReach() ||
                Math.abs(machine.getZ() - worldPosition.getZ()) > maxReach()) {
            return false;
        }
        if (tag.contains(MACHINE_NAME_KEY)) {
            renameMachine(machine, tag.getStringOr(MACHINE_NAME_KEY, ""));
        }
        MachineSettings old = getMachineSettings(machine);
        int priority = tag.contains(dimensionalflux.api.DimensionalConstants.PRIORITY)
                ? Math.clamp(tag.getIntOr(dimensionalflux.api.DimensionalConstants.PRIORITY, 0),
                dimensionalflux.common.connection.TransferHandler.PRI_USER_MIN,
                dimensionalflux.common.connection.TransferHandler.PRI_USER_MAX) : old.priority();
        long limit = tag.contains(dimensionalflux.api.DimensionalConstants.LIMIT)
                ? Math.max(0, tag.getLongOr(dimensionalflux.api.DimensionalConstants.LIMIT, 0L)) : old.limit();
        boolean bypass = tag.contains(dimensionalflux.api.DimensionalConstants.DISABLE_LIMIT)
                ? tag.getBooleanOr(dimensionalflux.api.DimensionalConstants.DISABLE_LIMIT, true) : old.bypass();
        if (tag.contains(TARGET_ENABLED)) {
            boolean enabled = tag.getBooleanOr(TARGET_ENABLED, true);
            if (enabled) {
                mDisabled.remove(machine);
            } else {
                mDisabled.add(machine.immutable());
            }
            mRescanTimer = 0;
        }
        if (tag.contains(TARGET_WITH_RECEIVER)) {
            if (tag.getBooleanOr(TARGET_WITH_RECEIVER, false)) {
                mWithReceiver.add(machine.immutable());
            } else {
                mWithReceiver.remove(machine);
            }
        }
        mMarkTimer = 0;
        MachineSettings settings = new MachineSettings(priority, limit, bypass);
        if (settings.equals(MachineSettings.DEFAULT)) {
            mMachineSettings.remove(machine);
        } else {
            mMachineSettings.put(machine.immutable(), settings);
        }
        markMachinesChanged();
        return true;
    }

    /** Machine edit key: whether the broadcaster powers the machine. */
    public static final String TARGET_ENABLED = "targetEnabled";
    /** Machine edit key: whether the broadcaster completes the energy of a machine that has a Receiver on it. */
    public static final String TARGET_WITH_RECEIVER = "targetWithReceiver";

    /** @return the name the player gave a machine, or an empty string */
    public String getMachineName(BlockPos machine) {
        return mMachineNames.getOrDefault(machine, "");
    }
    private int mAreaSize = MIN_AREA;
    private final int[] mOffset = new int[3];
    private boolean mShowArea;
    private int mRescanTimer;
    private boolean mRescanStaggered;

    public TileTeslaBroadcaster(@Nonnull BlockPos pos, @Nonnull BlockState state) {
        super(RegistryBlockEntityTypes.TESLA_BROADCASTER.get(), pos, state);
    }

    @Nonnull
    @Override
    public DimensionalDeviceType getDeviceType() {
        return DimensionalDeviceType.BROADCASTER;
    }

    @Nonnull
    @Override
    public TeslaBroadcasterHandler getTransferHandler() {
        return mHandler;
    }

    @Nonnull
    @Override
    public ItemStack getDisplayStack() {
        return new ItemStack(RegistryBlocks.TESLA_BROADCASTER.get());
    }

    /** The upper half of the broadcaster also takes a redstone signal. */
    @Override
    protected boolean hasExtraSignal() {
        return level != null && level.hasNeighborSignal(worldPosition.above());
    }

    public int getAreaSize() {
        return mAreaSize;
    }

    public boolean isShowingArea() {
        return mShowArea;
    }

    /** @return the offset along an axis (0 = X, 1 = Y, 2 = Z) */
    public int getOffset(int axis) {
        return mOffset[axis];
    }

    /**
     * Blocks the centered area reaches on the negative side of the broadcaster. An offset moves the area toward the
     * positive side by reducing this extent; the broadcaster always stays inside, at most on the area border.
     */
    public static int centerExtent(int size) {
        return (size - 1) / 2;
    }

    /** @return the smallest allowed offset for a size: the broadcaster on the positive border */
    public static int minOffset(int size) {
        return centerExtent(size) - (size - 1);
    }

    /** @return the largest allowed offset for a size: the broadcaster on the negative border */
    public static int maxOffset(int size) {
        return centerExtent(size);
    }

    public static int clampOffset(int size, int offset) {
        return Math.clamp(offset, minOffset(size), maxOffset(size));
    }

    /** Lowest corner of the area along one axis, in world coordinates. */
    private int areaMin(int axis, int origin) {
        return origin - (centerExtent(mAreaSize) - mOffset[axis]);
    }

    public BlockPos getAreaMin() {
        return new BlockPos(areaMin(0, worldPosition.getX()), areaMin(1, worldPosition.getY()), areaMin(2, worldPosition.getZ()));
    }

    public BlockPos getAreaMax() {
        return getAreaMin().offset(mAreaSize - 1, mAreaSize - 1, mAreaSize - 1);
    }

    /** @return the covered area in world coordinates */
    public AABB getArea() {
        BlockPos min = getAreaMin();
        return new AABB(min.getX(), min.getY(), min.getZ(),
                min.getX() + mAreaSize, min.getY() + mAreaSize, min.getZ() + mAreaSize);
    }

    public static int clampArea(int size) {
        return Math.clamp(size, MIN_AREA, maxArea());
    }

    @Override
    protected long getHistoryInput(long change) {
        return mHandler.getLastInput();
    }

    /** Client state key: the machines to outline in the world. */
    private static final String LOCK_MARKS = "lockMarks";
    private List<LockMark> mLockMarks = List.of();
    private int mMarkTimer;

    /** The machines in the area with a mark, known while the area is shown: see {@link LockMark.Kind}. */
    public List<LockMark> getLockMarks() {
        return mLockMarks;
    }

    /** Looks the outlined machines up once a second while the area is shown, and sends them only when they change. */
    private void refreshLockMarks() {
        if (--mMarkTimer > 0) return;
        mMarkTimer = RESCAN_TICKS;
        MachineScans.schedule(this::updateLockMarks);
    }

    private void updateLockMarks() {
        if (level == null || isRemoved()) return;
        List<LockMark> marks = mShowArea ? findLockMarks() : List.of();
        if (!marks.equals(mLockMarks)) {
            mLockMarks = marks;
            sendBlockUpdate();
        }
    }

    private List<LockMark> findLockMarks() {
        assert level != null;
        ReceiverLocks.View receivers = ReceiverLocks.in(level);
        if (mDisabled.isEmpty() && receivers.isEmpty()) return List.of();
        AABB area = getArea();
        List<LockMark> marks = new ArrayList<>();
        // a multi-block machine is asked about through one of its blocks, so all of them have to be found first
        for (BlockEntity be : findMachinesInReach(be -> mDisabled.contains(be.getBlockPos()) || receivers.covers(be)
                || dimensionalflux.common.integration.MultiblockCompat.groupKey(be) != null)) {
            BlockPos pos = be.getBlockPos();
            boolean off = mDisabled.contains(pos);
            if (!off && !receivers.covers(be)) continue;
            LockMark.Kind kind = off ? LockMark.Kind.OFF
                    : mWithReceiver.contains(pos) ? LockMark.Kind.SHARED : LockMark.Kind.RECEIVER;
            BlockPos min = pos, max = pos;
            boolean inside = area.contains(net.minecraft.world.phys.Vec3.atCenterOf(pos));
            for (var part : dimensionalflux.common.integration.MultiblockCompat.structure(be)) {
                min = BlockPos.min(min, part.getKey());
                max = BlockPos.max(max, part.getKey());
                inside |= area.contains(net.minecraft.world.phys.Vec3.atCenterOf(part.getKey()));
            }
            if (inside) marks.add(new LockMark(min.immutable(), max.immutable(), kind));
        }
        // the order of the block entities of a chunk may change on its own
        marks.sort(java.util.Comparator.comparing(LockMark::min));
        return List.copyOf(marks);
    }

    @Override
    protected void onServerTick() {
        refreshLockMarks();
        if (isDormant()) {
            // without a network the broadcaster powers nothing: no machine history and no area scan
            super.onServerTick();
            return;
        }
        mHandler.recordMachineHistory(getNetwork().isValid());
        if (--mRescanTimer <= 0) {
            if (!mRescanStaggered) {
                mRescanStaggered = true;
                mRescanTimer = RESCAN_TICKS + Math.floorMod(worldPosition.hashCode(), RESCAN_TICKS);
            } else {
                mRescanTimer = RESCAN_TICKS;
            }
            MachineScans.schedule(this::rescanArea);
        }
        super.onServerTick();
    }

    /** Collects the block entities in loaded chunks inside the area that accept Forge Energy. */
    private void rescanArea() {
        if (level == null || isRemoved()) return;
        BlockPos min = getAreaMin(), max = getAreaMax();
        // the face each machine was powered through, so a machine whose input is full for this tick stays a target
        java.util.Map<BlockPos, TeslaBroadcasterHandler.Target> previous = new java.util.HashMap<>();
        for (var target : mHandler.getTargets()) previous.put(target.entity().getBlockPos(), target);
        List<TeslaBroadcasterHandler.Target> targets = new ArrayList<>();
        // a multi-block machine switched off by the player stays off through every one of its blocks
        java.util.Set<BlockPos> disabledGroups = new java.util.HashSet<>();
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    if (be == this || p.getX() < min.getX() || p.getX() > max.getX() || p.getY() < min.getY() ||
                            p.getY() > max.getY() || p.getZ() < min.getZ() || p.getZ() > max.getZ()) {
                        continue;
                    }
                    if (mDisabled.contains(p)) {
                        // switched off by the player in the machine list
                        BlockPos group = dimensionalflux.common.integration.MultiblockCompat.groupKey(be);
                        if (group != null) disabledGroups.add(group);
                        continue;
                    }
                    // machines with side configuration accept energy only on some faces, so try the face looking
                    // toward the broadcaster first and then every other face
                    // a machine already powered keeps its target, with the cache of its energy handler
                    var known = previous.get(p);
                    if (known != null && known.entity() == be && MachineEnergy.staysInput(known.handler())) {
                        targets.add(known);
                        continue;
                    }
                    Direction preferred = faceTowardBroadcaster(p);
                    for (Direction side : sidesInOrder(preferred)) {
                        if (MachineEnergy.acceptsEnergy(MachineEnergy.machine(be, side))) {
                            targets.add(TeslaBroadcasterHandler.Target.of(be, side));
                            break;
                        }
                    }
                }
            }
        }
        if (!disabledGroups.isEmpty()) {
            targets.removeIf(t -> {
                BlockPos group = dimensionalflux.common.integration.MultiblockCompat.groupKey(t.entity());
                return group != null && disabledGroups.contains(group);
            });
        }
        mHandler.setTargets(groupMachines(targets, TeslaBroadcasterHandler.Target::entity));
    }

    /**
     * Keeps one entry per machine: the blocks of one Dimensional Flux Miner (its terminal and ports feed the same
     * energy store) become a single machine, represented by the member with the lowest position so its settings and
     * name stay attached to the same block. Other blocks are machines of their own.
     */
    public static <T> List<T> groupMachines(List<T> entries, java.util.function.Function<T, BlockEntity> entity) {
        java.util.Map<BlockPos, T> groups = new java.util.HashMap<>();
        List<T> result = new ArrayList<>(entries.size());
        for (T entry : entries) {
            BlockPos key = dimensionalflux.common.integration.MultiblockCompat.groupKey(entity.apply(entry));
            if (key == null) {
                result.add(entry);
                continue;
            }
            T current = groups.get(key);
            if (current == null || entity.apply(entry).getBlockPos().compareTo(entity.apply(current).getBlockPos()) < 0) {
                if (current != null) result.remove(current);
                groups.put(key, entry);
                result.add(entry);
            }
        }
        return result;
    }

    /**
     * The machines to send to the player who looks at this broadcaster: with {@code history}, the machines it
     * powers with their recent delivery for the statistics; otherwise every machine within its largest reach, with
     * the blocks of multi-block machines, for the area preview.
     */
    public List<dimensionalflux.network.s2c.TeslaMachinesPayload.Machine> snapshotMachines(boolean history) {
        List<BlockEntity> machines = history
                ? mHandler.getPoweredTargets().stream().map(TeslaBroadcasterHandler.Target::entity).limit(MAX_PREVIEW_MACHINES).toList()
                : findMachinesInReach();
        ReceiverLocks.View receivers = ReceiverLocks.in(level);
        var snapshots = new ArrayList<dimensionalflux.network.s2c.TeslaMachinesPayload.Machine>(machines.size());
        for (BlockEntity be : machines) {
            BlockPos at = be.getBlockPos();
            long[] samples = history ? mHandler.getMachineHistory(at) : new long[0];
            var structure = history ? List.<java.util.Map.Entry<BlockPos, BlockState>>of()
                    : dimensionalflux.common.integration.MultiblockCompat.structure(be);
            var parts = new ArrayList<dimensionalflux.network.s2c.TeslaMachinesPayload.Part>(structure.size());
            for (var part : structure) {
                parts.add(new dimensionalflux.network.s2c.TeslaMachinesPayload.Part(
                        part.getKey().subtract(worldPosition), net.minecraft.world.level.block.Block.getId(part.getValue())));
            }
            String look = parts.isEmpty() ? "" : dimensionalflux.common.integration.MultiblockCompat.stageKey(be);
            snapshots.add(new dimensionalflux.network.s2c.TeslaMachinesPayload.Machine(at.subtract(worldPosition),
                    net.minecraft.world.level.block.Block.getId(dimensionalflux.common.integration.MultiblockCompat.displayState(be)), mHandler.getDelivered(at),
                    getMachineName(at), getMachineSettings(at), samples, parts, look, receivers.covers(be)));
        }
        return snapshots;
    }

    private static boolean acceptsOnAnyFace(BlockEntity be) {
        for (Direction side : Direction.values()) {
            if (MachineEnergy.acceptsEnergy(MachineEnergy.machine(be, side))) return true;
        }
        return false;
    }

    /**
     * Lists the machines within the largest possible area that accept energy, with the same test the area scan
     * uses, so the area preview can show which of them a given size and offset would cover.
     */
    public List<BlockEntity> findMachinesInReach() {
        return findMachinesInReach(be -> true);
    }

    /** The machines in reach among the block entities the filter lets through; the filter runs before the energy test. */
    private List<BlockEntity> findMachinesInReach(java.util.function.Predicate<BlockEntity> filter) {
        assert level != null && !level.isClientSide();
        BlockPos min = worldPosition.offset(-maxReach(), -maxReach(), -maxReach());
        BlockPos max = worldPosition.offset(maxReach(), maxReach(), maxReach());
        List<BlockEntity> machines = new ArrayList<>();
        java.util.Set<BlockPos> powered = new java.util.HashSet<>();
        for (var target : mHandler.getTargets()) powered.add(target.entity().getBlockPos());
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values()) {
                    BlockPos p = be.getBlockPos();
                    if (be == this || p.getX() < min.getX() || p.getX() > max.getX() || p.getY() < min.getY() ||
                            p.getY() > max.getY() || p.getZ() < min.getZ() || p.getZ() > max.getZ()) {
                        continue;
                    }
                    // a machine being powered stays listed even when its input is full for this tick
                    if (filter.test(be) && (powered.contains(p) || acceptsOnAnyFace(be))) {
                        machines.add(be);
                    }
                    if (machines.size() >= MAX_PREVIEW_MACHINES) {
                        return groupMachines(machines, be2 -> be2);
                    }
                }
            }
        }
        return groupMachines(machines, be2 -> be2);
    }

    private static Direction[] sidesInOrder(Direction first) {
        Direction[] sides = new Direction[6];
        sides[0] = first;
        int i = 1;
        for (Direction d : Direction.values()) {
            if (d != first) sides[i++] = d;
        }
        return sides;
    }

    /** The face of the machine that looks toward the broadcaster, along the dominant axis. */
    private Direction faceTowardBroadcaster(BlockPos target) {
        int dx = worldPosition.getX() - target.getX(), dy = worldPosition.getY() - target.getY(),
                dz = worldPosition.getZ() - target.getZ();
        if (Math.abs(dy) >= Math.abs(dx) && Math.abs(dy) >= Math.abs(dz)) {
            return dy >= 0 ? Direction.UP : Direction.DOWN;
        }
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? Direction.EAST : Direction.WEST;
        }
        return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** The upper half follows the lower one, so the whole broadcaster hides. */
    @Override
    protected void setHidden(boolean hidden) {
        super.setHidden(hidden);
        BlockPos above = worldPosition.above();
        BlockState upper = level.getBlockState(above);
        if (upper.getBlock() instanceof dimensionalflux.common.block.TeslaBroadcasterBlock &&
                upper.getValue(dimensionalflux.common.block.DimensionalDeviceBlock.HIDDEN) != hidden) {
            level.setBlock(above, upper.setValue(dimensionalflux.common.block.DimensionalDeviceBlock.HIDDEN, hidden),
                    net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }

    private static final String WIRELESS_MODE = "wireless_mode";
    private static final String WIRELESS_LIMIT = "wireless_limit";
    private static final String MACHINE_SETTINGS_KEY = "machine_settings";
    private static final String MACHINE_NAMES_KEY = "machine_names";

    /** A machine of the area and the name the player gave it. */
    private record NamedMachine(BlockPos pos, String name) {
        static final com.mojang.serialization.Codec<NamedMachine> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                        BlockPos.CODEC.fieldOf("pos").forGetter(NamedMachine::pos),
                        com.mojang.serialization.Codec.STRING.fieldOf("name").forGetter(NamedMachine::name)
                ).apply(instance, NamedMachine::new));
    }

    /** A machine of the area and its own transfer settings. */
    private record MachineSetting(BlockPos pos, MachineSettings settings) {
        static final com.mojang.serialization.Codec<MachineSetting> CODEC =
                com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                        BlockPos.CODEC.fieldOf("pos").forGetter(MachineSetting::pos),
                        MachineSettings.CODEC.fieldOf("settings").forGetter(MachineSetting::settings)
                ).apply(instance, MachineSetting::new));
    }

    private static final com.mojang.serialization.Codec<List<NamedMachine>> NAMES_CODEC = NamedMachine.CODEC.listOf();
    private static final com.mojang.serialization.Codec<List<MachineSetting>> SETTINGS_CODEC = MachineSetting.CODEC.listOf();
    private static final com.mojang.serialization.Codec<List<BlockPos>> POSITIONS_CODEC = BlockPos.CODEC.listOf();

    @Override
    protected void saveDevice(net.minecraft.world.level.storage.ValueOutput output) {
        writeWireless(output);
        writeArea(output);
        output.store(MACHINE_NAMES_KEY, NAMES_CODEC, mMachineNames.entrySet().stream()
                .map(e -> new NamedMachine(e.getKey(), e.getValue())).toList());
        output.store(MACHINE_SETTINGS_KEY, SETTINGS_CODEC, mMachineSettings.entrySet().stream()
                .map(e -> new MachineSetting(e.getKey(), e.getValue())).toList());
    }

    @Override
    protected void loadDevice(net.minecraft.world.level.storage.ValueInput input) {
        readWireless(input);
        readArea(input);
        mMachineNames.clear();
        input.read(MACHINE_NAMES_KEY, NAMES_CODEC).ifPresent(names ->
                names.forEach(named -> mMachineNames.put(named.pos(), named.name())));
        mMachineSettings.clear();
        input.read(MACHINE_SETTINGS_KEY, SETTINGS_CODEC).ifPresent(settings ->
                settings.forEach(setting -> mMachineSettings.put(setting.pos(), setting.settings())));
    }

    @Override
    protected void writeDeviceClientState(net.minecraft.world.level.storage.ValueOutput output) {
        writeWireless(output);
        writeArea(output);
        output.putIntArray(LOCK_MARKS, LockMark.pack(mLockMarks, worldPosition));
    }

    @Override
    protected void readDeviceClientState(net.minecraft.world.level.storage.ValueInput input) {
        readWireless(input);
        readArea(input);
        mLockMarks = LockMark.unpack(input.getIntArray(LOCK_MARKS).orElse(new int[0]), worldPosition);
    }

    private void writeWireless(net.minecraft.world.level.storage.ValueOutput output) {
        output.putInt(WIRELESS_MODE, mWirelessMode);
        output.putLong(WIRELESS_LIMIT, mWirelessLimit);
    }

    private void readWireless(net.minecraft.world.level.storage.ValueInput input) {
        mWirelessMode = dimensionalflux.api.network.WirelessType.sanitize(input.getIntOr(WIRELESS_MODE, 0));
        mWirelessLimit = Math.max(0, input.getLongOr(WIRELESS_LIMIT, Long.MAX_VALUE));
    }

    private void writeArea(net.minecraft.world.level.storage.ValueOutput output) {
        output.putBoolean(SHARE_EQUALLY, mShareEqually);
        output.putInt(AREA_SIZE, mAreaSize);
        output.putBoolean(SHOW_AREA, mShowArea);
        for (int axis = 0; axis < 3; axis++) {
            output.putInt(AREA_OFFSET[axis], mOffset[axis]);
        }
        output.store(DISABLED_TARGETS, POSITIONS_CODEC, List.copyOf(mDisabled));
        output.store(WITH_RECEIVER, POSITIONS_CODEC, List.copyOf(mWithReceiver));
    }

    private void readArea(net.minecraft.world.level.storage.ValueInput input) {
        mShareEqually = input.getBooleanOr(SHARE_EQUALLY, false);
        setAreaSize(input.getIntOr(AREA_SIZE, MIN_AREA));
        for (int axis = 0; axis < 3; axis++) {
            setOffset(axis, input.getIntOr(AREA_OFFSET[axis], 0));
        }
        mShowArea = input.getBooleanOr(SHOW_AREA, false);
        mDisabled.clear();
        input.read(DISABLED_TARGETS, POSITIONS_CODEC).ifPresent(mDisabled::addAll);
        mWithReceiver.clear();
        input.read(WITH_RECEIVER, POSITIONS_CODEC).ifPresent(mWithReceiver::addAll);
    }

    private void setAreaSize(int size) {
        size = clampArea(size);
        if (size != mAreaSize) {
            mAreaSize = size;
            mRescanTimer = 0;
        }
        for (int axis = 0; axis < 3; axis++) {
            // a smaller area allows less movement, so offsets follow the size
            mOffset[axis] = clampOffset(mAreaSize, mOffset[axis]);
        }
    }

    private void setOffset(int axis, int offset) {
        offset = clampOffset(mAreaSize, offset);
        if (offset != mOffset[axis]) {
            mOffset[axis] = offset;
            mRescanTimer = 0;
        }
    }

    /** The area settings from the area window, and one machine toggled on or off from the machine list. */
    @Override
    protected void applyDeviceSettings(CompoundTag tag) {
        mMarkTimer = 0;
        if (tag.contains(SHARE_EQUALLY)) {
            mShareEqually = tag.getBooleanOr(SHARE_EQUALLY, false);
        }
        if (tag.contains(AREA_SIZE)) {
            setAreaSize(tag.getIntOr(AREA_SIZE, MIN_AREA));
        }
        for (int axis = 0; axis < 3; axis++) {
            if (tag.contains(AREA_OFFSET[axis])) {
                setOffset(axis, tag.getIntOr(AREA_OFFSET[axis], 0));
            }
        }
        if (tag.contains(SHOW_AREA)) {
            mShowArea = tag.getBooleanOr(SHOW_AREA, false);
        }
        if (tag.contains(TOGGLE_TARGET)) {
            BlockPos pos = BlockPos.of(tag.getLongOr(TOGGLE_TARGET, 0L));
            // only machines within the reach of the broadcaster
            if (Math.abs(pos.getX() - worldPosition.getX()) <= maxReach() &&
                    Math.abs(pos.getY() - worldPosition.getY()) <= maxReach() &&
                    Math.abs(pos.getZ() - worldPosition.getZ()) <= maxReach() && !mDisabled.remove(pos)) {
                mDisabled.add(pos.immutable());
            }
            mRescanTimer = 0;
        }
    }

    /** Whether the player left this machine on (the default) in the machine list. */
    public boolean isTargetEnabled(BlockPos pos) {
        return !mDisabled.contains(pos);
    }

    /** Whether the player lets the broadcaster feed this machine also while a Receiver is mounted on it. */
    public boolean isUsedWithReceiver(BlockPos pos) {
        return mWithReceiver.contains(pos);
    }

    /**
     * Server, after every network ran its cycle and backups helped: completes what the machines with a Receiver
     * still accept, from this broadcaster's network and then from its backup. Returns whether it delivered anything.
     */
    public boolean supplyReceiverMachines(dimensionalflux.common.connection.ServerDimensionalNetwork network) {
        long wanted = mHandler.receiverMachineDemand();
        if (wanted <= 0) return false;
        // what an earlier delivery left in the buffer is used before the network is asked for more
        long held = Math.min(wanted, mHandler.getSpareBuffer());
        long primary = wanted > held ? network.lend(wanted - held) : 0;
        long sent = held + primary > 0 ? mHandler.deliverToReceiverMachines(primary, held + primary, network) : 0;
        long missing = wanted - held - primary;
        long helped = 0;
        if (missing > 0) {
            network.getStatistics().recordLateUnmet(missing);
            mHandler.onReceiverMachinesShort();
            var backup = usableBackup();
            long lent = backup == null ? 0 : backup.lend(missing);
            if (lent > 0) helped = mHandler.deliverToReceiverMachines(lent, lent, backup);
        }
        noteLateSupply(sent > 0, helped > 0);
        if (sent + helped > 0 || primary > 0) markEnergyChanged();
        return sent + helped > 0;
    }

    /**
     * The machines this broadcaster powers, for the network connections list: each with its item, its name, the
     * energy it received in the last cycle and its own transfer settings. Machines switched off or left to their
     * Receiver are not powered, so they are not listed.
     */
    @Nonnull
    @Override
    public List<dimensionalflux.common.connection.AttachedMachine> attachedMachines() {
        var machines = new ArrayList<dimensionalflux.common.connection.AttachedMachine>();
        for (TeslaBroadcasterHandler.Target target : mHandler.getPoweredTargets()) {
            BlockEntity be = target.entity();
            if (be.isRemoved()) {
                continue;
            }
            BlockPos pos = be.getBlockPos();
            machines.add(dimensionalflux.common.connection.AttachedMachine.of(
                            dimensionalflux.common.integration.MultiblockCompat.displayState(be), pos,
                            -mHandler.getDelivered(pos), getMachineName(pos))
                    .withSettings(getMachineSettings(pos).toTransferSettings()));
        }
        return machines;
    }
}
