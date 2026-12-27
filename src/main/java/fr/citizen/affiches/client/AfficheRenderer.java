package fr.citizen.affiches.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.citizen.affiches.CitizenAffiches;
import fr.citizen.affiches.block.AfficheBlock;
import fr.citizen.affiches.block.AfficheBlockEntity;
import fr.citizen.affiches.block.TableauBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Dessine l'image de l'affiche directement sur le mur (en petit, dans le cadre). */
public class AfficheRenderer implements BlockEntityRenderer<AfficheBlockEntity> {

    /** Demi-taille max de l'image sur le bloc : 6/16 → image de 12 px dans un cadre de 14 px. */
    private static final float HALF = 6F / 16F;
    /** Face avant de la plaque (z = 15/16 du bloc, soit +7/16 depuis le centre), légèrement décalée. */
    private static final float Z = 7F / 16F - 0.002F;
    /** Sur un tableau : image un peu plus grande, posée sur une feuille, devant un panneau de 2 px. */
    private static final float BOARD_HALF = 6.5F / 16F;
    private static final float BOARD_MARGIN = 0.5F / 16F;
    private static final float BOARD_PAPER_Z = 6F / 16F - 0.01F;
    private static final float BOARD_Z = 6F / 16F - 0.02F;
    private static final ResourceLocation PAPER =
            ResourceLocation.fromNamespaceAndPath(CitizenAffiches.MODID, "textures/block/affiche_fond.png");

    public AfficheRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(AfficheBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        if (!be.hasImage()) return;
        ImageCache.Entry img = ImageCache.get(be.getImage());
        if (!img.ready() || img.texture() == null) return;

        Direction facing = be.getBlockState().getValue(AfficheBlock.FACING);

        boolean board = be instanceof TableauBlockEntity;
        float half = board ? BOARD_HALF : HALF;
        float hw = half, hh = half;
        if (img.width() >= img.height()) hh = half * img.height() / (float) img.width();
        else hw = half * img.width() / (float) img.height();

        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        // Repère local : l'affiche regarde vers -Z (cas NORD), puis on tourne selon FACING.
        pose.mulPose(Axis.YP.rotationDegrees(180F - facing.toYRot()));

        PoseStack.Pose p = pose.last();
        if (board) {
            quad(buffers.getBuffer(RenderType.entityCutoutNoCull(PAPER)), p,
                    hw + BOARD_MARGIN, hh + BOARD_MARGIN, BOARD_PAPER_Z, packedLight);
        }
        quad(buffers.getBuffer(RenderType.entityCutoutNoCull(img.texture())), p, hw, hh, board ? BOARD_Z : Z, packedLight);
        pose.popPose();
    }

    /** Vu de face (depuis -Z), la gauche de l'image est en +X. */
    private static void quad(VertexConsumer vc, PoseStack.Pose p, float hw, float hh, float z, int light) {
        vertex(vc, p,  hw, -hh, z, 0F, 1F, light);
        vertex(vc, p, -hw, -hh, z, 1F, 1F, light);
        vertex(vc, p, -hw,  hh, z, 1F, 0F, light);
        vertex(vc, p,  hw,  hh, z, 0F, 0F, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int light) {
        vc.addVertex(p, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(p, 0F, 0F, -1F);
    }
}
