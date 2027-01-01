package io.github.vickye2.kcounter.client;

import io.github.vickye2.kcounter.client.ui.render.Colors;
import io.github.vickye2.kcounter.client.ui.render.PanelShape;
import io.github.vickye2.kcounter.client.ui.render.TacticalRenderer;
import io.github.vickye2.kcounter.client.ui.render.UiMetrics;
import io.github.vickye2.kcounter.client.ui.theme.TacticalLayout;
import io.github.vickye2.kcounter.client.ui.theme.TacticalPalette;
import io.github.vickye2.kcounter.teams.Team;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The team tab (player list) in the shared tactical style, replacing the vanilla list.
 *
 * <h2>Table layout (per column)</h2>
 * <pre>
 *  | team stripe | # | team icon | face | NAME ............ |  K  |  D  |  A  | ping |
 * </pre>
 * Every column has a fixed width and numbers are centred under their header, which fixes the
 * ragged alignment of the old list. Rows are grouped by team, then sorted by kills (descending)
 * and deaths (ascending). The local player's row is highlighted.
 *
 * <p>The table adapts to the viewport: the row count per column is limited by the available
 * height (up to 20), extra players flow into additional columns, and when columns get narrow
 * the ping column is dropped.</p>
 *
 * <p>Lives in the {@code client} package to access {@link ClientStatsCache} like
 * {@link ClientEventHandlers}.</p>
 */
public final class TeamTabRenderer {

    private static final int MAX_ROWS_PER_COLUMN = 20;

    private TeamTabRenderer() {
    }

    private record Row(PlayerInfo info, UUID id, String name, Optional<Team> team, String teamName,
                       boolean spectator, boolean self, int kills, int deaths, int assists) {
    }

    /**
     * Draws the tab. Call from the player-list overlay event after cancelling vanilla.
     *
     * @param gfx graphics context
     */
    public static void render(GuiGraphics gfx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getConnection() == null) return;

