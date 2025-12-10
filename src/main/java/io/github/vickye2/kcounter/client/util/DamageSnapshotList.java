package io.github.vickye2.kcounter.client.util;

import io.github.vickye2.kcounter.player.HitboxRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import org.jetbrains.annotations.Nullable;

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

    public DamageSnapshotList(Minecraft mc, boolean allowSelection, int width, Supplier<Integer> height, int top, int bottom, int slotHeight) {
        super(mc, width, height.get(), top, bottom, slotHeight);
        this.allowSelection = allowSelection;
        this.heightSup = height;
        setRenderBackground(false);
        setRenderTopAndBottom(false);
    }

    public void setEntries(Map<UUID, HitboxRegistry.PlayerDamageProfile.HitInfo> hits,
                           List<HitboxRegistry.PlayerDamageProfile.HitInfo> enemyE) {

        this.clearEntries();

        Map<UUID, HitboxRegistry.PlayerDamageProfile.CombinedHit> merged = new HashMap<>();

        for (var entry : hits.entrySet()) {
            UUID attacker = entry.getKey();
            merged.computeIfAbsent(attacker, k -> new HitboxRegistry.PlayerDamageProfile.CombinedHit()).received = entry.getValue();
        }

        for (var dealt : enemyE) {
            UUID target = dealt.attackerUuid;
            merged.computeIfAbsent(target, k -> new HitboxRegistry.PlayerDamageProfile.CombinedHit()).dealt = dealt;
        }

        var sorted = merged.entrySet().stream()
                .sorted((a, b) -> Float.compare(
                        total(a.getValue()),
                        total(b.getValue())
                )).toList();

        for (var entry : sorted) {
            this.addEntry(new DamageSnapshotListEntry(entry.getKey(), entry.getValue(), owner, this));
        }
    }

    private float total(HitboxRegistry.PlayerDamageProfile.CombinedHit h) {
        float r = (h.received != null ? h.received.totalDamage : 0);
        float d = (h.dealt != null ? h.dealt.totalDamage : 0);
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
    protected int getScrollbarPosition() {
        return this.width - 6;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
    }
}
