package io.github.vickye2.kcounter.network;

import io.github.vickye2.kcounter.capabilitator.KillCounterStorage;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public class ServerStashes {
    public static final ConcurrentMap<String, KillCounterStorage> POST_MORTAL_KCS = new ConcurrentHashMap<>();
}
