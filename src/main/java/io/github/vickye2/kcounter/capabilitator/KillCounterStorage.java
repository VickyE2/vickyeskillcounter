package io.github.vickye2.kcounter.capabilitator;

import net.minecraft.nbt.CompoundTag;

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

    public void setKills(int kills) {
        this.kills = kills;
    }

    public void setAssists(int assists) {
        this.assists = assists;
    }

    public void setDeaths(int deaths) {
        this.deaths = deaths;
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

    public void updateFrom(KillCounterStorage stash) {
        this.kills = stash.kills;
        this.deaths = stash.deaths;
        this.assists = stash.assists;
    }
}
