package io.github.vickye2.kcounter.client.util;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.player.HitboxRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

public class DamageSnapshotListEntry extends ContainerObjectSelectionList.Entry<DamageSnapshotListEntry> {

    public final HitboxRegistry.PlayerDamageProfile.CombinedHit combined;
    private final UUID otherPlayer;
    private final DamageSnapshotList list;
    private final UUID main_owner;
    private ResourceLocation skinTex;
    private Entity killerEntity;
    private boolean upsideDown = false;
    private boolean showHat = false;

    public DamageSnapshotListEntry(UUID otherPlayer, HitboxRegistry.PlayerDamageProfile.CombinedHit combined, UUID owner, DamageSnapshotList list) {
        this.otherPlayer = otherPlayer;
        this.combined = combined;
        this.list = list;
        this.main_owner = owner;
    }

    @Override
    public void renderBack(@NotNull GuiGraphics gui, int index, int y, int x, int width, int height,
                           int mouseX, int mouseY, boolean hovered, float partialTicks) {
        // gui.fill(x, y, width, height, main_owner == otherPlayer ? 0xFF44AA44 : 0xFF222222);
    }

    @Override
    public void render(@NotNull GuiGraphics gui, int index, int y, int x, int width, int height,
                       int mouseX, int mouseY, boolean hovered, float partialTicks) {
        gui.fill(x, y, width, height, main_owner == otherPlayer ? 0xFF44AA44 : 0xFF222222);
        Minecraft mc = Minecraft.getInstance();
        int startX = x + 5;
        int startY = y + 5;

        if (killerEntity == null) {
            if (this.combined.received.attackerIsPlayer && this.combined.received.attackerUuid != null) {
                killerEntity = mc.level.getPlayerByUUID(this.combined.received.attackerUuid);
            }
            if (killerEntity == null && this.combined.received.attackerEntityType != null &&
                    !this.combined.received.attackerEntityType.isEmpty()) {
                try {
                    ResourceLocation typeId = ResourceLocation.parse(this.combined.received.attackerEntityType);
                    EntityType<?> et = ForgeRegistries.ENTITY_TYPES.getValue(typeId);
                    if (et != null && mc.level != null) {
                        Entity tmp = et.create(mc.level);
                        if (tmp instanceof LivingEntity livingTmp) {
                            livingTmp.setCustomName(Component.literal(this.combined.received.attackerName != null &&
                                    !this.combined.received.attackerName.isEmpty() ?
                                    this.combined.received.attackerName : "MOB"));
                            killerEntity = livingTmp;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        var name = (otherPlayer == main_owner) ? "SELF" :
                        killerEntity != null ?
                                killerEntity.getName().getString() :
                                combined.received.damageList
                                    .get(combined.received.damageList.size() - 1).damageType.toUpperCase();

        int charCount = name.length();

        float maxScale = 1.3f;
        float maxChars = 10f;
        float proportion = Math.min(1f, maxChars / charCount);
        float scale = maxScale * proportion;
        int textWidth = mc.font.width(name);
        float scaledHalfWidth = (textWidth * scale) / 2f;

        gui.pose().pushPose();
        gui.pose().translate((width / 2f) + x - scaledHalfWidth, startY, 200f);
        gui.pose().scale(scale, scale, 1f);
        gui.drawString(mc.font, FormattedCharSequence.forward(name, Style.EMPTY.withBold(false)), 0, 0, 0xFFFFFFFF);
        gui.pose().popPose();


        if (killerEntity instanceof Player) {
            gui.pose().pushPose();
            gui.pose().translate(x + 5, y + ((float) height / 3), 200f);
            gui.pose().scale(1.2f, 1.2f, 1f);
            gui.drawString(mc.font, compactCount(this.combined.dealt.totalDamage), 0, 0, 0xFFFFFFFF);
            gui.pose().popPose();
        }

        gui.pose().pushPose();
        gui.pose().translate(x + width - 25, y + ((float) height / 3), 200f);
        gui.pose().scale(1.2f, 1.2f, 1f);
        gui.drawString(mc.font, compactCount(this.combined.received.totalDamage), 0, 0, 0xFFFFFFFF);
        gui.pose().popPose();

        upsideDown = false;
        showHat = false;

        if (killerEntity instanceof Player p) {
            if (skinTex == null) {
                skinTex = mc.getSkinManager().getInsecureSkinLocation(p.getGameProfile());
            }
            drawPlayerFace(gui, skinTex, showHat, upsideDown, startX + 45, (int) (startY + (height * 0.6f)));
        } else if (killerEntity instanceof LivingEntity living) {
            drawMobHead(gui, living, x + 40, y + (height));
        }

        var lastDmg = this.combined.received.damageList.get(this.combined.received.damageList.size() - 1);
        lastDmg.weaponUsed.setCount(1);

        float itemScale = 2.0f; // try a modest scale first
        gui.pose().pushPose();
        gui.pose().translate(startX, startY, 200f); // note z = 200
        gui.pose().scale(itemScale, itemScale, itemScale);
        Lighting.setupForFlatItems();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
        var model = itemRenderer.getModel(lastDmg.weaponUsed, null, null, 0);
        int packedLight = 15728880;
        itemRenderer.render(lastDmg.weaponUsed, ItemDisplayContext.GUI,
                false, gui.pose(), gui.bufferSource(), packedLight, OverlayTexture.NO_OVERLAY, model);
        gui.bufferSource().endBatch();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Lighting.setupFor3DItems();
        gui.pose().popPose();

        drawDamageRegionFor(this.combined.received.regionsHit, mc, gui, x + width - 67, y + 5, false);
        if (killerEntity instanceof Player) {
            drawDamageRegionFor(this.combined.dealt.regionsHit, mc, gui, startX + 39, y + 5, true);
        }
    }

    private void drawPlayerFace(GuiGraphics gui, ResourceLocation tex, boolean hat, boolean upsideDown, int x, int y) {
        PlayerFaceRenderer.draw(gui, tex, x, y, 8, hat, upsideDown);
    }
    private void drawMobHead(GuiGraphics gui, LivingEntity entity, int x, int y) {
        InventoryScreen.renderEntityInInventoryFollowsAngle(
                gui,                       // GuiGraphics
                x,                         // x position
                y,                         // y position
                20,                        // scale
                0f,                        // mouseX rotation
                0f,                        // mouseY rotation
                entity                     // LivingEntity
        );
    }

    public static void drawDamageRegionFor(Map<HitboxEntity.Region, AtomicInteger> positions, Minecraft mc, GuiGraphics gui, int startX, int startY, boolean isCentered) {
        int middleX = isCentered ? startX : startX + 15;

        // small helper to draw a centered box with dynamic width and centered text
        BiConsumer<Integer, Integer> drawSlot = (centerX, topY) -> {
            // no-op placeholder (we override below)
        };

        // Inline helper (Java 8-friendly)
        class SlotDrawer {
            void draw(int centerX, int boxWidth, int topY, int boxHeight, int value, int color) {
                String text = compactCount(value);
                int textW = mc.font.width(text);
                int padding = 6; // left+right padding inside box
                int halfWidth = ((boxWidth + textW + padding) / 2); // never smaller than original half width

                int left = centerX - halfWidth;
                int right = centerX + halfWidth;
                int bottom = topY + boxHeight;

                // draw box (ensure left <= right)
                gui.fill(left, topY, right, bottom, color);

                // center text inside box
                int textX = centerX - (textW / 2);
                int textY = topY + (boxHeight - 8) / 2; // font height is ~8
                gui.drawString(mc.font, text, textX, textY, 0xFFAA0000);
            }
        }
        SlotDrawer sd = new SlotDrawer();

        // HEAD (top small box)
        sd.draw(middleX, 7, startY, 14, positions.getOrDefault(HitboxEntity.Region.HEAD, new AtomicInteger(0)).get(), 0xFFAA7700);

        // TORSO (middle big box)
        sd.draw(middleX, 7, startY + 15, 24, positions.getOrDefault(HitboxEntity.Region.TORSO, new AtomicInteger(0)).get(), 0xFF00AA00);

        // LEFT / RIGHT ARMS (side boxes)
        sd.draw(middleX - 11, 5, startY + 15, 24, positions.getOrDefault(HitboxEntity.Region.ARM_LEFT, new AtomicInteger(0)).get(), 0xFF0044AA);
        sd.draw(middleX + 11, 5, startY + 15, 24, positions.getOrDefault(HitboxEntity.Region.ARM_RIGHT, new AtomicInteger(0)).get(), 0xFF0044AA);

        // LEGS (bottom)
        sd.draw(middleX - 5, 3, startY + 40, 18, positions.getOrDefault(HitboxEntity.Region.LEG_LEFT, new AtomicInteger(0)).get(), 0xFF0066AA);
        sd.draw(middleX + 5, 3,startY + 40, 18, positions.getOrDefault(HitboxEntity.Region.LEG_RIGHT, new AtomicInteger(0)).get(), 0xFF0066AA);
    }
    /** Compact formatter: 0..999 -> normal, 1_000+ -> "1k", 1_000_000+ -> "1M" */
    private static String compactCount(int n) {
        if (n < 1000) return String.valueOf(n);
        if (n < 1_000_000) {
            int k = n / 1000;
            return k + "k";
        }
        int m = n / 1_000_000;
        return m + "M";
    }
    private static String compactCount(float n) {
        if (n < 1000) return String.valueOf(n);
        if (n < 1_000_000) {
            float k = n / 1000;
            return k + "k";
        }
        float m = n / 1_000_000;
        return m + "M";
    }

    @Override
    public @NotNull List<? extends GuiEventListener> children() {
        return Collections.emptyList();
    }

    @Override
    public @NotNull List<? extends NarratableEntry> narratables() {
        return Collections.emptyList();
    }


    private void select() {
        list.setSelected(this);
    }

    public void tick() {

    }
}
