package com.carlos.gbamod.client;

import com.carlos.gbamod.ArcadeBlock;
import com.carlos.gbamod.ArcadeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/** Dibuja la partida en la pantalla del mueble. */
public class ArcadeRenderer implements BlockEntityRenderer<ArcadeBlockEntity> {
    // Hueco de la pantalla en el modelo (mirando al norte), en bloques
    private static final float WIDTH = 14 / 16f, HEIGHT = 11 / 16f;
    private static final float CENTER_Y = 1 + 7.5f / 16f;
    private static final float Z = 2.9f / 16f;

    private final Font font;

    public ArcadeRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(ArcadeBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - entity.getBlockState().getValue(ArcadeBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        // El cartel alterna cada 3 s entre quién juega y a qué
        String title = ArcadeClient.title(entity.getBlockPos());
        boolean showTitle = !title.isEmpty() && System.currentTimeMillis() / 3000 % 2 == 1;
        marquee(showTitle ? title : ArcadeClient.name(entity.getBlockPos()), pose, buffers);
        if (!entity.getBlockState().getValue(ArcadeBlock.LIT) && System.currentTimeMillis() / 800 % 3 != 0) {
            idle("PULSA PARA", CENTER_Y + 1.2f / 16, pose, buffers);
            idle("JUGAR", CENTER_Y - 1.2f / 16, pose, buffers);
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
    private void marquee(String text, PoseStack pose, MultiBufferSource buffers) {
        int width = font.width(text);
        float scale = Math.min(1.2f / 16 / 8, 12.5f / 16 / Math.max(1, width));
        pose.pushPose();
        pose.translate(0.5, 1 + 15 / 16.0, 0.7 / 16.0);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -width / 2f, -3.5f, 0xFF201030, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** Texto parpadeante en la pantalla apagada. */
    private void idle(String text, float y, PoseStack pose, MultiBufferSource buffers) {
        float scale = 1.5f / 16 / 8;
        pose.pushPose();
        pose.translate(0.5, y, Z);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2f, -3.5f, 0xFF66FF99, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, float u, float v) {
        // Luz máxima: la pantalla brilla aunque sea de noche
        vertices.addVertex(matrix, x, y, Z).setColor(255, 255, 255, 255).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }

    // La pantalla está en el bloque de arriba: no dejar de dibujarla al mirar solo allí
    public AABB getRenderBoundingBox(ArcadeBlockEntity entity) {
        return new AABB(entity.getBlockPos()).expandTowards(0, 1, 0);
    }
}
