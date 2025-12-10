package io.github.vickye2.kcounter.client.screens;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.client.util.DamageSnapshotList;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.KillCamFinishedPacket;
import io.github.vickye2.kcounter.player.HitboxRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static io.github.vickye2.kcounter.client.ClientConfigCache.*;
import static io.github.vickye2.kcounter.client.ClientStatsCache.getTeam;
import static io.github.vickye2.kcounter.client.util.DrawUtil.drawOutlinedBar;
import static io.github.vickye2.kcounter.client.util.DrawUtil.lerpColorList;

public class KillCamScreen extends Screen {

    public static final int PANEL_WIDTH = 230;
    private final Entity cameraTarget;
    private final int durationTicks;
    private final List<HitboxRegistry.PlayerDamageProfile.HitInfo> enemyE;
    private int ticksLeft;
    private final HitboxRegistry.PlayerDamageProfile profile;
    private final List<Entity> teammateEntities = new ArrayList<>();

    private Integer panelX, panelY, PANEL_HEIGHT;

    private final Minecraft mc;
    private final Entity originalCamera;
    private DamageSnapshotList snapList;
    private boolean canCloseByEsc = false;
    private Button closeButton;
    private boolean hasTeamWithValidPlayers;
    private int runAtTick;
    private boolean shouldRunTeamSwitch;

