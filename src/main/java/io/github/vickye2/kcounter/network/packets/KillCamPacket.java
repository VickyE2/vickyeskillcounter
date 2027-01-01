package io.github.vickye2.kcounter.network.packets;

import io.github.vickye2.kcounter.client.ClientHelper;
import io.github.vickye2.kcounter.damage.DamageTracker;
import io.github.vickye2.kcounter.player.HitboxEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.*;
import java.util.function.Supplier;

public record KillCamPacket(
        UUID owner,
        int killerId,
        int duration,
        DamageTracker.PlayerDamageProfile info
) {

    private static final Logger LOGGER = LogManager.getLogger();

    public static void encode(KillCamPacket msg, FriendlyByteBuf buf) {
        try {
            // Header
            buf.writeUUID(msg.owner);
            buf.writeInt(msg.killerId);
            buf.writeInt(msg.duration);

            // Profile owner (so client-side PlayerDamageProfile has the same owner)
            buf.writeUUID(msg.info.owner);

            // Write own hits
            buf.writeInt(msg.info.dealt.size());
            for (var e : msg.info.dealt.entrySet()) {
                buf.writeUUID(e.getKey());
                writeHitInfo(e.getValue(), buf);
            }

            // Write own hits
            buf.writeInt(msg.info.received.size());
            for (var e : msg.info.received.entrySet()) {
                buf.writeUUID(e.getKey());
                writeHitInfo(e.getValue(), buf);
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
            var profile = new DamageTracker.PlayerDamageProfile(profileOwner);

            ensureReadable(buf, 4);
            int dealtSize = buf.readInt();
            for (int i = 0; i < dealtSize; i++) {
                var uuid = buf.readUUID();
                var info = readHitInfo(buf);
                profile.dealt.put(uuid, info);
            }

            ensureReadable(buf, 4);
            int receivedSize = buf.readInt();
            for (int i = 0; i < receivedSize; i++) {
                var uuid = buf.readUUID();
                var info = readHitInfo(buf);
                profile.received.put(uuid, info);
            }

            debugIndices("DECODE END", buf);
            return new KillCamPacket(owner, killerId, duration, profile);
        } catch (Exception ex) {
            // Helpful dump so you can see where it died
            ex.printStackTrace();
            LOGGER.debug("DECODE ERROR - readerIndex={}, writerIndex={}, readable={}%n",
                    buf.readerIndex(), buf.writerIndex(), buf.readableBytes());
            throw ex;
        }
    }

    private static void writeHitInfo(DamageTracker.PlayerDamageProfile.DamageSummary entry, FriendlyByteBuf buf) {
        if (entry.entityUuid != null) {
            buf.writeBoolean(true);
            buf.writeUUID(entry.entityUuid);
        }
        else buf.writeBoolean(false);

        buf.writeUtf(entry.entityType);
        buf.writeUtf(entry.entityName);
        buf.writeBoolean(entry.entityIsPlayer);
        buf.writeFloat(entry.totalDamage);
        buf.writeBoolean(entry.wasKillingShot);

        // Regions: write count, then (ordinal, count)
        buf.writeInt(entry.regionsHit.size());
        for (var e : entry.regionsHit.entrySet()) {
            buf.writeInt(e.getKey().ordinal());
            buf.writeInt(e.getValue().size());
            for (var f : e.getValue().entrySet()) {
                buf.writeUtf(f.getKey());
                buf.writeInt(f.getValue());
            }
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

    private static DamageTracker.PlayerDamageProfile.DamageSummary readHitInfo(FriendlyByteBuf buf) {
        ensureReadable(buf, 16 + 4 + 1); // uuid + float + boolean
        var entry = new DamageTracker.PlayerDamageProfile.DamageSummary();

        if (buf.readBoolean())
            entry.entityUuid = buf.readUUID();
        entry.entityType = buf.readUtf();
        entry.entityName = buf.readUtf();
        entry.entityIsPlayer = buf.readBoolean();
        entry.totalDamage = buf.readFloat();
        entry.wasKillingShot = buf.readBoolean();

        ensureReadable(buf, 4);
        int regionsCount = buf.readInt();
        for (int i = 0; i < regionsCount; i++) {
            ensureReadable(buf, 4 + 4); // ordinal + int
            int ordinal = buf.readInt();
            int size = buf.readInt();

            HitboxEntity.Region region = HitboxEntity.Region.IMAGINARY;
            HitboxEntity.Region[] vals = HitboxEntity.Region.values();
            if (ordinal >= 0 && ordinal < vals.length) region = vals[ordinal];

            Map<String, Integer> val = new HashMap<>();
            for (int j = 0; j < size; j++) {
                val.put(buf.readUtf(), buf.readInt());
            }

            entry.regionsHit.put(region, val);
        }

        ensureReadable(buf, 4);
        int dmgCount = buf.readInt();
        for (int i = 0; i < dmgCount; i++) {
            // we first read flag, so ensure 1 byte
            ensureReadable(buf, 1);
            var data = new DamageTracker.PlayerDamageProfile.DamageLister();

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
        LOGGER.debug("{} - readerIndex={} writerIndex={} readable={}",
                tag, buf.readerIndex(), buf.writerIndex(), buf.readableBytes());
    }

    public static void handle(KillCamPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            if (!ClientHelper.checkIfLocal(msg.owner())) {
                LOGGER.debug(
                        "Ignoring kill cam packet. Packet owner: {}",
                        msg.owner()
                );
                return;
            }

            ClientHelper.handleKillCamPacket(msg);
        }));
        ctx.get().setPacketHandled(true);
    }
}
