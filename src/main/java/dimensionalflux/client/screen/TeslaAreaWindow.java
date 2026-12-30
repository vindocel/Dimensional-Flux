package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.render.TeslaViewportCache;
import dimensionalflux.client.render.TeslaViewportRenderer;
import dimensionalflux.common.block.TeslaBroadcasterBlock;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import steelframe.api.bind.Bind;
import steelframe.api.screen.Window;
import steelframe.api.widget.Toggle;
import steelframe.api.widget.Viewport;

/**
 * The area of a Tesla Broadcaster: sliders for the size and the offset along each axis (read as directions), the Show
 * Area switch, and a 3D preview of the area with the machines it covers (left drag orbits, right drag pans, the wheel
 * zooms, a double click resets). Offsets keep the broadcaster inside the area, so their range follows the size; a
 * slider sends its value when it is released.
 */
final class TeslaAreaWindow {

    private static final int SIZE = 0, X = 1, Y = 2, Z = 3;
    private static final DimensionalTranslate[][] DIRECTIONS = {null,
            {DimensionalTranslate.AREA_EAST, DimensionalTranslate.AREA_WEST},
            {DimensionalTranslate.AREA_UP, DimensionalTranslate.AREA_DOWN},
            {DimensionalTranslate.AREA_SOUTH, DimensionalTranslate.AREA_NORTH}};
    private static final DimensionalTranslate[] HELP = {DimensionalTranslate.AREA_SIZE_HELP,
            DimensionalTranslate.AREA_EAST_WEST_HELP, DimensionalTranslate.AREA_UP_DOWN_HELP, DimensionalTranslate.AREA_NORTH_SOUTH_HELP};
    private static final int W = 300, WIN_H = 248, MIN_WIN_H = 136, BAR = 16;
    private static final int COLUMN_X = 8, COLUMN_GAP = 8, COLUMN_W = (W - 2 * COLUMN_X - COLUMN_GAP) / 2, TRACK_X = 60, TRACK_W = COLUMN_W - TRACK_X;
    private static final int FIRST_ROW = 22 - BAR, ROW_STEP = 15, SWITCH_ROW = FIRST_ROW + 2 * ROW_STEP;
    private static final int VIEW_X = 8, VIEW_Y = 66 - BAR, VIEW_W = W - 2 * VIEW_X, VIEW_BOTTOM = 8, VIEW_BORDER = 0xFF2B3138;
    private static final float DEFAULT_YAW = 225f, DEFAULT_PITCH = 30f, MIN_ZOOM = 0.4f, MAX_ZOOM = 8f, MAX_SCALE = 24f;
    private static final long REFRESH_MS = 2000;

    private final DeviceScreen screen;
    private final TileTeslaBroadcaster tesla;
    private final int[] values = new int[4];
    private int dragging = -1, hoverRow = -1;
    private boolean orbiting, panning, overView;
    private float panX, panY, yaw = DEFAULT_YAW, pitch = DEFAULT_PITCH, zoom = 1f, fitScale = 4f;
    private long lastRequest;

    private TeslaAreaWindow(DeviceScreen screen, TileTeslaBroadcaster tesla) {
        this.screen = screen;
        this.tesla = tesla;
        screen.whileOpen("tesla_area", Integer.MAX_VALUE, () -> {
            syncFromDevice();
            fitView();
            requestMachines();
        });
    }

    static Window create(DeviceScreen screen, TileTeslaBroadcaster tesla) {
        TeslaAreaWindow window = new TeslaAreaWindow(screen, tesla);
        return Window.of("tesla_area", DimensionalTranslate.AREA.getComponent(), W, window.winH() - BAR)
                .opensAtTop(-56)
                .sizeWhen((gw, gh) -> new Window.Size(W, window.winH() - BAR))
                .content(window::content)
                .onClose(TeslaViewportCache::clearPreview)
                .pinnable();
    }

    /** The window height that fits the screen, from the full height down to a minimum (bar included). */
    private int winH() {
        int room = Minecraft.getInstance().getWindow().getGuiScaledHeight() - 2 * DfStyle.BAND - 6;
        return Math.clamp(room, MIN_WIN_H, WIN_H);
    }

    private int viewH() {
        return winH() - 66 - VIEW_BOTTOM;
    }

    private void requestMachines() {
        lastRequest = System.currentTimeMillis();
        ClientMessages.teslaMachines(screen.token(), tesla);
    }

