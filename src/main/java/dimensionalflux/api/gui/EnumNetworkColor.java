package dimensionalflux.api.gui;

import net.minecraft.world.item.DyeColor;

/**
 * Network color presets: the 16 Minecraft dye colors, in the vanilla dye order used by wool and dyes.
 */
public enum EnumNetworkColor {
    WHITE(DyeColor.WHITE),
    ORANGE(DyeColor.ORANGE),
    MAGENTA(DyeColor.MAGENTA),
    LIGHT_BLUE(DyeColor.LIGHT_BLUE),
    YELLOW(DyeColor.YELLOW),
    LIME(DyeColor.LIME),
    PINK(DyeColor.PINK),
    GRAY(DyeColor.GRAY),
    LIGHT_GRAY(DyeColor.LIGHT_GRAY),
    CYAN(DyeColor.CYAN),
    PURPLE(DyeColor.PURPLE),
    BLUE(DyeColor.BLUE),
    BROWN(DyeColor.BROWN),
    GREEN(DyeColor.GREEN),
    RED(DyeColor.RED),
    BLACK(DyeColor.BLACK);

    public static final EnumNetworkColor[] VALUES = values();

    /** Presets per row in the network color picker. */
    public static final int PER_ROW = 8;

    private final DyeColor dye;

    EnumNetworkColor(DyeColor dye) {
        this.dye = dye;
    }

    public int getRGB() {
        //? if >=26.4.1 {
        /*return VANILLA_RGB[dye.getId()];
        *///?} else {
        return dye.getTextureDiffuseColor() & 0xFFFFFF;
        //?}
    }

    //? if >=26.4.1 {
    /*private static final int[] VANILLA_RGB = {
            0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA,
            0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52,
            0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA,
            0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21
    };
    *///?}
}
