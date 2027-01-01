package com.carlos.gbamod.client;

import com.carlos.gbamod.ArcadeBlock;
import com.carlos.gbamod.ArcadeBlockEntity;
import com.carlos.gbamod.GbaMod;
import com.carlos.gbamod.core.ConsoleType;
import com.carlos.gbamod.core.RetroFont;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/** Dibuja la partida en la pantalla del mueble. */
public class ArcadeRenderer implements BlockEntityRenderer<ArcadeBlockEntity> {
    // Hueco de la pantalla en el modelo (mirando al norte), en bloques
    private static final float WIDTH = 14 / 16f, HEIGHT = 11 / 16f;
    private static final float CENTER_Y = 1 + 7.5f / 16f;
    private static final float Z = 3.2f / 16f;
    // El cartel: centro, y por delante de su panel la carátula y las letras
    private static final float MARQUEE_Y = 35.75f / 16f, MARQUEE_Z = -0.65f / 16f;

    private static final ResourceLocation NIGHT = font("noche"), MORNING = font("manana"), SUNSET = font("tarde");

    public ArcadeRenderer(BlockEntityRendererProvider.Context context) { }

    private static ResourceLocation font(String theme) {
        return ResourceLocation.fromNamespaceAndPath("gbamod", "textures/font/retro_" + theme + ".png");
    }