    private void syncFromDevice() {
        values[SIZE] = tesla.getAreaSize();
        for (int axis = 0; axis < 3; axis++) values[X + axis] = tesla.getOffset(axis);
    }

    private int min(int row) {
        return row == SIZE ? TileTeslaBroadcaster.MIN_AREA : TileTeslaBroadcaster.minOffset(values[SIZE]);
    }

    private int max(int row) {
        return row == SIZE ? TileTeslaBroadcaster.maxArea() : TileTeslaBroadcaster.maxOffset(values[SIZE]);
    }

    private static int rowY(int row) {
        return FIRST_ROW + (row / 2) * ROW_STEP;
    }

    private static int columnX(int row) {
        return COLUMN_X + (row % 2) * (COLUMN_W + COLUMN_GAP);
    }

    private static int trackX(int row) {
        return columnX(row) + TRACK_X;
    }

    private float fraction(int row) {
        int lo = min(row), hi = max(row);
        return hi == lo ? 0.5f : (values[row] - lo) / (float) (hi - lo);
    }

    private int areaMin(int axis) {
        return -(TileTeslaBroadcaster.centerExtent(values[SIZE]) - values[X + axis]);
    }

    /** Zoom that fits the whole area, seen from any angle, inside the preview. */
    private void fitView() {
        int size = values[SIZE];
        float radius = 0;
        for (int corner = 0; corner < 8; corner++) {
            float dx = areaMin(0) + ((corner & 1) != 0 ? size : 0) - 0.5f;
            float dy = areaMin(1) + ((corner & 2) != 0 ? size : 0) - 1.0f;
            float dz = areaMin(2) + ((corner & 4) != 0 ? size : 0) - 0.5f;
            radius = Math.max(radius, Mth.sqrt(dx * dx + dy * dy + dz * dz));
        }
        fitScale = (Math.min(VIEW_W, viewH()) / 2f - 3f) / Math.max(radius, 1f);
    }

    private String sliderLabel(int row) {
        if (row == SIZE) return DimensionalTranslate.AREA_SIZE.get() + ": " + values[SIZE];
        int value = values[row];
        if (value == 0) return DimensionalTranslate.AREA_CENTER.get();
        return DIRECTIONS[row][value > 0 ? 0 : 1].get() + " " + Math.abs(value);
    }

    private static int rowAt(double mx, double my, boolean labelToo) {
        for (int row = 0; row < 4; row++) {
            int y = rowY(row);
            boolean track = mx >= trackX(row) - 2 && mx < trackX(row) + TRACK_W + 2 && my >= y - 3 && my < y + 11;
            boolean label = mx >= columnX(row) && mx < trackX(row) - 2 && my >= y - 2 && my < y + 10;
            if (track || labelToo && label) return row;
        }
        return -1;
    }

    private void dragTo(int row, double mouseX) {
        int lo = min(row), hi = max(row);
        float f = Math.clamp((float) (mouseX - (trackX(row) + 4)) / (TRACK_W - 8), 0f, 1f);
        int value = lo + Math.round(f * (hi - lo));
        if (value != values[row]) {
            values[row] = value;
            if (row == SIZE) {
                // a smaller area allows smaller offsets
                for (int axis = 0; axis < 3; axis++) values[X + axis] = TileTeslaBroadcaster.clampOffset(value, values[X + axis]);
            }
        }
    }

    private void send(int row) {
        CompoundTag tag = new CompoundTag();
        if (row == SIZE) tag.putInt(TileTeslaBroadcaster.AREA_SIZE, values[SIZE]);
        else tag.putInt(TileTeslaBroadcaster.AREA_OFFSET[row - X], values[row]);
        ClientMessages.editTile(screen.token(), tesla, tag);
    }

