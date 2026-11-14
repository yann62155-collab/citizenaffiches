package fr.citizen.affiches.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.citizen.affiches.block.AfficheBlock;
import fr.citizen.affiches.block.AfficheBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;

/** Dessine l'image de l'affiche directement sur le mur (en petit, dans le cadre). */
public class AfficheRenderer implements BlockEntityRenderer<AfficheBlockEntity> {

    /** Demi-taille max de l'image sur le bloc : 6/16 → image de 12 px dans un cadre de 14 px. */
    private static final float HALF = 6F / 16F;
    /** Face avant de la plaque (z = 15/16 du bloc, soit +7/16 depuis le centre), légèrement décalée. */
    private static final float Z = 7F / 16F - 0.002F;

    public AfficheRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(AfficheBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        if (!be.hasImage()) return;
        ImageCache.Entry img = ImageCache.get(be.getImage());
        if (!img.ready() || img.texture() == null) return;

        Direction facing = be.getBlockState().getValue(AfficheBlock.FACING);

        float hw = HALF, hh = HALF;
        if (img.width() >= img.height()) hh = HALF * img.height() / (float) img.width();
        else hw = HALF * img.width() / (float) img.height();

        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        // Repère local : l'affiche regarde vers -Z (cas NORD), puis on tourne selon FACING.
        pose.mulPose(Axis.YP.rotationDegrees(180F - facing.toYRot()));

        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(img.texture()));
        // Vu de face (depuis -Z), la gauche de l'image est en +X.
        vertex(vc, p,  hw, -hh, 0F, 1F, packedLight);
        vertex(vc, p, -hw, -hh, 1F, 1F, packedLight);
        vertex(vc, p, -hw,  hh, 1F, 0F, packedLight);
        vertex(vc, p,  hw,  hh, 0F, 0F, packedLight);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float u, float v, int light) {
        vc.addVertex(p, x, y, Z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(p, 0F, 0F, -1F);
    }
}
