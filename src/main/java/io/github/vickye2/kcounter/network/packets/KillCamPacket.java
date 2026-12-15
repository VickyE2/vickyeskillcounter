package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.KillCamClient;
import io.github.vickye2.kcounter.player.HitboxEntity;
import io.github.vickye2.kcounter.player.HitboxRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public record KillCamPacket(
        UUID owner,
        int killerId,
        int duration,
        HitboxRegistry.PlayerDamageProfile info,
        List<HitboxRegistry.PlayerDamageProfile.HitInfo> enemyEncounters
) {

    public static void encode(KillCamPacket msg, FriendlyByteBuf buf) {
        try {
            // Header
            buf.writeUUID(msg.owner);
            buf.writeInt(msg.killerId);
            buf.writeInt(msg.duration);

            // Profile owner (so client-side PlayerDamageProfile has the same owner)
            buf.writeUUID(msg.info.owner);

            // Write own hits
            buf.writeInt(msg.info.hits.size());
            for (var e : msg.info.hits.entrySet()) {
                buf.writeUUID(e.getKey());
                writeHitInfo(e.getValue(), buf);
            }

            // Enemy encounters
            buf.writeInt(msg.enemyEncounters.size());
            for (var h : msg.enemyEncounters) {
                writeHitInfo(h, buf);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            throw ex;
        }
    }

    public static KillCamPacket decode(FriendlyByteBuf buf) {
        try {
            debugIndices("DECODE START", buf);

            ensureReadable(buf, 16); // owner UUID
            UUID owner = buf.readUUID();
            ensureReadable(buf, 4);
            int killerId = buf.readInt();
            ensureReadable(buf, 4);
            int duration = buf.readInt();

            ensureReadable(buf, 16);
            UUID profileOwner = buf.readUUID();
            var profile = new HitboxRegistry.PlayerDamageProfile(profileOwner);

            ensureReadable(buf, 4);
            int ownHits = buf.readInt();
            for (int i = 0; i < ownHits; i++) {
                var uuid = buf.readUUID();
                var info = readHitInfo(buf);
                profile.hits.put(uuid, info);
            }

            ensureReadable(buf, 4);
            int encCount = buf.readInt();
            List<HitboxRegistry.PlayerDamageProfile.HitInfo> enemyEncounters = new ArrayList<>();
            for (int i = 0; i < encCount; i++) {
                enemyEncounters.add(readHitInfo(buf));
            }

            debugIndices("DECODE END", buf);
            return new KillCamPacket(owner, killerId, duration, profile, enemyEncounters);
        } catch (Exception ex) {
            // Helpful dump so you can see where it died
            ex.printStackTrace();
            System.out.printf("DECODE ERROR - readerIndex=%d, writerIndex=%d, readable=%d%n",
                    buf.readerIndex(), buf.writerIndex(), buf.readableBytes());
            throw ex;
        }
    }

    private static void writeHitInfo(HitboxRegistry.PlayerDamageProfile.HitInfo entry, FriendlyByteBuf buf) {
        if (entry.attackerUuid != null) {
            buf.writeBoolean(true);
            buf.writeUUID(entry.attackerUuid);
        }
        else buf.writeBoolean(false);

        buf.writeInt(entry.attackerMob);
        buf.writeUtf(entry.attackerEntityType);
        buf.writeUtf(entry.attackerName);
        buf.writeBoolean(entry.attackerIsPlayer);
        buf.writeFloat(entry.totalDamage);
        buf.writeBoolean(entry.wasKillingShot);

        // Regions: write count, then (ordinal, count)
        buf.writeInt(entry.regionsHit.size());
        for (var e : entry.regionsHit.entrySet()) {
            buf.writeInt(e.getKey().ordinal());
            buf.writeInt(e.getValue().get());
        }

        // Damage list
        buf.writeInt(entry.damageList.size());
        for (var data : entry.damageList) {
            boolean hasItem = data.weaponUsed != null && !data.weaponUsed.isEmpty();
            buf.writeBoolean(hasItem);
            if (hasItem) buf.writeItem(data.weaponUsed);

            boolean hasDirect = data.directCauser != null;
            buf.writeBoolean(hasDirect);
            if (hasDirect) buf.writeResourceLocation(EntityType.getKey(data.directCauser));
            buf.writeUtf(data.damageType);
        }
    }

    private static HitboxRegistry.PlayerDamageProfile.HitInfo readHitInfo(FriendlyByteBuf buf) {
        ensureReadable(buf, 16 + 4 + 1); // uuid + float + boolean
        var entry = new HitboxRegistry.PlayerDamageProfile.HitInfo();

        if (buf.readBoolean())
            entry.attackerUuid = buf.readUUID();
        entry.attackerMob = buf.readInt();
        entry.attackerEntityType = buf.readUtf();
        entry.attackerName = buf.readUtf();
        entry.attackerIsPlayer = buf.readBoolean();
        entry.totalDamage = buf.readFloat();
        entry.wasKillingShot = buf.readBoolean();

        ensureReadable(buf, 4);
        int regionsCount = buf.readInt();
        for (int i = 0; i < regionsCount; i++) {
            ensureReadable(buf, 4 + 4); // ordinal + int
            int ordinal = buf.readInt();
            int val = buf.readInt();

            HitboxEntity.Region region = HitboxEntity.Region.NONE;
            HitboxEntity.Region[] vals = HitboxEntity.Region.values();
            if (ordinal >= 0 && ordinal < vals.length) region = vals[ordinal];

            entry.regionsHit.put(region, new AtomicInteger(val));
        }

        ensureReadable(buf, 4);
        int dmgCount = buf.readInt();
        for (int i = 0; i < dmgCount; i++) {
            // we first read flag, so ensure 1 byte
            ensureReadable(buf, 1);
            var data = new HitboxRegistry.PlayerDamageProfile.DamageLister();

            if (buf.readBoolean()) {
                ensureReadable(buf, 1); // item is variable; readItem will check length internally
                data.weaponUsed = buf.readItem();
            } else data.weaponUsed = ItemStack.EMPTY;

            ensureReadable(buf, 1);
            if (buf.readBoolean()) {
                ensureReadable(buf, 4); // resource location min check (actual method reads variable-length UTF)
                data.directCauser = ForgeRegistries.ENTITY_TYPES.getValue(buf.readResourceLocation());
            } else data.directCauser = null;

            data.damageType = buf.readUtf();

            entry.damageList.add(data);
        }

        return entry;
    }

    private static void ensureReadable(FriendlyByteBuf buf, int required) {
        if (buf.readableBytes() < required) {
            throw new IllegalStateException("Not enough readable bytes: need=" + required + " readable=" + buf.readableBytes()
                    + " ridx=" + buf.readerIndex() + " widx=" + buf.writerIndex());
        }
    }

    private static void debugIndices(String tag, FriendlyByteBuf buf) {
        System.out.printf("%s - readerIndex=%d writerIndex=%d readable=%d%n",
                tag, buf.readerIndex(), buf.writerIndex(), buf.readableBytes());
    }

    public static void handle(KillCamPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            System.out.println("HANDLING [KillCamPacket]");
            Minecraft mc = Minecraft.getInstance();
            Level level = mc.level;
            if (level == null) return;

            Entity killer = msg.killerId == -555 ?
                    level.getPlayerByUUID(msg.owner) :
                    level.getEntity(msg.killerId);

            KillCamClient.startKillCam(killer, msg.duration, msg.info, msg.enemyEncounters);
        }));
        ctx.get().setPacketHandled(true);
    }
}