        List<Row> rows = mc.getConnection().getOnlinePlayers().stream().map(info -> {
            UUID id = info.getProfile().getId();
            Player entity = mc.level.getPlayerByUUID(id);
            Optional<Team> team = entity != null ? Team.getTeam(entity) : Optional.empty();
            var stats = ClientStatsCache.get(id);
            String name = info.getTabListDisplayName() != null
                    ? info.getTabListDisplayName().getString() : info.getProfile().getName();
            return new Row(info, id, name, team, team.map(Team::getName).orElse(""),
                    info.getGameMode() == GameType.SPECTATOR, id.equals(mc.player.getUUID()),
                    stats.kills(), stats.deaths(), stats.assists());
        }).sorted(Comparator
                .comparingInt((Row r) -> r.teamName().isEmpty() ? 1 : 0)
                .thenComparing(Row::teamName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Comparator.comparingInt(Row::kills).reversed())
                .thenComparingInt(Row::deaths)
                .thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER)).toList();
        if (rows.isEmpty()) return;

        TacticalRenderer r = TacticalRenderer.of(gfx);
        TacticalPalette pal = r.palette();
        TacticalLayout lay = r.layout();
        UiMetrics m = r.metrics();

        // ---- measure -------------------------------------------------------------
        float rowH = r.uf(lay.rowHeight());
        float titleH = r.uf(lay.headerHeight());
        float colHeadH = r.uf(11);
        float pad = r.uf(lay.padding());
        float inset = r.frameInset();
        float colGap = r.uf(8);
        float chrome = 2f * (inset + pad) + titleH + colHeadH + r.uf(4);

        int maxRows = (int) Math.max(1, Math.min(MAX_ROWS_PER_COLUMN,
                Math.floor((m.height - 2f * m.margin - chrome) / rowH)));
        int total = rows.size();
        int cols = Math.max(1, (int) Math.ceil(total / (double) maxRows));
        int perCol = (int) Math.ceil(total / (double) cols);

        float availW = m.width - 2f * m.margin - 2f * (inset + pad);
        float colW = Math.min(r.uf(270), (availW - (cols - 1) * colGap) / cols);
        boolean compact = colW < r.uf(210);

        float panelW = cols * colW + (cols - 1) * colGap + 2f * (inset + pad);
        float panelH = chrome + perCol * rowH;
        float px = (m.width - panelW) / 2f;
        float py = m.margin;

        // ---- frame and title -----------------------------------------------------
        PanelShape panel = r.panelShape(px, py, panelW, panelH);
        r.frame(panel, pal.surface(), pal.border(), pal.borderDim());
        float cx0 = px + inset + pad;
        float contentW = panelW - 2f * (inset + pad);
        r.headerBar(cx0, py + inset + pad, contentW, titleH, "Scoreboard", total + " players");

        // ---- column geometry -----------------------------------------------------
        float stripeW = r.uf(4);
        float rankW = r.uf(14);
        float iconW = r.uf(12);
        float faceW = r.uf(13);
        float statW = compact ? r.uf(20) : r.uf(26);
        float pingW = compact ? 0f : r.uf(18);
        float nameW = colW - stripeW - rankW - iconW - faceW - 3f * statW - pingW - r.uf(4);

        boolean showAvatar = mc.isLocalServer() || mc.getConnection().getConnection().isEncrypted();
        float headY = py + inset + pad + titleH + r.uf(3);
        float rowsTop = headY + colHeadH + r.uf(1);

        float labelScale = r.ts(lay.fontLabel());
        float bodyScale = r.ts(lay.fontBody());

        // ---- column headers and rows --------------------------------------------
        for (int c = 0; c < cols; c++) {
            float x0 = cx0 + c * (colW + colGap);
            float statX = x0 + colW - pingW - 3f * statW;
            float labelY = r.centeredTextY(headY, colHeadH, labelScale);
            r.text("#", x0 + stripeW + r.uf(3), labelY, pal.textMuted(), labelScale, true);
            r.text(r.label("Player"), x0 + stripeW + rankW + iconW + faceW, labelY, pal.textMuted(), labelScale, true);
            r.textCentered("K", statX + statW * 0.5f, labelY, pal.kill(), labelScale, true);
            r.textCentered("D", statX + statW * 1.5f, labelY, pal.death(), labelScale, true);
            r.textCentered("A", statX + statW * 2.5f, labelY, pal.assist(), labelScale, true);
            if (!compact) {
                r.textRight(r.label("Ping"), x0 + colW - r.uf(2), labelY, pal.textMuted(), labelScale, false);
            }
            r.divider(x0, headY + colHeadH - r.hair(1), colW, pal.borderDim());
        }

        for (int i = 0; i < total; i++) {
            Row row = rows.get(i);
            int c = i / perCol;
            int rr = i % perCol;
            float x0 = cx0 + c * (colW + colGap);
            float y0 = rowsTop + rr * rowH;
            float h = rowH - r.hair(1) * 2f;
            float statX = x0 + colW - pingW - 3f * statW;
            float textY = r.centeredTextY(y0, h, bodyScale);

            int teamColor = row.team().map(t -> t.getColorARGB() | 0xFF000000).orElse(pal.borderDim());

            // Row background: zebra, plus accent tint for the local player.
            if (row.self()) {
                r.fillRect(x0, y0, colW, h, Colors.alpha(pal.accent(), 0.16f));
                r.strokeRect(x0, y0, colW, h, r.hair(1), Colors.alpha(pal.accent(), 0.7f));
            } else if (rr % 2 == 0) {
                r.fillRect(x0, y0, colW, h, Colors.alpha(pal.surfaceRaised(), 0.55f));
            }
            r.fillShape(r.slantShape(x0, y0, stripeW + r.uf(2), h), teamColor);

            // Rank
            r.text(Integer.toString(i + 1), x0 + stripeW + r.uf(3), textY,
                    pal.textMuted(), bodyScale * 0.85f, false);

            // Team icon, face
            float ix = x0 + stripeW + rankW;
            if (row.team().isPresent()) {
                r.icon(row.team().get().getIcon(), ix, y0 + (h - r.uf(9)) / 2f, r.uf(9));
            }
            ix += iconW;
            if (showAvatar) {
                r.face(row.info().getSkinLocation(), ix, y0 + (h - r.uf(10)) / 2f, r.uf(10), 0);
            }

            // Name
            int nameColor = row.spectator() ? Colors.alpha(pal.textMuted(), 0.8f)
                    : row.self() ? pal.accent() : pal.textPrimary();
            float nameX = x0 + stripeW + rankW + iconW + faceW;
            r.text(r.ellipsize(row.name(), nameW, bodyScale), nameX, textY, nameColor, bodyScale, row.self());

            // K / D / A
            drawStat(r, row.kills(), statX + statW * 0.5f, textY, pal.kill(), pal, bodyScale);
            drawStat(r, row.deaths(), statX + statW * 1.5f, textY, pal.death(), pal, bodyScale);
            drawStat(r, row.assists(), statX + statW * 2.5f, textY, pal.assist(), pal, bodyScale);

            if (!compact) {
                drawPing(r, row.info().getLatency(), x0 + colW - pingW + r.uf(2), y0, h, pal);
            }
        }
    }

    private static void drawStat(TacticalRenderer r, int value, float cx, float y, int color,
                                 TacticalPalette pal, float scale) {
        r.textCentered(Integer.toString(value), cx, y, value == 0 ? pal.textMuted() : color, scale, value != 0);
    }

    /** Four ascending bars; lit bars count the connection quality. */
    private static void drawPing(TacticalRenderer r, int latency, float x, float y, float h, TacticalPalette pal) {
        int bars;
        if (latency < 0) bars = 0;
        else if (latency < 150) bars = 4;
        else if (latency < 300) bars = 3;
        else if (latency < 600) bars = 2;
        else bars = 1;
        int lit = bars >= 3 ? pal.team() : bars == 2 ? pal.assist() : pal.danger();
        int dim = Colors.alpha(pal.textMuted(), 0.45f);
        float bw = r.uf(2);
        float gap = r.uf(1);
        float maxH = Math.min(h - r.uf(4) - r.uf(5), r.uf(4));

        for (int b = 0; b < 4; b++) {
            float bh = maxH * (b + 1) / 4f;
            r.fillRect(x + b * (bw + gap), y + maxH - bh, bw, bh, b < bars ? lit : dim);
        }

        r.text(latency + " ms", x, y + maxH + gap, lit, r.uf(0.5f), false);
    }
}