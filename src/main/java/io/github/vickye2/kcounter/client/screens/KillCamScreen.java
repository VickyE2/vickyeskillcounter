package io.github.vickye2.kcounter.client.screens;

import io.github.vickye2.kcounter.KillCounterConfig;
import io.github.vickye2.kcounter.client.ui.render.Colors;
import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.render.UiMetrics;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.client.ui.widget.TacticalButton;
import io.github.vickye2.kcounter.client.ui.widget.ThemeSelectorWidget;
import io.github.vickye2.kcounter.client.util.DamageSnapshotList;
import io.github.vickye2.kcounter.client.util.DamageSnapshotListEntry;
import io.github.vickye2.kcounter.damage.DamageTracker;
import io.github.vickye2.kcounter.network.PacketHandler;
import io.github.vickye2.kcounter.network.packets.KillCamFinishedPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static io.github.vickye2.kcounter.client.ClientConfigCache.*;
import static io.github.vickye2.kcounter.client.ClientStatsCache.getTeam;
import static io.github.vickye2.kcounter.client.util.DrawUtil.lerpColorList;

/**
 * The KillCam screen in the shared tactical style. All KillCam behaviour is preserved:
 * spectate line-ups (killer, teammate, killer-then-teammate), the dim-before-switch phase, the
 * respawn countdown, wait-for-user respawn, ESC after the timer and camera restoration.
 *
 * <h2>Layout (everything derives from {@link UiMetrics}, nothing is absolute)</h2>
 * <pre>
 *  [SETTINGS]            ELIMINATED BY / NAME  (top centre)        [ DAMAGE REPORT ]
 *  [ENCOUNTER]            SPECTATING  name [i/n]                    [  list         ]
 *                                                                   [  list         ]
 *            ====== bar ==== [ RESPAWNING IN 3s ] ==== bar ======
 *                         [ &lt; ]   [ RESPAWN ]   [ &gt; ]
 * </pre>
 *
 * <h2>Behaviour changes versus the previous version</h2>
 * <ul>
 *   <li>The dim phase counts client ticks, not rendered frames.</li>
 *   <li>Resizing the window no longer restarts the countdown or the camera line-up.</li>
 *   <li>The "killer died, return to own camera" fallback only applies while the killer is the
 *       current camera.</li>
 * </ul>
 */
public class KillCamScreen extends Screen {

    /** Design width of the damage panel in design units. */
    public static final int PANEL_WIDTH = 230;

    private final Entity cameraTarget;
    private final int durationTicks;
    private int ticksLeft;
    private final DamageTracker.PlayerDamageProfile profile;
    private final List<Entity> teammateEntities = new ArrayList<>();

    private final Minecraft mc;
    private final Entity originalCamera;
    private DamageSnapshotList snapList;
    private TacticalButton closeButton;
    private TacticalButton settingsButton;
    private ThemeSelectorWidget themeSelector;

    private boolean canCloseByEsc = false;
    private boolean hasTeamWithValidPlayers;
    private boolean teamCycleActive;
    private boolean sessionStarted;
    private boolean settingsOpen;
    private boolean shouldRunTeamSwitch;
    private int runAtTick;
    private int consumedDimTicks = 0;

    private UiMetrics m;

    // Layout, recomputed in init().
    private float topX, topY, topW, topH;
    private float chipY, chipH;
    private float sumX, sumY, sumW, sumH;
    private float panelX, panelY, panelW, panelH, hdrH;
    private int listX, listY, listW, listH, itemH;
    private float barsY, timerCx;
    private int entryCount;

