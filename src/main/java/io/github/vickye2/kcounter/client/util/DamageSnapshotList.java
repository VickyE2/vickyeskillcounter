package io.github.vickye2.kcounter.client.util;

import com.mojang.logging.LogUtils;
import io.github.vickye2.kcounter.damage.DamageTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public class DamageSnapshotList extends ContainerObjectSelectionList<DamageSnapshotListEntry> {
    private final boolean allowSelection;
    private final Supplier<Integer> heightSup;
    private final Integer UPDATE_TIME_IN_TICKS = 5;
    private int ticksCovered = 0;
    private UUID owner;
    private static final Logger LOGGER = LogUtils.getLogger();

    public DamageSnapshotList(Minecraft mc, boolean allowSelection, int width, Supplier<Integer> height, int top, int bottom, int slotHeight) {
        super(mc, width, height.get(), top, bottom, slotHeight);
        this.allowSelection = allowSelection;
        this.heightSup = height;
        setRenderBackground(false);
        setRenderTopAndBottom(false);
    }

    public void setEntries(DamageTracker.PlayerDamageProfile profile) {

        this.clearEntries();

        Map<UUID, DamageTracker.PlayerDamageProfile.DamageSummary[]> merged = new HashMap<>();

        for (var entry : profile.received.entrySet()) {
            UUID attacker = entry.getKey();
            merged.computeIfAbsent(attacker, k -> new DamageTracker.PlayerDamageProfile.DamageSummary[]{ null, null })[0] = entry.getValue();
        }

        for (var dealt : profile.dealt.entrySet()) {
            UUID target = dealt.getKey();
            merged.computeIfAbsent(target, k -> new DamageTracker.PlayerDamageProfile.DamageSummary[]{ null, null })[1] = dealt.getValue();
        }

        var sorted = merged.entrySet().stream()
                .sorted((a, b) -> Float.compare(
                        total(a.getValue()),
                        total(b.getValue())
                )).toList();

        LOGGER.debug("Got and sorted entries as \n{}", formatSummaryTree(sorted));

        for (var entry : sorted) {
            this.addEntry(new DamageSnapshotListEntry(entry.getKey(), entry.getValue(), owner, this));
        }
    }

    private float total(DamageTracker.PlayerDamageProfile.DamageSummary[] h) {
        float r = (h[0] != null ? h[0].totalDamage : 0);
        float d = (h[1] != null ? h[1].totalDamage : 0);
        return r + d;
    }


    public void tick() {
        ticksCovered++;

        if (ticksCovered >= UPDATE_TIME_IN_TICKS) {
            ticksCovered = 0;

            int targetHeight = heightSup.get();

            if (this.height < targetHeight) {
                this.height++;
            } else if (this.height > targetHeight) {
                this.height--;
            }

            // 🔥 Required for visual resizing
            // this.updateSize(guiWidth, guiHeight, this.y0, this.y0 + this.height);
        }

        for (DamageSnapshotListEntry entry : this.children()) {
            entry.tick();
        }
    }


    @Nullable
    @Override
    public DamageSnapshotListEntry getSelected() {
        if (allowSelection) {
            return super.getSelected();
        }
        else {
            return null;
        }
    }

    @Override
    public void setSelected(@Nullable DamageSnapshotListEntry p_93462_) {
        if (allowSelection) {
            super.setSelected(p_93462_);
        }
    }

    @Override
    public int getRowWidth() {
        return this.width; // take entire width
    }

    @Override
    public int getRowLeft() {
        return this.x0;
    }

    /** The vanilla scrollbar is pushed off-screen; the KillCam draws a themed one. */
    @Override
    protected int getScrollbarPosition() {
        return 100000;
    }

    /**
     * Places the list at an absolute screen rectangle.
     *
     * @param x left
     * @param y top
     * @param w width
     * @param h height
     */
    public void setBounds(int x, int y, int w, int h) {
        this.updateSize(w, h, y, y + h);
        this.setLeftPos(x);
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
    }

    public static String formatSummaryTree(Map<UUID, DamageTracker.PlayerDamageProfile.DamageSummary[]> map) {
        if (map == null || map.isEmpty()) {
            return "(empty)";
        }

        StringBuilder sb = new StringBuilder();
        int index = 0;
        int total = map.size();

        for (var entry : map.entrySet()) {
            boolean isLastRoot = (index == total - 1);
            String rootBranch = isLastRoot ? "└── " : "├── ";
            String childPrefix = isLastRoot ? "    " : "│   ";

            DamageTracker.PlayerDamageProfile.DamageSummary[] pair = entry.getValue();
            DamageTracker.PlayerDamageProfile.DamageSummary received = (pair != null && pair.length > 0) ? pair[0] : null;
            DamageTracker.PlayerDamageProfile.DamageSummary dealt = (pair != null && pair.length > 1) ? pair[1] : null;

            sb.append(rootBranch).append("UUID: ").append(entry.getKey()).append('\n');
            sb.append(childPrefix).append("├── [0] Received: ").append(formatSummary(received)).append('\n');
            sb.append(childPrefix).append("└── [1] Dealt:    ").append(formatSummary(dealt)).append('\n');

            index++;
        }

        return sb.toString();
    }
    public static String formatSummaryTree(List<Map.Entry<UUID, DamageTracker.PlayerDamageProfile.DamageSummary[]>> map) {
        if (map == null || map.isEmpty()) {
            return "(empty)";
        }

        StringBuilder sb = new StringBuilder();
        int index = 0;
        int total = map.size();

        for (var entry : map) {
            boolean isLastRoot = (index == total - 1);
            String rootBranch = isLastRoot ? "└── " : "├── ";
            String childPrefix = isLastRoot ? "    " : "│   ";

            DamageTracker.PlayerDamageProfile.DamageSummary[] pair = entry.getValue();
            DamageTracker.PlayerDamageProfile.DamageSummary received = (pair != null && pair.length > 0) ? pair[0] : null;
            DamageTracker.PlayerDamageProfile.DamageSummary dealt = (pair != null && pair.length > 1) ? pair[1] : null;

            sb.append(rootBranch).append("UUID: ").append(entry.getKey()).append('\n');
            sb.append(childPrefix).append("├── [0] Received: ").append(formatSummary(received)).append('\n');
            sb.append(childPrefix).append("└── [1] Dealt:    ").append(formatSummary(dealt)).append('\n');

            index++;
        }

        return sb.toString();
    }
    private static String formatSummary(DamageTracker.PlayerDamageProfile.DamageSummary s) {
        if (s == null) {
            return "null";
        }
        return String.format(
                "{ uuid=\"%s\", name=\"%s\", type=\"%s\", player=%b, dmg=%.2f, hits=%d, lethal=%b, regions=%s }",
                s.entityUuid,
                s.entityName,
                s.entityType,
                s.entityIsPlayer,
                s.totalDamage,
                s.totalHits,
                s.wasKillingShot,
                s.regionsHit
        );
    }

}