    @Override
    public void render(ArcadeBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - entity.getBlockState().getValue(ArcadeBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        Block block = entity.getBlockState().getBlock();
        ResourceLocation letters = block == GbaMod.ARCADE_MORNING.get() ? MORNING
                : block == GbaMod.ARCADE_SUNSET.get() ? SUNSET : NIGHT;
        // El cartel alterna cada 3 s entre quién juega y a qué
        String title = ArcadeClient.title(entity.getBlockPos());
        boolean showTitle = !title.isEmpty() && System.currentTimeMillis() / 3000 % 2 == 1;
        CoverCache.Cover cover = cover(title);
        if (cover != null) cover(cover, pose, buffers);
        String shown = showTitle ? RetroFont.game(title)
                : RetroFont.clean(ArcadeClient.name(entity.getBlockPos()));
        marquee(shown, cover != null, letters, pose, buffers);
        if (!entity.getBlockState().getValue(ArcadeBlock.LIT) && System.currentTimeMillis() / 800 % 3 != 0) {
            String[] lines = {"PULSA", "PARA", "JUGAR"};
            for (int i = 0; i < lines.length; i++) {
                write(lines[i], 0.5f, CENTER_Y + (1 - i) * 2.7f / 16, Z, 0.26f / 16, letters, pose, buffers);
            }
        }

        ArcadeClient.Cabinet cabinet = ArcadeClient.cabinet(entity.getBlockPos());
        if (cabinet != null && cabinet.screen.id() != null) {
            float aspect = cabinet.screen.aspect;
            float h = Math.min(HEIGHT, WIDTH / aspect);
            float w = h * aspect;
            float left = 0.5f + w / 2, right = 0.5f - w / 2; // "left" es la izquierda del que mira
            float top = CENTER_Y + h / 2, bottom = CENTER_Y - h / 2;
            Matrix4f matrix = pose.last().pose();
            VertexConsumer vertices = buffers.getBuffer(RenderType.text(cabinet.screen.id()));
            vertex(vertices, matrix, left, top, 0, 0);
            vertex(vertices, matrix, left, bottom, 0, 1);
            vertex(vertices, matrix, right, bottom, 1, 1);
            vertex(vertices, matrix, right, top, 1, 0);
        }
        pose.popPose();
    }

    /** "ARCADE" o el nombre de quien juega, en el cartel de arriba. */
    private void marquee(String text, boolean beside, ResourceLocation letters, PoseStack pose,
                         MultiBufferSource buffers) {
        // Con carátula, el texto va a su derecha (visto de frente)
        float room = (beside ? 8.2f : 12.4f) / 16, centre = beside ? 0.5f - 2.2f / 16 : 0.5f;
        List<String> lines = RetroFont.lines(text, 9);
        int longest = 1;
        for (String line : lines) longest = Math.max(longest, line.length());
        float tallest = (lines.size() > 1 ? 0.21f : 0.27f) / 16;
        float pixel = Math.min(tallest, room / (longest * RetroFont.CELL));
        for (int i = 0; i < lines.size(); i++) {
            float y = MARQUEE_Y + ((lines.size() - 1) / 2f - i) * pixel * 10;
            write(lines.get(i), centre, y, MARQUEE_Z, pixel, letters, pose, buffers);
        }
    }

    /** La carátula del juego en marcha, si la hay. El nombre llega por la red: solo se usa el del archivo. */
    private static CoverCache.Cover cover(String title) {
        if (title.isEmpty()) return null;
        try {
            Path name = Path.of(title).getFileName();
            return name != null && ConsoleType.of(name) != null ? CoverCache.get(name) : null;
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private static void cover(CoverCache.Cover cover, PoseStack pose, MultiBufferSource buffers) {
        float box = 4.2f / 16;
        float fit = box / Math.max(cover.width(), cover.height());
        float w = cover.width() * fit, h = cover.height() * fit;
        float centre = 0.5f + 4.4f / 16; // izquierda del que mira
        float left = centre + w / 2, right = centre - w / 2, top = MARQUEE_Y + h / 2, bottom = MARQUEE_Y - h / 2;
        float z = -0.62f / 16;
        Matrix4f matrix = pose.last().pose();
        VertexConsumer vertices = buffers.getBuffer(RenderType.text(cover.id()));
        quad(vertices, matrix, left, top, z, 0, 0);
        quad(vertices, matrix, left, bottom, z, 0, 1);
        quad(vertices, matrix, right, bottom, z, 1, 1);
        quad(vertices, matrix, right, top, z, 1, 0);
    }

    /** Una línea en letra de recreativa, centrada. "pixel" es lo que mide cada punto de la letra. */
    private static void write(String text, float centre, float y, float z, float pixel, ResourceLocation letters,
                              PoseStack pose, MultiBufferSource buffers) {
        if (text.isEmpty()) return;
        Matrix4f matrix = pose.last().pose();
        VertexConsumer vertices = buffers.getBuffer(RenderType.text(letters));
        float cell = pixel * RetroFont.CELL;
        float left = centre + cell * text.length() / 2; // la x crece hacia la izquierda del que mira
        float top = y + cell / 2, bottom = y - cell / 2;
        for (int i = 0; i < text.length(); i++, left -= cell) {
            int at = RetroFont.CHARS.indexOf(text.charAt(i));
            if (at < 0) continue; // el espacio
            float u = at % RetroFont.COLUMNS * RetroFont.CELL / (float) RetroFont.SHEET_WIDTH;
            float v = at / RetroFont.COLUMNS * RetroFont.CELL / (float) RetroFont.SHEET_HEIGHT;
            float u2 = u + RetroFont.CELL / (float) RetroFont.SHEET_WIDTH;
            float v2 = v + RetroFont.CELL / (float) RetroFont.SHEET_HEIGHT;
            quad(vertices, matrix, left, top, z, u, v);
            quad(vertices, matrix, left, bottom, z, u, v2);
            quad(vertices, matrix, left - cell, bottom, z, u2, v2);
            quad(vertices, matrix, left - cell, top, z, u2, v);
        }
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, float u, float v) {
        quad(vertices, matrix, x, y, Z, u, v);
    }

    private static void quad(VertexConsumer vertices, Matrix4f matrix, float x, float y, float z, float u, float v) {
        // Luz máxima: la pantalla brilla aunque sea de noche
        vertices.addVertex(matrix, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }

    // La pantalla está en el bloque de arriba: no dejar de dibujarla al mirar solo allí
    public AABB getRenderBoundingBox(ArcadeBlockEntity entity) {
        return new AABB(entity.getBlockPos()).expandTowards(0, 1.5, 0).inflate(0.25, 0, 0.25);
    }
}