    private void content(steelframe.api.screen.Panel panel) {
        // the sliders, in two columns (Size and East/West, then Up/Down and South/North)
        int sliderH = rowY(3) + 12;
        panel.add(Viewport.of(frame -> {
            if (dragging < 0) syncFromDevice();
            var c = frame.canvas();
            var g = c.graphics();
            hoverRow = rowAt(frame.mouseX(), frame.mouseY(), true);
            for (int row = 0; row < 4; row++) {
                int y = rowY(row);
                c.scrollingPanelText(sliderLabel(row), columnX(row) + 2, y, TRACK_X - 6, DfStyle.TEXT);
                DfStyle.slider(g, trackX(row), y - 2, TRACK_W, fraction(row),
                        dragging == row || rowAt(frame.mouseX(), frame.mouseY(), false) == row, dragging == row);
            }
        }).onPress((event, doubleClick) -> {
            int row = rowAt(event.x(), event.y(), false);
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && row >= 0) {
                dragging = row;
                dragTo(row, event.x());
            }
        }).onDrag((event, dx, dy) -> {
            if (dragging >= 0) dragTo(dragging, event.x());
        }).onRelease(event -> {
            if (dragging >= 0) {
                send(dragging);
                dragging = -1;
                // frame the new area; the zoom chosen with the wheel is kept on top of it
                fitView();
            }
        }).tooltip(() -> dragging < 0 && hoverRow >= 0 ? wrapped(HELP[hoverRow].get()) : List.of())
                .size(W, sliderH + 3), 0, 0);
        panel.paint(c -> c.scrollingPanelText(DimensionalTranslate.SHOW_AREA.get(), COLUMN_X + 2, SWITCH_ROW, TRACK_X - 6, DfStyle.TEXT));
        panel.add(Toggle.of(Bind.of(tesla::isShowingArea, on -> {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean(TileTeslaBroadcaster.SHOW_AREA, on);
            ClientMessages.editTile(screen.token(), tesla, tag);
        })), COLUMN_X + TRACK_X, SWITCH_ROW - 3);
        // the 3D preview, in its one-pixel border (outside the clipped view)
        panel.paint(c -> c.fill(VIEW_X - 1, VIEW_Y - 1, VIEW_X + VIEW_W + 1, VIEW_Y + viewH() + 1, VIEW_BORDER));
        panel.add(Viewport.of(this::preview).onPress((event, doubleClick) -> {
            if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                if (doubleClick) {
                    // back to the starting view
                    yaw = DEFAULT_YAW;
                    pitch = DEFAULT_PITCH;
                    zoom = 1f;
                    panX = panY = 0;
                    fitView();
                } else {
                    orbiting = true;
                }
            } else if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) {
                panning = true;
            }
        }).onDrag((event, dx, dy) -> {
            if (panning) {
                panX = Math.clamp(panX + (float) dx, -VIEW_W, VIEW_W);
                panY = Math.clamp(panY + (float) dy, -viewH(), viewH());
            } else if (orbiting) {
                yaw = Mth.wrapDegrees(yaw + (float) dx * 0.8f);
                pitch = Math.clamp(pitch + (float) dy * 0.8f, -89f, 89f);
            }
        }).onRelease(event -> orbiting = panning = false)
                .onScroll(amount -> zoom = Math.clamp(zoom * (float) Math.pow(1.15, amount), MIN_ZOOM, MAX_ZOOM))
                .tooltip(() -> !orbiting && !panning && dragging < 0 && overView
                        ? wrapped(DimensionalTranslate.AREA_PREVIEW_HINT.get()) : List.of())
                .size(VIEW_W, viewH()), VIEW_X, VIEW_Y);
    }

    static List<Component> wrapped(String text) {
        var font = Minecraft.getInstance().font;
        return font.getSplitter().splitLines(text, 200, net.minecraft.network.chat.Style.EMPTY).stream()
                //? if >=26.4.1 {
                /*.map(line -> (Component) Component.literal(line.getString(Integer.MAX_VALUE))).toList();
                *///?} else {
                .map(line -> (Component) Component.literal(line.getString())).toList();
                //?}
    }

    private static boolean inArea(BlockPos o, BlockPos min, int size) {
        return o.getX() >= min.getX() && o.getX() < min.getX() + size && o.getY() >= min.getY() && o.getY() < min.getY() + size
                && o.getZ() >= min.getZ() && o.getZ() < min.getZ() + size;
    }

    private void preview(Viewport.Frame frame) {
        if (System.currentTimeMillis() - lastRequest > REFRESH_MS) requestMachines();
        var c = frame.canvas();
        overView = frame.mouseX() != Integer.MIN_VALUE;
        int x0 = frame.x(), y0 = frame.y(), x1 = x0 + frame.width(), y1 = y0 + frame.height();
        c.fill(x0, y0, x1, y1, 0xFF000000 | c.theme().accent().glassRim());
        BlockState lower = tesla.getBlockState();
        BlockState upper = null;
        if (tesla.getLevel() != null) {
            BlockState above = tesla.getLevel().getBlockState(tesla.getBlockPos().above());
            if (above.getBlock() instanceof TeslaBroadcasterBlock) upper = above;
        }
        int size = values[SIZE];
        BlockPos min = new BlockPos(areaMin(0), areaMin(1), areaMin(2));
        List<TeslaViewportCache.Machine> inside = new ArrayList<>();
        for (TeslaViewportCache.Machine m : TeslaViewportCache.get(tesla.getBlockPos())) {
            // a machine of several blocks is in the area when any of its blocks is
            boolean in = inArea(m.offset(), min, size);
            for (int i = 0; !in && i < m.parts().size(); i++) in = inArea(m.parts().get(i).offset(), min, size);
            if (in) inside.add(m);
        }
        var network = screen.network();
        int color = network.isValid() ? network.getNetworkColor() & 0xFFFFFF : c.theme().accent().displayText() & 0xFFFFFF;
        float scale = Math.min(fitScale * zoom, MAX_SCALE);
        // the renderer draws in screen pixels: the view's bounds with the window's translation
        var bounds = frame.screenBounds();
        var g = c.graphics();
        List<TeslaViewportRenderer.Mark> marks = new ArrayList<>();
        for (TeslaViewportCache.Machine m : inside) {
            TargetState state = TargetState.of(tesla, m);
            if (state.marked()) marks.add(TeslaViewportRenderer.Mark.around(m, state.previewColor(), state.icon()));
        }
        g.submitPictureInPictureRenderState(new TeslaViewportRenderer.State(lower, upper, List.copyOf(inside),
                min, size, yaw, pitch, panX, panY, color, bounds.left(), bounds.top(), bounds.right(), bounds.bottom(),
                scale, g.peekScissorStack(), marks));
        padlocks(c, marks, scale, x0 + frame.width() / 2f, y0 + frame.height() / 2f);
        c.scrollingText(DimensionalTranslate.AREA_MACHINES.format(inside.size()), x0 + 4, y0 + 4, frame.width() - 8,
                c.theme().accent().displayLabel());
    }

    /** Edge of the padlock box as drawn, before it is scaled with the scene. */
    private static final int LOCK_BOX = 12;
    /** The padlock box and the gap under it, as a part of the width of the machine. */
    private static final float LOCK_SIZE = 0.5f, LOCK_GAP = 0.08f;

    /** Where a padlock goes on the preview, its edge in GUI pixels and how close its machine is to the camera. */
    private record Padlock(float x, float y, float edge, float depth, int color, DfStyle.Icon icon) {
    }

    /**
     * A padlock over every marked machine, in the color of its outline. Its size follows the
     * machine, so both shrink and grow together with the zoom. It is drawn on top of the scene, so no machine hides it;
     * the padlocks of the nearest machines cover the others.
     */
    private void padlocks(steelframe.api.paint.Canvas c, List<TeslaViewportRenderer.Mark> marks, float scale, float centerX, float centerY) {
        List<Padlock> padlocks = new ArrayList<>();
        for (TeslaViewportRenderer.Mark mark : marks) {
            float top = Float.MAX_VALUE;
            for (int corner = 0; corner < 8; corner++) {
                top = Math.min(top, TeslaViewportRenderer.project((corner & 1) == 0 ? mark.x0() : mark.x1(), (corner & 2) == 0 ? mark.y0() : mark.y1(),
                        (corner & 4) == 0 ? mark.z0() : mark.z1(), yaw, pitch).y());
            }
            var middle = TeslaViewportRenderer.project((mark.x0() + mark.x1()) / 2f, (mark.y0() + mark.y1()) / 2f,
                    (mark.z0() + mark.z1()) / 2f, yaw, pitch);
            float width = Math.min(mark.x1() - mark.x0(), mark.z1() - mark.z0()) * scale, edge = width * LOCK_SIZE;
            padlocks.add(new Padlock(centerX + panX + middle.x() * scale - edge / 2,
                    centerY + panY + top * scale - width * LOCK_GAP - edge, edge, middle.z(), mark.color(), mark.icon()));
        }
        padlocks.sort(java.util.Comparator.comparingDouble(Padlock::depth));
        var pose = c.graphics().pose();
        for (Padlock lock : padlocks) {
            pose.pushMatrix();
            pose.translate(lock.x(), lock.y());
            pose.scale(lock.edge() / LOCK_BOX, lock.edge() / LOCK_BOX);
            c.fill(0, 0, LOCK_BOX, LOCK_BOX, 0xE60B1220);
            c.frame(0, 0, LOCK_BOX, LOCK_BOX, lock.color());
            DfStyle.icon(c.graphics(), lock.icon(), 2, 2, 8, lock.color());
            pose.popMatrix();
        }
    }
}
