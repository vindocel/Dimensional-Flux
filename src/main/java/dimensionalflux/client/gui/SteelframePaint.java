package dimensionalflux.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? if >=26.3 {
/*import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
*///?} else {
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
//?}
import dimensionalflux.DimensionalFlux;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

/**
 * How the Steelframe screens put their rectangles and text on screen: straight into the GUI render state, through the
 * mod's own pipelines and shaders, instead of the game's {@code fill} and {@code text} methods and its GUI shaders.
 * Mods that recolor screens usually hook those methods, swap those shaders or tint them with the color modulator; the
 * Steelframe screens have their own light and dark looks, so none of that should reach them. The shaders here draw the
 * exact vertex colors and ignore the color modulator. Elements go in through NeoForge's public
 * {@code submitGuiElementRenderState} and {@code peekScissorStack}, so no reflection is needed.
 */
public final class SteelframePaint {

    //? if >=26.3 {
    /*// The game's own GUI pipelines with the Steelframe shaders, which declare their inputs and outputs by location
    // as the game's 26.3 shaders do.
    /^* Plain colored rectangles. ^/
    public static final RenderPipeline FILL = RenderPipeline.builder(RenderPipelines.GUI_SNIPPET)
            .withLocation(DimensionalFlux.location("pipeline/steelframe_fill"))
            .withVertexShader(DimensionalFlux.location("core/separate/steelframe_fill"))
            .withFragmentShader(DimensionalFlux.location("core/separate/steelframe_fill"))
            .build();

    /^* Text glyphs from the font atlas. ^/
    public static final RenderPipeline TEXT = RenderPipeline.builder(RenderPipelines.GUI_TEXT_SNIPPET)
            .withLocation(DimensionalFlux.location("pipeline/steelframe_text"))
            .withVertexShader(DimensionalFlux.location("core/separate/steelframe_text"))
            .withFragmentShader(DimensionalFlux.location("core/separate/steelframe_text"))
            .build();
    *///?} else {
    /** Plain colored rectangles. */
    public static final RenderPipeline FILL = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(DimensionalFlux.location("pipeline/steelframe_fill"))
            .withVertexShader(DimensionalFlux.location("core/steelframe_fill"))
            .withFragmentShader(DimensionalFlux.location("core/steelframe_fill"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .build();

    /** Text glyphs from the font atlas. */
    public static final RenderPipeline TEXT = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(DimensionalFlux.location("pipeline/steelframe_text"))
            .withVertexShader(DimensionalFlux.location("core/steelframe_text"))
            .withFragmentShader(DimensionalFlux.location("core/steelframe_text"))
            .withSampler("Sampler0")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS)
            .build();
    //?}

    private SteelframePaint() {
    }

    public static void registerPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(FILL);
        event.registerPipeline(TEXT);
    }

    /** A filled rectangle from (x0, y0) to (x1, y1) in any corner order. */
    public static void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        // the same corner order as the game's own fill
        int left = Math.max(x0, x1), right = Math.min(x0, x1);
        int top = Math.max(y0, y1), bottom = Math.min(y0, y1);
        // the render state is drawn after the screen, so each element keeps its own copy of the pose, as the game's fill does
        g.submitGuiElementRenderState(new ColoredRectangleRenderState(FILL, TextureSetup.noTexture(), new Matrix3x2f(g.pose()),
                left, top, right, bottom, color, color, g.peekScissorStack()));
    }

    public static void text(GuiGraphicsExtractor g, Font font, @Nullable String text, int x, int y, int color, boolean shadow) {
        if (text != null) {
            text(g, font, Component.literal(text).getVisualOrderText(), x, y, color, shadow);
        }
    }

    public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
        text(g, font, text.getVisualOrderText(), x, y, color, shadow);
    }

    /** One line of text; a fully transparent color draws nothing, as with the game's own text. */
    public static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        if ((color >>> 24) == 0) {
            return;
        }
        Matrix3x2f pose = new Matrix3x2f(g.pose());
        ScreenRectangle scissor = g.peekScissorStack();
        Font.PreparedText prepared = font.prepareText(text, x, y, color, shadow, false, 0);
        // the render state drops elements without bounds: every glyph carries the bounds of its whole line
        ScreenRectangle bounds = prepared.bounds();
        if (bounds == null) {
            return;
        }
        bounds = bounds.transformMaxBounds(pose);
        if (scissor != null) {
            bounds = scissor.intersection(bounds);
            if (bounds == null) {
                return;
            }
        }
        ScreenRectangle area = bounds;
        prepared.visit(new Font.GlyphVisitor() {
            @Override
            public void acceptGlyph(TextRenderable.Styled glyph) {
                g.submitGuiElementRenderState(new Glyph(pose, glyph, scissor, area));
            }

            @Override
            public void acceptEffect(TextRenderable effect) {
                g.submitGuiElementRenderState(new Glyph(pose, effect, scissor, area));
            }
        });
    }

    public static void centeredText(GuiGraphicsExtractor g, Font font, String text, int centerX, int y, int color) {
        text(g, font, text, centerX - font.width(text) / 2, y, color, true);
    }

    /**
     * A glyph or a text effect (underline, strike-through) drawn through the Steelframe pipelines: font atlas glyphs
     * through {@link #TEXT}, flat effects through {@link #FILL}; anything else (a special font) keeps its own.
     */
    private record Glyph(Matrix3x2fc pose, TextRenderable renderable, @Nullable ScreenRectangle scissorArea,
                         ScreenRectangle bounds) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer consumer) {
            renderable.render(new Matrix4f().mul(pose), consumer, 15728880, true);
        }

        @Override
        public RenderPipeline pipeline() {
            RenderPipeline own = renderable.guiPipeline();
            if (own == RenderPipelines.GUI_TEXT) {
                return TEXT;
            }
            return own == RenderPipelines.GUI ? FILL : own;
        }

        @Override
        public TextureSetup textureSetup() {
            RenderPipeline own = renderable.guiPipeline();
            if (own == RenderPipelines.GUI) {
                return TextureSetup.noTexture();
            }
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            return own == RenderPipelines.GUI_TEXT ? TextureSetup.singleTexture(renderable.textureView(), sampler)
                    : TextureSetup.singleTextureWithLightmap(renderable.textureView(), sampler);
        }
    }
}
