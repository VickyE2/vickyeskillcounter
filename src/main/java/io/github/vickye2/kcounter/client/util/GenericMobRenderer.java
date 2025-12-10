package io.github.vickye2.kcounter.client.util;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

public class GenericMobRenderer {

    /**
     * Render a mob's face on a GUI.
     * @param gui The GuiGraphics used for rendering
     * @param entity Any living entity in Minecraft
     * @param x X position on the GUI
     * @param y Y position on the GUI
     * @param scale Size of the rendered face
     */
    public static void renderMobFaceOnGUI(GuiGraphics gui, LivingEntity entity, int x, int y, int scale) {
        Minecraft mc = Minecraft.getInstance();
        // Get the entity's render dispatcher and renderer
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        @SuppressWarnings("unchecked")
        LivingEntityRenderer<LivingEntity, ?> renderer =
                (LivingEntityRenderer<LivingEntity, ?>) dispatcher.getRenderer(entity);

        if (renderer != null) {
            gui.blit(renderer.getTextureLocation(entity),
                    x, y, 0, 0,
                    16 * scale, 16 * scale, 16 * scale, 16 * scale);
        }
    }

    /**
     * Render a 3D mob entity in world space (optional, advanced)
     * @param poseStack The PoseStack for transformations
     * @param entity Any LivingEntity
     * @param scale Scaling factor
     */
    public static void renderMobInWorld(PoseStack poseStack, LivingEntity entity, float scale) {
        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        dispatcher.render(entity, 0, 0, 0, 0, 1.0F, poseStack, mc.renderBuffers().bufferSource(), 15728880);
        // This will render the full 3D model in the world or GUI context (e.g., for in-screen preview)
    }
}