    public KillCamScreen(Entity target, int durationTicks, HitboxRegistry.PlayerDamageProfile profile, List<HitboxRegistry.PlayerDamageProfile.HitInfo> enemyEncounters) {
        // title won't show by default, components draw manually
        super(Component.literal("KillCam"));
        this.mc = Minecraft.getInstance();
        this.cameraTarget = target;
        this.durationTicks = Math.max(0, durationTicks + dimTimeTicks);
        this.ticksLeft = this.durationTicks;
        this.profile = profile;
        this.enemyE = enemyEncounters;

        // capture the current camera entity - null-safe
        this.originalCamera = mc.cameraEntity;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    public void addTeamCycle() {
        getTeam(mc.player.getUUID()).ifPresent( team -> {
            team.getMembers().forEach(mate -> {
                var possiblePlayer = mc.level.getPlayerByUUID(mate);
                if (possiblePlayer != null) {
                    teammateEntities.add(possiblePlayer);
                    this.hasTeamWithValidPlayers = true;
                }
            });
        });

        Button cycleLeftTeamBtn = Button.builder(Component.literal("<"), b -> {
                    int index = teammateEntities.indexOf(mc.cameraEntity);
                    if (index == -1) index = 0;
                    if (index == 0) {
                        mc.setCameraEntity(teammateEntities.get(teammateEntities.size() - 1));
                    } else {
                        mc.setCameraEntity(teammateEntities.get(index - 1));
                    }
                })
                .bounds((this.width / 2) - 75, this.height - 40, 20, 20)
                .build();
        Button cycleRightTeamBtn = Button.builder(Component.literal(">"), b -> {
                    int index = teammateEntities.indexOf(mc.cameraEntity);
                    if (index == teammateEntities.size() - 1) {
                        mc.setCameraEntity(teammateEntities.get(0));
                    } else {
                        mc.setCameraEntity(teammateEntities.get(index + 1));
                    }
                })
                .bounds((this.width / 2) + 120, this.height - 40, 20, 20)
                .build();

        this.addRenderableWidget(cycleLeftTeamBtn);
        this.addRenderableWidget(cycleRightTeamBtn);

        cycleRightTeamBtn.active = hasTeamWithValidPlayers;
        cycleLeftTeamBtn.active = hasTeamWithValidPlayers;

        cycleRightTeamBtn.visible = hasTeamWithValidPlayers;
        cycleLeftTeamBtn.visible = hasTeamWithValidPlayers;

        if (hasTeamWithValidPlayers) {
            mc.setCameraEntity(teammateEntities.get(0));
        }
    }

    @Override
    public void init() {
        super.init();
        if (spectateLineUpOnKillCam == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.TEAMMATE) {
            addTeamCycle();
        }
        else if (spectateLineUpOnKillCam == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.KILLER_TO_TEAMMATE) {
            mc.setCameraEntity(cameraTarget);
            int delayTicks = durationTicks;
            this.ticksLeft = durationTicks;

            this.runAtTick = delayTicks;
            this.shouldRunTeamSwitch = true;
        }
        else if (cameraTarget != null && mc.level != null
                && spectateLineUpOnKillCam == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.KILLER) {
            mc.setCameraEntity(cameraTarget);
        }

        if (waitForUserIntervention) {
            closeButton = Button.builder(Component.literal("Respawn"), b -> closeKillCam())
                    .bounds((this.width / 2) - 45, this.height - 40, 90, 20)
                    .build();
            this.addRenderableWidget(closeButton);
            closeButton.active = ticksLeft <= 0;
        }

        this.panelX = this.width - PANEL_WIDTH - 10;
        this.panelY = 60;
        this.PANEL_HEIGHT = 140;
        this.snapList = new DamageSnapshotList(mc, true,
                PANEL_WIDTH,
                () -> PANEL_HEIGHT,
                panelY + 10,
                panelY + PANEL_HEIGHT,
                60
        ) {
            @Override
            public int getRowLeft() {
                return panelX;
            }
            @Override
            public int getRowWidth() {
                return PANEL_WIDTH;
            }
            @Override
            protected int getScrollbarPosition() {
                return 100000;
            }
            @Override
            public void updateSize(int width, int height, int top, int bottom) {
                // Recalculate position based on screen width
                panelX = width - PANEL_WIDTH - 10;
                panelY = 80;
                PANEL_HEIGHT = height - 160;

                super.updateSize(width, height, panelY, panelY + PANEL_HEIGHT);

                this.x0 = panelX;
                this.x1 = panelX + PANEL_WIDTH;
                this.y0 = panelY;
                this.y1 = panelY + PANEL_HEIGHT;
            }
            @Override
            public void setLeftPos(int ignored) {
                this.x0 = panelX;
                this.x1 = panelX + PANEL_WIDTH;
            }
        };
        snapList.setLeftPos(panelX);
        this.snapList.setOwner(profile.owner);
        this.snapList.setEntries(profile.hits, enemyE);
        PANEL_HEIGHT = 30 + (60 * Math.min(7, snapList.children().size()));
        this.addRenderableWidget(snapList);
    }

    @Override
    public void removed() {
        if (mc != null) {
            if (originalCamera != null && mc.level != null) {
                mc.setCameraEntity(originalCamera);
            } else {
                if (mc.player != null) mc.setCameraEntity(mc.player);
            }
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        snapList.tick();

        if (shouldRunTeamSwitch && runAtTick <= 0) {
            shouldRunTeamSwitch = false;
            addTeamCycle();
        }
        runAtTick--;

        if (waitForUserIntervention) {
            closeButton.active = ticksLeft <= 0;
        }

        if (this.ticksLeft > 0) {
            this.ticksLeft--;
        } else {
            if (!waitForUserIntervention) {
                closeKillCam();
                return;
            }
            else {
                canCloseByEsc = true;
            }
        }

        if (cameraTarget != null && !cameraTarget.isAlive()) {
            if (mc.player != null) mc.setCameraEntity(mc.player);
        }
    }

    /**
     * Close and restore camera immediately.
     */
    public void closeKillCam() {
        if (mc != null) {
            if (originalCamera != null && mc.level != null) {
                mc.setCameraEntity(originalCamera);
            } else if (mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            PacketHandler.INSTANCE.sendToServer(new KillCamFinishedPacket());
            mc.setScreen(null);
        }
    }

    @Override
    public void renderBackground(@NotNull GuiGraphics gui) {
        gui.fill(0, 0, this.width, this.height, 0x66330000);
    }

    int consumedDimTicks = 0;

    @Override
    public void render(@NotNull GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        if (dimBeforeSwitchingCamera && consumedDimTicks < dimTimeTicks) {
            int dimColor = lerpColorList(
                    (float) consumedDimTicks / (dimTimeTicks - 1),
                    List.of(
                            0x00000000,
                            0xFF000000
                    )
            );
            gui.fill(0, 0, this.width, this.height, dimColor);
            consumedDimTicks++;
        }
        else {
            this.renderBackground(gui);

            gui.fill(panelX - 6, panelY - 6, panelX + PANEL_WIDTH + 6, panelY + PANEL_HEIGHT + 6, 0x88000000); // semi-transparent bg
            gui.fill(panelX - 5, panelY - 5, panelX + PANEL_WIDTH + 5, panelY + PANEL_HEIGHT + 5, 0xBB111111);

            String header = "KillCam " + (cameraTarget != null ? "— " + cameraTarget.getName().getString() : "— SELF");
            gui.drawString(this.font, header, panelX + 2, panelY - 2, 0xFFFFFF);

            if (!waitForUserIntervention) {
                String time = "Respawning in " + (ticksLeft / 20) + "s";
                gui.drawString(this.font, time, (this.width / 2) - 45, this.height - 50, 0xFFDD88);
            }

            int innerWidth = 200;
            int innerHeight = 9;
            int outlineThickness = 1;
            int innerPadding = 1;
            int gapBetween = 50;

            int baseX = (width / 2) - ((innerWidth + (outlineThickness * 2) + (gapBetween / 2)));
            int y = height - 70;

            float progress = (float) ticksLeft / (float) durationTicks;
            int outlineColor = 0xFFFFFFFF;
            int innerBgColor = 0x00000000;
            int fillColor = lerpColorList(progress, List.of(
                    0xFFDDDDDD,
                    0xFFAA9999,
                    0xFF667766
            ));

            drawOutlinedBar(gui,
                    baseX, y,
                    innerWidth, innerHeight,
                    outlineThickness, innerPadding,
                    progress,
                    outlineColor, innerBgColor, fillColor,
                    true);

            int rightOuterX = baseX + (innerWidth + outlineThickness * 2) + gapBetween;

            drawOutlinedBar(gui,
                    rightOuterX, y,
                    innerWidth, innerHeight,
                    outlineThickness, innerPadding,
                    progress,
                    outlineColor, innerBgColor, fillColor,
                    false);

            super.render(gui, mouseX, mouseY, partialTick);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && canCloseByEsc) { // ESC key
            closeKillCam();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
