package io.github.vickye2.kcounter.network;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class ServerStashes {
    public static final ConcurrentMap<String, CompoundTag> STASH = new ConcurrentHashMap<>();
}
