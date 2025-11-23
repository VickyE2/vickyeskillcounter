package io.github.vickye2.kcounter.capabilitator;

import net.minecraft.nbt.CompoundTag;

import java.util.HashSet;
import java.util.Set;

public class KillCounterStorage {
    private int kills = 0;
    private int deaths = 0;
    private int assists = 0;

    public int getKills() {
        return kills;
    }

    public int getAssists() {
        return assists;
    }

    public int getDeaths() {
        return deaths;
    }

    public void addKill() {
        kills++;
    }

    public void addDeath() {
        deaths++;
    }

    public void addAssist() {
        assists++;
    }

    public CompoundTag saveNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Kills", kills);
        tag.putInt("Deaths", deaths);
        tag.putInt("Assists", assists);
        return tag;
    }

    public void loadNBT(CompoundTag tag) {
        kills = tag.getInt("Kills");
        deaths = tag.getInt("Deaths");
        assists = tag.getInt("Assists");
    }

    public void resetAll() {
        kills = 0;
        deaths = 0;
        assists = 0;
    }
}