    /**
     * @param target        entity to spectate (the killer), may be null for self-inflicted deaths
     * @param durationTicks length of the KillCam in ticks, excluding the dim phase
     * @param profile       the damage report to show
     */
    public KillCamScreen(Entity target, int durationTicks, DamageTracker.PlayerDamageProfile profile) {
        super(Component.literal("KillCam"));
        this.mc = Minecraft.getInstance();
        this.cameraTarget = target;
        this.durationTicks = Math.max(0, durationTicks + dimTimeTicks);
        this.ticksLeft = this.durationTicks;
        this.profile = profile;
        this.originalCamera = mc.cameraEntity;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ setup

    @Override
    public void init() {
        super.init();
        m = UiMetrics.current();
        if (!sessionStarted) {
            sessionStarted = true;
            startSpectateSession();
        }
        computeLayout();
        buildDamagePanel();
        if (teamCycleActive) addTeamCycleButtons();
        buildControls();
    }

    /** Applies the configured camera line-up once, on first init. */
    private void startSpectateSession() {
        var mode = spectateLineUpOnKillCam;
        if (mode == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.TEAMMATE) {
            activateTeamCycle();
        } else if (mode == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.KILLER_TO_TEAMMATE) {
            mc.setCameraEntity(cameraTarget);
            this.ticksLeft = durationTicks;
            this.runAtTick = durationTicks;
            this.shouldRunTeamSwitch = true;
        } else if (cameraTarget != null && mc.level != null
                && mode == KillCounterConfig.ServerConfig.KillCamSpectateLineUp.KILLER) {
            mc.setCameraEntity(cameraTarget);
        }
    }

    private void collectTeammates() {
        teammateEntities.clear();
        hasTeamWithValidPlayers = false;
        if (mc.player == null || mc.level == null) return;
        getTeam(mc.player.getUUID()).ifPresent(team -> team.getMembers().forEach(mate -> {
            var possiblePlayer = mc.level.getPlayerByUUID(mate);
            if (possiblePlayer != null) {
                teammateEntities.add(possiblePlayer);
                this.hasTeamWithValidPlayers = true;
            }
        }));
    }

    private void activateTeamCycle() {
        collectTeammates();
        teamCycleActive = true;
        if (hasTeamWithValidPlayers) mc.setCameraEntity(teammateEntities.get(0));
    }

    private void addTeamCycleButtons() {
        if (!hasTeamWithValidPlayers) return;
        int bw = m.u(24);
        int bh = m.u(20);
        int by = height - m.margin - bh;
        int cx = width / 2;
        int gap = m.u(51);
        addRenderableWidget(new TacticalButton(cx - gap - bw, by, bw, bh, Component.literal("<"),
                TacticalButton.Style.SECONDARY, () -> cycleTeammate(-1)));
        addRenderableWidget(new TacticalButton(cx + gap, by, bw, bh, Component.literal(">"),
                TacticalButton.Style.SECONDARY, () -> cycleTeammate(1)));
    }

    private void cycleTeammate(int dir) {
        if (teammateEntities.isEmpty()) return;
        int index = teammateEntities.indexOf(mc.getCameraEntity());
        int next;
        if (dir < 0) {
            next = index <= 0 ? teammateEntities.size() - 1 : index - 1;
        } else {
            next = (index + 1) % teammateEntities.size();
        }
        mc.setCameraEntity(teammateEntities.get(next));
    }

    private void computeLayout() {
        int mg = m.margin;

        topH = m.u(34);
        topW = Math.max(m.u(130), Math.min(m.u(230), width - 2 * (mg * 2 + m.u(112))));
        topX = (width - topW) / 2f;
        topY = mg;
        chipH = m.u(14);
        chipY = topY + topH + m.u(5);

        sumW = m.u(112);
        sumX = mg;
        sumY = mg + m.u(18) + m.u(6);
        sumH = m.u(7) * 2 + m.u(14) + m.u(3) + 3 * (m.u(13) + m.u(2));

        barsY = height - mg - m.u(52);
        timerCx = width / 2f;
    }

    private void buildDamagePanel() {
        float pad = m.u(7);
        hdrH = m.u(16);
        panelW = Math.max(m.u(150), Math.min(m.u(PANEL_WIDTH), Math.round(width * 0.42f)));
        panelX = width - m.margin - panelW;
        panelY = chipY + chipH + m.u(8);

        listW = Math.round(panelW - 2 * pad - m.u(4));
        float entryScale = listW / DamageSnapshotListEntry.DESIGN_WIDTH;
        itemH = Math.max(12, Math.round(DamageSnapshotListEntry.DESIGN_HEIGHT * entryScale) + 4);

        snapList = new DamageSnapshotList(mc, false, listW, () -> listH, 0, 100, itemH);
        snapList.setOwner(profile.owner);
        snapList.setEntries(profile);
        entryCount = snapList.children().size();

        float maxBottom = barsY - m.u(8);
        float available = maxBottom - panelY - 2 * pad - hdrH - m.u(2);
        int fit = Math.max(1, (int) ((available - 4) / itemH));
        int rows = Math.max(1, Math.min(Math.min(7, Math.max(1, entryCount)), fit));
        listH = 4 + rows * itemH;
        panelH = hdrH + 2 * pad + m.u(2) + listH;
        listX = Math.round(panelX + pad);
        listY = Math.round(panelY + pad + hdrH + m.u(2));
        snapList.setBounds(listX, listY, listW, listH);
        addRenderableWidget(snapList);
    }

    private void buildControls() {
        int cx = width / 2;
        int bw = m.u(90);
        int bh = m.u(20);
        int by = height - m.margin - bh;

        if (waitForUserIntervention) {
            closeButton = new TacticalButton(cx - bw / 2, by, bw, bh, Component.literal("Respawn"),
                    TacticalButton.Style.PRIMARY, this::closeKillCam);
            closeButton.active = ticksLeft <= 0;
            addRenderableWidget(closeButton);
        } else {
            closeButton = null;
        }

        settingsButton = new TacticalButton(m.margin, m.margin, m.u(96), m.u(18),
                Component.literal("Settings"), TacticalButton.Style.SECONDARY, () -> {
            settingsOpen = !settingsOpen;
            themeSelector.visible = settingsOpen;
            themeSelector.active = settingsOpen;
            settingsButton.setSelected(settingsOpen);
        });
        settingsButton.setSelected(settingsOpen);
        themeSelector = new ThemeSelectorWidget(m.margin, m.margin + m.u(18) + m.u(4), m.u(160));
        themeSelector.visible = settingsOpen;
        themeSelector.active = settingsOpen;
        addRenderableWidget(settingsButton);
        addRenderableWidget(themeSelector);
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void removed() {
        if (mc != null) {
            if (originalCamera != null && mc.level != null) {
                mc.setCameraEntity(originalCamera);
            } else if (mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
        }
        super.removed();
    }

    private boolean inDimPhase() {
        return dimBeforeSwitchingCamera && consumedDimTicks < dimTimeTicks;
    }

    @Override
    public void tick() {
        super.tick();
        if (snapList != null) snapList.tick();

        if (inDimPhase()) consumedDimTicks++;

        if (shouldRunTeamSwitch && runAtTick <= 0) {
            shouldRunTeamSwitch = false;
            activateTeamCycle();
            addTeamCycleButtons();
        }
        runAtTick--;

        if (waitForUserIntervention && closeButton != null) {
            closeButton.active = ticksLeft <= 0;
        }

        if (this.ticksLeft > 0) {
            this.ticksLeft--;
        } else if (!waitForUserIntervention) {
            closeKillCam();
            return;
        } else {
            canCloseByEsc = true;
        }

        if (cameraTarget != null && !cameraTarget.isAlive() && mc.getCameraEntity() == cameraTarget) {
            if (mc.player != null) mc.setCameraEntity(mc.player);
        }
    }

    private boolean finishSent = false;

    /** Closes the screen, restores the camera and tells the server the KillCam finished. */
    public void closeKillCam() {
        if (finishSent) {
            return;
        }

        finishSent = true;
        if (closeButton != null) {
            closeButton.active = false;
        }
        PacketHandler.INSTANCE.sendToServer(
                new KillCamFinishedPacket()
        );
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (inDimPhase()) return false;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // ESC
            if (settingsOpen) {
                settingsOpen = false;
                themeSelector.visible = false;
                themeSelector.active = false;
                settingsButton.setSelected(false);
                return true;
            }
            if (canCloseByEsc) {
                closeKillCam();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(@NotNull GuiGraphics gui) {
        TacticalPalette p = TacticalRenderer.of(gui).palette();
        gui.fill(0, 0, this.width, this.height, p.screenTint());
        gui.fillGradient(0, 0, width, height / 3, 0xB0000000, 0x00000000);
        gui.fillGradient(0, height * 2 / 3, width, height, 0x00000000, 0xB0000000);
    }

    @Override
    public void render(@NotNull GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        TacticalRenderer r = TacticalRenderer.of(gui);

        if (inDimPhase()) {
            renderDim(gui, r, partialTick);
            return;
        }

        renderBackground(gui);
        drawTopBanner(r);
        drawSpectatorChip(r);
        drawSummary(r);
        drawDamagePanel(r);
        drawTimer(r, partialTick);
        super.render(gui, mouseX, mouseY, partialTick);
        drawListScrollbar(r);
        DamageSnapshotListEntry.renderPendingTooltip(gui, mouseX, mouseY);
    }

    /** Fade to black with a centred ELIMINATED mark, over {@code dimTimeTicks}. */
    private void renderDim(GuiGraphics gui, TacticalRenderer r, float partialTick) {
        float t = dimTimeTicks <= 0 ? 1f
                : Math.min(1f, (consumedDimTicks + partialTick) / (float) dimTimeTicks);
        int dimColor = lerpColorList(t, List.of(0x00000000, 0xFF000000));
        gui.fill(0, 0, width, height, dimColor);
        TacticalPalette p = r.palette();
        r.setAlpha(Math.min(1f, t * 1.5f));
        float scale = r.ts(r.layout().fontDisplay());
        r.textCentered(r.label("Eliminated"), width / 2f, height / 2f - 4f * scale, p.primary(), scale, true);
        r.setAlpha(1f);
    }

    private void drawTopBanner(TacticalRenderer r) {
        TacticalPalette p = r.palette();
        float pad = r.uf(7);
        PanelShape shape = r.panelShape(topX, topY, topW, topH);
        r.frame(shape, p.surface(), p.border(), p.borderDim());
        r.cornerBrackets(topX - r.uf(3), topY - r.uf(3), topW + r.uf(6), topH + r.uf(6), r.uf(6), p.primary());

        float inset = r.frameInset() + r.uf(2);
        float blockW = r.uf(52);
        float bx = topX + inset;
        float by = topY + inset;
        float bh = topH - 2 * inset;
        PanelShape block = r.slantShape(bx, by, blockW, bh);
        r.fillShape(block, p.primary());
        float ls = r.ts(r.layout().fontLabel());
        float lw = r.textWidth(r.label("KillCam"), ls, true);
        r.text(r.label("KillCam"), bx + (blockW - lw) / 2f, r.centeredTextY(by, bh, ls), p.textOnAccent(), ls, true);

        float tx = bx + blockW + pad;
        float maxW = topX + topW - inset - pad - tx;
        String caption = cameraTarget != null ? "Eliminated by" : "Elimination";
        String name = cameraTarget != null ? cameraTarget.getName().getString() : "Self";
        r.text(r.label(caption), tx, by + r.uf(2), p.textMuted(), ls, false);
        r.textFit(name, tx, by + r.uf(12), maxW, p.textPrimary(), r.ts(r.layout().fontTitle()), true);
    }

    private void drawSpectatorChip(TacticalRenderer r) {
        TacticalPalette p = r.palette();
        Entity cam = mc.getCameraEntity();
        String camName = cam == null ? "-" : cam.getName().getString();
        String index = "";
        if (teamCycleActive && hasTeamWithValidPlayers) {
            int i = teammateEntities.indexOf(cam);
            if (i >= 0) index = "  " + (i + 1) + "/" + teammateEntities.size();
        }
        float ls = r.ts(r.layout().fontLabel());
        String lead = r.label("Spectating");
        float lw = r.textWidth(lead, ls, true);
        float nw = r.textWidth(camName + index, ls, true);
        float gap = r.uf(6);
        float w = lw + nw + gap + r.uf(18);
        float x = width / 2f - w / 2f;
        PanelShape chip = r.plateShape(x, chipY, w, chipH);
        r.frame(chip, p.surface(), p.border(), Colors.alpha(p.borderDim(), 0.0f));
        float ty = r.centeredTextY(chipY, chipH, ls);
        r.text(lead, chip.contentLeft(r.uf(6)), ty, p.textMuted(), ls, true);
        r.text(camName + index, chip.contentLeft(r.uf(6)) + lw + gap, ty, p.accent(), ls, true);
    }

    private void drawSummary(TacticalRenderer r) {
        TacticalPalette p = r.palette();
        float taken = 0f;
        float dealt = 0f;
        for (var s : profile.received.values()) taken += s.totalDamage;
        for (var s : profile.dealt.values()) dealt += s.totalDamage;

        PanelShape panel = r.panelShape(sumX, sumY, sumW, sumH);
        r.frame(panel, p.surface(), p.border(), p.borderDim());
        float pad = r.uf(7);
        r.headerBar(sumX + pad, sumY + pad, sumW - 2 * pad, r.uf(14), "Encounter", null);
        float y = sumY + pad + r.uf(14) + r.uf(3);
        float rowH = r.uf(13);
        r.statChip(sumX + pad, y, sumW - 2 * pad, rowH, "Taken", fmt(taken), p.death());
        r.statChip(sumX + pad, y + rowH + r.uf(2), sumW - 2 * pad, rowH, "Dealt", fmt(dealt), p.kill());
        r.statChip(sumX + pad, y + 2 * (rowH + r.uf(2)), sumW - 2 * pad, rowH, "Sources",
                Integer.toString(profile.received.size()), p.textPrimary());
    }

    private static String fmt(float v) {
        return v == Math.floor(v) ? Integer.toString((int) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private void drawDamagePanel(TacticalRenderer r) {
        TacticalPalette p = r.palette();
        float pad = r.uf(7);
        PanelShape panel = r.panelShape(panelX, panelY, panelW, panelH);
        r.frame(panel, p.surface(), p.border(), p.borderDim());
        r.headerBar(panelX + pad, panelY + pad, panelW - 2 * pad, hdrH, "Damage report",
                entryCount + (entryCount == 1 ? " source" : " sources"));
        if (entryCount == 0) {
            float s = r.ts(r.layout().fontLabel());
            r.textCentered(r.label("No damage recorded"), panelX + panelW / 2f,
                    listY + listH / 2f - 4f * s, p.textMuted(), s, false);
        }
    }

    private void drawListScrollbar(TacticalRenderer r) {
        int max = snapList.getMaxScroll();
        if (max <= 0) return;
        TacticalPalette p = r.palette();
        float trackX = listX + listW + r.uf(1);
        float t = r.hair(2);
        r.fillRect(trackX, listY, t, listH, Colors.alpha(p.borderDim(), 0.6f));
        float contentH = 4f + entryCount * itemH;
        float thumbH = Math.max(r.uf(10), listH * Math.min(1f, listH / contentH));
        float thumbY = listY + (listH - thumbH) * (float) (snapList.getScrollAmount() / max);
        r.fillRect(trackX, thumbY, t, thumbH, p.primary());
    }

    private void drawTimer(TacticalRenderer r, float partialTick) {
        TacticalPalette p = r.palette();
        float progress = durationTicks <= 0 ? 0f
                : Math.max(0f, Math.min(1f, (ticksLeft - partialTick) / (float) durationTicks));

        float chipW = r.uf(100);
        float chipH2 = r.uf(26);
        float chipX = timerCx - chipW / 2f;
        float chipTop = barsY - r.uf(9);
        boolean ready = ticksLeft <= 0;

        // PanelShape chip = r.plateShape(chipX, chipTop, chipW, chipH2);
        // r.frame(chip, p.surface(), ready ? p.accent() : p.border(), p.borderDim());
        // float ls = r.ts(r.layout().fontLabel());
        // String caption = ready ? "Ready" : waitForUserIntervention ? "Respawn unlocks in" : "Respawning in";
        // r.textCentered(r.label(caption), timerCx, chipTop + r.uf(3), p.textMuted(), ls, false);
        if (!ready) {
            r.textCentered(((ticksLeft + 19) / 20) + "s", timerCx, chipTop - r.uf(5),
                    p.textPrimary(), r.ts(r.layout().fontTitle()), true);
        } else {
            r.textCentered(r.label(waitForUserIntervention ? "Press respawn" + (canCloseByEsc ? " or Esc" : "") : "Respawning"), timerCx,
                    chipTop - r.uf(5), p.accent(), r.ts(r.layout().fontBody()), true);
        }

        // Flanking bars, anchored toward the centre (same as before).
        float gap = r.uf(6);
        float leftReserve = sumX + sumW + r.uf(8);
        float room = timerCx - chipW / 2f - gap - Math.min(leftReserve, timerCx / 2f);
        float barW = Math.max(r.uf(60), Math.min(r.uf(200), room));
        float barH = r.uf(8);
        float barY = chipTop + (chipH2 - barH) / 2f;
        int fill = lerpColorList(progress, List.of(p.accent(), p.primary(), p.secondary()));
        r.progressBar(chipX - gap - barW, barY, barW, barH, progress, fill, 0x00000000, true);
        r.progressBar(chipX + chipW + gap, barY, barW, barH, progress, fill, 0x00000000, false);

        // if (canCloseByEsc) {
        //     float w = r.keyCap(0, -100, "ESC", "Respawn"); // measure off-screen
        //     r.keyCap(timerCx - w / 2f, height - m.margin - m.u(20) - m.u(16), "ESC", "Respawn");
        // }
    }
}