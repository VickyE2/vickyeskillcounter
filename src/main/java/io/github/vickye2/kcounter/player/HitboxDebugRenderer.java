package io.github.vickye2.kcounter.player;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public class HitboxDebugRenderer extends EntityRenderer<HitboxEntity> {

    public HitboxDebugRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        System.out.println("HitboxDebugRenderer constructed");
    }

    @Override
    public void render(HitboxEntity e, float yaw, float partialTicks, @NotNull PoseStack poseStack, MultiBufferSource buf, int light) {
        if (e.getRegion() == null) return;
        if (true) return;

        // interpolated entity position
        double entX = Mth.lerp(partialTicks, e.xOld, e.getX());
        double entY = Mth.lerp(partialTicks, e.yOld, e.getY());
        double entZ = Mth.lerp(partialTicks, e.zOld, e.getZ());

        // camera position
        Vec3 camPos = this.entityRenderDispatcher.camera.getPosition();
        double camX = camPos.x;
        double camY = camPos.y;
        double camZ = camPos.z;

        float width = e.getBoxWidth();
        float height = e.getBoxHeight();
        float depth = e.getBoxDepth();

        AABB local = new AABB(-width / 2.0, 0.0, -width / 2.0, width / 2.0, height, width / 2.0);

        float r = 0f, g = 0f, b = 0f;
        switch (e.getRegion()) {
            case HEAD -> r = 1f;
            case TORSO -> { r = 0.65f; g = 0.4f; }
            case ARM_LEFT, ARM_RIGHT -> g = 1f;
            case LEG_LEFT, LEG_RIGHT -> b = 1f;
        }

        poseStack.pushPose();
        poseStack.translate(entX - camX, entY - camY, entZ - camZ);

        poseStack.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);

        VertexConsumer v = buf.getBuffer(RenderType.debugLineStrip(0.5));
        LevelRenderer.renderLineBox(poseStack, v, local, r, g, b, 1.0f);

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();

        poseStack.popPose();
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull HitboxEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}