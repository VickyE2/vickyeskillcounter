package io.github.vickye2.kcounter.player;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static io.github.vickye2.kcounter.KillCounterConfig.hitboxDamageMultipliers;

public class HitboxEntity extends LivingEntity {

    public Entity getOwner() {
        return owner;
    }
    private static final float BASE_WIDTH_HEAD = 0.45f;
    private static final float BASE_HEIGHT_HEAD = 0.45f;

    private static final float BASE_WIDTH_TORSO = 0.5f;
    private static final float BASE_HEIGHT_TORSO = 0.7f;

    private static final float BASE_WIDTH_ARM = 0.22f;
    private static final float BASE_HEIGHT_ARM = 0.75f;

    private static final float BASE_WIDTH_LEG = 0.25f;
    private static final float BASE_HEIGHT_LEG = 0.85f;

    private static final double REFERENCE_HEIGHT = 1.8;
    private static final double REFERENCE_SWIMMING_HEIGHT = 0.6;
    private static final double REFERENCE_CROUCHING_HEIGHT = 1.5;
    private static final double HEAD_Y_ABOVE_FEET = 1.4;
    private static final double TORSO_Y_ABOVE_FEET = 0.7;
    private static final double ARM_Y_ABOVE_FEET = 0.7;
    private static final double LEG_Y_ABOVE_FEET = 0.0;

    public enum Region {
        HEAD, TORSO, ARM_LEFT, ARM_RIGHT, LEG_LEFT, LEG_RIGHT, NONE
    }

    private boolean anchored = true;
    private Region region;
    private Player owner;
    private float boxWidth = -1f;
    private float boxHeight = -1f;
    private float boxDepth = -1f;

    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID =
            SynchedEntityData.defineId(HitboxEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(HitboxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(HitboxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DEPTH = SynchedEntityData.defineId(HitboxEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> REGION = SynchedEntityData.defineId(HitboxEntity.class, EntityDataSerializers.INT);

    public HitboxEntity(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
        this.setNoGravity(true);
        System.out.println("[HitboxEntity] CONSTRUCTED on " + (level.isClientSide ? "CLIENT" : "SERVER"));
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(WIDTH, 0.5f);
        entityData.define(HEIGHT, 0.5f);
        entityData.define(DEPTH, 0.5f);
        entityData.define(REGION, 0);
        entityData.define(OWNER_UUID, Optional.empty());
    }


    @Override
    public boolean canBeAffected(@NotNull MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(@NotNull DamageSource source) {
        return true;
    }
    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide) {
            if (this.owner == null) {
                Optional<UUID> opt = this.entityData.get(OWNER_UUID);
                if (opt.isPresent()) {
                    UUID id = opt.get();
                    Player p = this.level().getPlayerByUUID(id);
                    if (p != null) {
                        this.owner = p;
                    }
                }
            }
        }
        else {
            if (owner == null || !owner.isAlive()) {
                discard();
                return;
            }
        }

        // Keep local fields up-to-date using synced data (safe on both sides)
        if (this.boxWidth == -1f) this.boxWidth = this.entityData.get(WIDTH);
        if (this.boxHeight == -1f) this.boxHeight = this.entityData.get(HEIGHT);
        if (this.region == null) this.region = Region.values()[this.entityData.get(REGION)];


        if (owner == null || region == null || boxWidth == -1f || boxHeight == -1f)
            return; // safely bail out until client resolves owner


        updateAnchoredPositionAndSize();
    }

    public void init(@NotNull Player owner, Region region, float width, float height) {
        this.owner = owner;
        this.region = region;
        this.boxWidth = width;
        this.boxHeight = height;
        this.boxDepth = width;

        this.entityData.set(WIDTH, width);
        this.entityData.set(HEIGHT, height);
        this.entityData.set(DEPTH, this.boxDepth);
        this.entityData.set(REGION, region.ordinal());
        this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));

        this.refreshDimensions();

        this.setPos(owner.getX(), owner.getY(), owner.getZ());
    }

    private void updateAnchoredPositionAndSize() {
        if (owner == null || region == null) return;

        double ownerHeight = owner.getBbHeight();
        double scale;
        if (owner.getPose() == Pose.SWIMMING || owner.getPose() == Pose.FALL_FLYING) {
            scale = ownerHeight / REFERENCE_SWIMMING_HEIGHT;
        }
        else if (owner.getPose() == Pose.CROUCHING) {
            scale = ownerHeight / REFERENCE_CROUCHING_HEIGHT;
        }
        else {
            scale = ownerHeight / REFERENCE_HEIGHT;
        }

        Pose pose = owner.getPose();

        float bodyYawDeg = owner.yBodyRot;
        double yawRad = Math.toRadians(bodyYawDeg);
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double lx = -fz;
        double lz = fx;

        double ox = owner.getX();
        double oy = owner.getY();
        double oz = owner.getZ();

        double feetY = owner.getBoundingBox().minY;

        double targetX = ox;
        double targetY;
        double targetZ = oz;

        float targetWidth;
        float targetDepth;
        float targetHeight;

        switch (region) {
            case HEAD -> {
                // Y depends on pose: standing ~ head above feet, crouch lowers it
                double headBase = HEAD_Y_ABOVE_FEET * scale;
                double forwardOffset = 0.0;
                if (pose == Pose.CROUCHING) headBase -= 0.2 * scale;
                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) {
                    headBase = 0.0;
                    forwardOffset = 0.8;
                }
                if (pose == Pose.SLEEPING) headBase = owner.getEyeY(); // approximate
                targetY = feetY + headBase;

                // base dims (head is roughly square)
                targetWidth = (float) (BASE_WIDTH_HEAD * scale);
                targetHeight = (float) (BASE_HEIGHT_HEAD * scale);
                targetDepth = targetWidth;

                // keep any small X/Z offsets you may want for head
                targetX += fx * forwardOffset;
                targetZ += fz * forwardOffset;

                // face yaw visually
                this.setYRot(owner.yHeadRot);
            }
            case TORSO -> {
                double torsoBase = TORSO_Y_ABOVE_FEET * scale;
                if (pose == Pose.CROUCHING) torsoBase -= 0.05 * scale;

                targetY = feetY + torsoBase;

                // base upright sizes
                float w = (float)(BASE_WIDTH_TORSO * scale);
                float h = (float)(BASE_HEIGHT_TORSO * scale);

                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) {
                    targetWidth  = w;
                    targetDepth  = h;
                    targetHeight = (float) (0.25f * scale);

                    targetY = owner.getY() + 0.1 * scale;

                    this.setYRot(owner.yBodyRot);

                } else {
                    targetWidth  = w;
                    targetHeight = h;
                    targetDepth  = w;

                    this.setYRot(owner.yBodyRot);
                }

                float yaw = Mth.wrapDegrees(owner.yBodyRot);
                boolean facingX = Math.abs(Math.abs(yaw) - 90f) < 45f;
                if (facingX) {
                    float tmp = targetWidth;
                    targetWidth = targetDepth;
                    targetDepth = tmp;
                }
            }
            case ARM_RIGHT, ARM_LEFT -> {
                // shoulder offset lateral + small forward/back offsets
                double shoulderOffset = 0.3 * scale;
                double forwardOffset = 0.0 * scale;
                if (pose == Pose.CROUCHING) forwardOffset *= 0.8;
                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) forwardOffset = 1.5;

                double sign = (region == Region.ARM_LEFT) ? -1.0 : 1.0;
                double uprightOffX = (lx * shoulderOffset * sign) + (fx * forwardOffset);
                double uprightOffY = ARM_Y_ABOVE_FEET * scale;
                double uprightOffZ = (lz * shoulderOffset * sign) + (fz * forwardOffset);

                targetX = ox + uprightOffX;
                targetZ = oz + uprightOffZ;
                targetY = feetY + uprightOffY;

                targetWidth = (float) (BASE_WIDTH_ARM * scale);
                targetHeight = (float) (BASE_HEIGHT_ARM * scale);
                targetDepth = targetWidth;

                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) {

                    // 1) Decompose upright world offset into local coords (left, forward, up)
                    // dot(worldOffset, left) and dot(worldOffset, forward)
                    double lateralComp = uprightOffX * lx + uprightOffZ * lz;   // how far left/right
                    double forwardComp = uprightOffX * fx + uprightOffZ * fz;   // how far forward/back
                    double vertComp    = uprightOffY;                           // vertical

                    // 2) Map vertical -> forward to "lay flat"
                    // If you want the leg to move *behind* the player when flattened, use minus (-)
                    // If you want it to move *in front*, use plus (+)
                    double newForward = forwardComp - vertComp; // play with sign if needed
                    double newLateral = lateralComp;            // keep same lateral offset
                    double newVert    = 0.25 * scale;           // flattened thickness above feet

                    // 3) Reconstruct world offset from local coords
                    double newOffX = (lx * newLateral) + (fx * newForward);
                    double newOffZ = (lz * newLateral) + (fz * newForward);
                    double newOffY = newVert;

                    // 4) Apply back to world position (feet baseline + newOffY)
                    targetX = ox + newOffX;
                    targetZ = oz + newOffZ;
                    targetY = feetY + newOffY;

                    // 5) Dimensions for flattened leg:
                    float legThickness = (float) (BASE_WIDTH_LEG * scale);   // left-right thickness stays same
                    float legLength    = (float) (BASE_HEIGHT_LEG * scale);  // becomes depth (forward/back)
                    targetWidth  = legThickness;   // X
                    targetDepth  = legLength;      // Z (length of leg)
                    targetHeight = (float) newVert; // Y (thin)

                    float yaw = Mth.wrapDegrees(owner.yBodyRot);
                    boolean facingX = Math.abs(Math.abs(yaw) - 90f) < 45f;

                    if (facingX) {
                        float tmp = targetWidth;
                        targetWidth = targetDepth;
                        targetDepth = tmp;
                    }

                    // Visual rotation sync with owner (optional)
                    this.setYRot(owner.yBodyRot);
                    this.setXRot(owner.getXRot());
                }
                else {
                    // ensure upright visual rotation follows body
                    this.setYRot(owner.yBodyRot);
                    this.setXRot(0f);
                }

                this.setYRot(owner.yBodyRot);

                // if owner is swinging / using an item, nudge
                if (owner.isUsingItem()) {
                    targetX += fx * 0.05 * scale * sign;
                    targetY += 0.1 * scale;
                }
            }
            case LEG_LEFT, LEG_RIGHT -> {
                // scale and offsets (same idea you already had)
                double hipOffset = 0.12 * scale;
                double sign = (region == Region.LEG_LEFT) ? 1.0 : -1.0;
                float forwardOffset = 0.0f;
                if (pose == Pose.CROUCHING) forwardOffset = -0.5f;
                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) forwardOffset = -0.5f;

                // --- upright (standing) target world position (feet baseline) ---
                double uprightOffX = lx * hipOffset * sign + fx * forwardOffset; // world offset components
                double uprightOffZ = lz * hipOffset * sign + fz * forwardOffset;
                double uprightOffY = LEG_Y_ABOVE_FEET * scale; // vertical offset above feet baseline

                // world target (standing)
                targetX = ox + uprightOffX;
                targetZ = oz + uprightOffZ;
                targetY = feetY + uprightOffY;

                // upright dims
                float origWidth  = (float) (BASE_WIDTH_LEG * scale);
                float origHeight = (float) (BASE_HEIGHT_LEG * scale);
                targetWidth  = origWidth;
                targetDepth  = origWidth;
                targetHeight = origHeight;

                // --- swimming / flying: lay the leg flat along forward direction while preserving lateral offset ---c

                if (pose == Pose.SWIMMING || pose == Pose.FALL_FLYING) {

                    // 1) Decompose upright world offset into local coords (left, forward, up)
                    // dot(worldOffset, left) and dot(worldOffset, forward)
                    double lateralComp = uprightOffX * lx + uprightOffZ * lz;   // how far left/right
                    double forwardComp = uprightOffX * fx + uprightOffZ * fz;   // how far forward/back
                    double vertComp    = uprightOffY;                           // vertical

                    // 2) Map vertical -> forward to "lay flat"
                    // If you want the leg to move *behind* the player when flattened, use minus (-)
                    // If you want it to move *in front*, use plus (+)
                    double newForward = forwardComp - vertComp; // play with sign if needed
                    double newLateral = lateralComp;            // keep same lateral offset
                    double newVert    = 0.25 * scale;           // flattened thickness above feet

                    // 3) Reconstruct world offset from local coords
                    double newOffX = (lx * newLateral) + (fx * newForward);
                    double newOffZ = (lz * newLateral) + (fz * newForward);
                    double newOffY = newVert;

                    // 4) Apply back to world position (feet baseline + newOffY)
                    targetX = ox + newOffX;
                    targetZ = oz + newOffZ;
                    targetY = feetY + newOffY;

                    // 5) Dimensions for flattened leg:
                    float legThickness = (float) (BASE_WIDTH_LEG * scale);   // left-right thickness stays same
                    float legLength    = (float) (BASE_HEIGHT_LEG * scale);  // becomes depth (forward/back)
                    targetWidth  = legThickness;   // X
                    targetDepth  = legLength;      // Z (length of leg)
                    targetHeight = (float) newVert; // Y (thin)

                    float yaw = Mth.wrapDegrees(owner.yBodyRot);
                    boolean facingX = Math.abs(Math.abs(yaw) - 90f) < 45f;

                    if (facingX) {
                        float tmp = targetWidth;
                        targetWidth = targetDepth;
                        targetDepth = tmp;
                    }

                    // Visual rotation sync with owner (optional)
                    this.setYRot(owner.yBodyRot);
                    this.setXRot(owner.getXRot());
                }
                else {
                    // ensure upright visual rotation follows body
                    this.setYRot(owner.yBodyRot);
                    this.setXRot(0f);
                }
                // debug (uncomment for logging)
                // System.out.printf("LEG %s: off(upright)=(%.3f,%.3f,%.3f) lateral=%.3f forward=%.3f -> newOff=(%.3f,%.3f,%.3f) target=(%.3f,%.3f,%.3f) dims=(%.3f,%.3f,%.3f)%n",
                //      region, uprightOffX, uprightOffY, uprightOffZ, lateralComp, forwardComp, newOffX, newOffY, newOffZ, targetX, targetY, targetZ, targetWidth, targetHeight, targetDepth
                // );
            }
            default -> {
                targetX = ox;
                targetY = feetY + 0.8 * scale;
                targetZ = oz;
                targetWidth = (float) (BASE_WIDTH_TORSO * scale);
                targetHeight = (float) (BASE_HEIGHT_TORSO * scale);
                targetDepth = targetWidth;
            }
        }

        if (pose == Pose.CROUCHING) {
            targetY -= 0.2 * scale;
            targetHeight *= 0.9f;
        } else if (pose == Pose.SLEEPING) {
            targetY = owner.getBoundingBox().minY + owner.getBbHeight() * 0.5;
            targetHeight *= 0.6f;
        }

        // smoothing: lerp from current to target to avoid jitter
        double lerpFactor = 1; // 0..1 where 1 jumps instantly
        double newX = Mth.lerp((float) lerpFactor, this.getX(), (float) targetX);
        double newY = Mth.lerp((float) lerpFactor, this.getY(), (float) targetY);
        double newZ = Mth.lerp((float) lerpFactor, this.getZ(), (float) targetZ);

        // update position — on server use teleportTo for immediate sync; on client setPos is fine

        // --- LEG-specific anchor / release logic (paste where you handle region) ---

        if ((this.region == Region.LEG_LEFT || this.region == Region.LEG_RIGHT) && (pose != Pose.SWIMMING && pose != Pose.FALL_FLYING)) {
            boolean ownerOnGround = owner.onGround();
            double ownerVy = owner.getDeltaMovement().y;
            boolean ownerNearlyStillVert = Math.abs(ownerVy) < 0.03;
            boolean shouldAnchor = ownerOnGround || ownerNearlyStillVert;

            double hipOffset = 0.12 * (owner.getBbHeight() / 1.8);
            double sign = (this.region == Region.LEG_LEFT) ? 1.0 : -1.0;
            double legTargetX = ox + (lx * hipOffset * sign);
            double legTargetZ = oz + (lz * hipOffset * sign);
            double legTargetY = oy;

            if (shouldAnchor) {
                if (!anchored) {
                    anchored = true;
                    this.setNoGravity(true);
                    // stop motion so we don't carry fall velocity into anchored phase
                    this.setDeltaMovement(Vec3.ZERO);
                }

                // Snap the hitbox to the computed leg anchor position
                if (this.level().isClientSide) {
                    this.setPos(legTargetX, legTargetY, legTargetZ);
                } else {
                    // server teleport keeps clients in sync quickly
                    this.teleportTo(legTargetX, legTargetY, legTargetZ);
                }

            }
            else {
                // Owner airborne -> release the hitbox to fall naturally, but bias it downward
                if (anchored) {
                    anchored = false;
                    this.setNoGravity(false);

                    // Inherit owner's motion (so it starts falling similarly)
                    Vec3 inherited = owner.getDeltaMovement();

                    // Bias constants (tweak these if needed):
                    final double RELEASE_EXTRA_DOWN = 0.20; // extra speed added downward so hitbox hits earlier
                    final double MIN_RELEASE_VY = -0.45;    // minimum downward velocity on release

                    double biasedVy = inherited.y - RELEASE_EXTRA_DOWN;
                    if (biasedVy > MIN_RELEASE_VY) biasedVy = MIN_RELEASE_VY; // ensure at least this downward speed

                    // Apply inherited horizontal motion unchanged (don't crush vertical)
                    this.setDeltaMovement(inherited.x, biasedVy, inherited.z);
                }

                // While falling, do not modify vertical motion (gravity must accumulate).
                // Only apply a tiny horizontal follow so the leg stays roughly under the player.
                Vec3 vel = this.getDeltaMovement();
                Vec3 ownerVel = owner.getDeltaMovement();
                final double HORIZONTAL_FOLLOW = 0.10; // small value to avoid slowing fall
                this.setDeltaMovement(
                        vel.x + (ownerVel.x - vel.x) * HORIZONTAL_FOLLOW,
                        vel.y, // keep vertical alone
                        vel.z + (ownerVel.z - vel.z) * HORIZONTAL_FOLLOW
                );
            }
            this.setYRot(owner.yBodyRot);
        }
        else {
            if (this.level().isClientSide) {
                this.setPos(newX, newY, newZ);
            } else {
                this.teleportTo(newX, newY, newZ);
            }
        }

        float newW = Math.max(0.05f, targetWidth);
        float newH = Math.max(0.05f, targetHeight);
        float newD = Math.max(0.05f, targetDepth);

        if (Math.abs(newW - this.getBoxWidth()) > 0.01f || Math.abs(newH - this.getBoxHeight()) > 0.01f || Math.abs(newD - this.getBoxDepth()) > 0.01f) {
            this.boxWidth = newW;
            this.boxHeight = newH;
            this.boxDepth = newD;
            this.entityData.set(WIDTH, newW);
            this.entityData.set(HEIGHT, newH);
            this.entityData.set(DEPTH, newD);
            // force refresh of bounding box
            this.refreshDimensions();
            // on server, teleport again so clients see new bbox quickly
            if (!this.level().isClientSide) teleportTo(newX, newY, newZ);
        }
        setBoundingBox(computeCustomBoundingBox());
    }


    /**
     * Called when synced entity data changes. We use this to update local cached fields and
     * call refreshDimensions() if width/height changed so the client rebuilds the bounding box.
     */
    @Override
    public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);

        if (key.equals(WIDTH)) {
            this.boxWidth = this.entityData.get(WIDTH);
            // dimensions changed: force rebuild on this side
            this.refreshDimensions();
            return;
        }

        if (key.equals(HEIGHT)) {
            this.boxHeight = this.entityData.get(HEIGHT);
            this.refreshDimensions();
            return;
        }

        if (key.equals(DEPTH)) {
            this.boxDepth = this.entityData.get(DEPTH);
            // no refreshDimensions necessary for EntityDimensions (depth ignored there),
            // but refreshDimensions ensures bounding-box related caches are rebuilt.
            this.refreshDimensions();
            return;
        }

        if (key.equals(REGION)) {
            int r = this.entityData.get(REGION);
            if (r >= 0 && r < Region.values().length) {
                this.region = Region.values()[r];
            }
            return;
        }

        if (key.equals(OWNER_UUID)) {
            Optional<UUID> opt = this.entityData.get(OWNER_UUID);
            if (opt.isPresent()) {
                UUID id = opt.get();
                Player p = this.level().getPlayerByUUID(id);
                if (p != null) {
                    this.owner = p;
                }
            }
        }
    }

    public float getBoxWidth() {
        return (this.boxWidth > 0f) ? this.boxWidth : this.entityData.get(WIDTH);
    }

    public float getBoxHeight() {
        return (this.boxHeight > 0f) ? this.boxHeight : this.entityData.get(HEIGHT);
    }

    public float getBoxDepth() {
        // return depth if set, otherwise fall back to width so old logic is unaffected
        float d = (this.boxDepth > 0f) ? this.boxDepth : this.entityData.get(DEPTH);
        if (d <= 0f) d = getBoxWidth();
        return d;
    }

    @Override
    public @NotNull EntityDimensions getDimensions(@NotNull Pose pose) {
        return EntityDimensions.fixed(getBoxWidth(), getBoxHeight());
    }

    @Override
    public @NotNull Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void addAdditionalSaveData(@NotNull CompoundTag tag) {
        Optional<UUID> opt = this.entityData.get(OWNER_UUID);
        opt.ifPresent(uuid -> tag.putUUID("ownerUUID", uuid));
        tag.putFloat("boxWidth", boxWidth);
        tag.putFloat("boxHeight", boxHeight);
        tag.putFloat("boxDepth", boxDepth); // <-- save
        if (region != null) tag.putString("region", region.name());
    }

    @Override
    public void readAdditionalSaveData(@NotNull CompoundTag tag) {
        if (tag.hasUUID("ownerUUID")) {
            UUID u = tag.getUUID("ownerUUID");
            this.entityData.set(OWNER_UUID, Optional.of(u));
        }
        if (tag.contains("boxWidth")) this.boxWidth = tag.getFloat("boxWidth");
        if (tag.contains("boxHeight")) this.boxHeight = tag.getFloat("boxHeight");
        if (tag.contains("boxDepth")) this.boxDepth = tag.getFloat("boxDepth"); // <-- load
        if (tag.contains("region")) this.region = Region.valueOf(tag.getString("region"));
    }

    private AABB computeCustomBoundingBox() {
        // Use the same convention as vanilla: posY is feet (minY)
        double halfW = (double) getBoxWidth() / 2.0;
        double halfD = (double) getBoxDepth() / 2.0;
        double minX = this.getX() - halfW;
        double minY = this.getY();
        double minZ = this.getZ() - halfD;
        double maxX = this.getX() + halfW;
        double maxY = this.getY() + getBoxHeight();
        double maxZ = this.getZ() + halfD;
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    @Override
    protected @NotNull AABB getBoundingBoxForPose(@NotNull Pose pose) {
        return computeCustomBoundingBox();
    }

    @Override
    public boolean isPassengerOfSameVehicle(@NotNull Entity p_20366_) {
        return p_20366_ == owner;
    }

    @Override
    public @NotNull InteractionResult interact(@NotNull Player player, @NotNull InteractionHand hand) {
        if (player.level().isClientSide()) return InteractionResult.PASS;

        double reach = player.getAttributeValue(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get());
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 end = eyePos.add(lookVec.scale(reach));
        BlockHitResult bhr = player.level().clip(new ClipContext(eyePos, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));

        if (bhr.getType() == HitResult.Type.BLOCK) {
            ItemStack stack = player.getItemInHand(hand);
            UseOnContext ctx = new UseOnContext(player, hand, bhr);
            InteractionResult itemResult = stack.useOn(ctx);
            if (itemResult.consumesAction()) return InteractionResult.SUCCESS;

            BlockState state = player.level().getBlockState(bhr.getBlockPos());
            InteractionResult blockRes = state.use(player.level(), player, hand, bhr);
            if (blockRes.consumesAction()) return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    @Override
    public @NotNull InteractionResult interactAt(@NotNull Player player, @NotNull Vec3 vec, @NotNull InteractionHand hand) {
        // Reuse the same logic for interactAt (or simply forward to interact)
        return this.interact(player, hand);
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }

    @Override
    public boolean skipAttackInteraction(@NotNull Entity attacker) {
        return attacker == owner;
    }

    @Override
    public @NotNull PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean isPickable() {
        if (this.owner == null) return false;

        if (level().isClientSide) {
            LocalPlayer client = Minecraft.getInstance().player;
            return client == null || !client.getUUID().equals(this.owner.getUUID());
        }

        return true;
    }

    @Override
    public @NotNull HumanoidArm getMainArm() {
        return HumanoidArm.LEFT;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public void travel(@NotNull Vec3 movementInput) {}

    @Override
    public void move(@NotNull MoverType type, @NotNull Vec3 pos) {}

    @Override
    public void push(@NotNull Entity other) {
        // Do nothing – prevents pushing and shoving
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean canCollideWith(@NotNull Entity entity) {
        if (this.owner == null) return false;
        return !(entity instanceof Player p && p.getUUID().equals(owner.getUUID()));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double p_19883_) {
        return !isOwnedByLocalPlayer();
    }

    private boolean isOwnedByLocalPlayer() {
        if (this.owner == null) return false;

        if (level().isClientSide) {
            LocalPlayer client = Minecraft.getInstance().player;
            return client == null || !client.getUUID().equals(this.owner.getUUID());
        }

        return false;
    }

    @Override
    public boolean causeFallDamage(float p_146828_, float p_146829_, @NotNull DamageSource p_146830_) {
        return owner.causeFallDamage(p_146828_, p_146829_, new DelegatedHitboxDamageSource(p_146830_));
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean attackable() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return true;
    }

    @Override
    public boolean isInvulnerable() {
        return false;
    }

    @Override
    public @NotNull Iterable<ItemStack> getArmorSlots() {
        return List.of();
    }

    @Override
    public @NotNull ItemStack getItemBySlot(@NotNull EquipmentSlot p_21127_) {
        return ItemStack.EMPTY;
    }

    @Override
    public void setItemSlot(@NotNull EquipmentSlot p_21036_, @NotNull ItemStack p_21037_) {

    }

    @Override
    public boolean hurt(@NotNull DamageSource source, float amount) {
        if (owner == null || !owner.isAlive() || owner.isDeadOrDying())
            return false;

        if (source.is(DamageTypes.CRAMMING)) return false;
        if (source.is(DamageTypes.IN_WALL) && !owner.isInWall()) return false;

        // Prevent multiple hitboxes from stacking damage on the same tick for the same source
        if (source.getEntity() == owner || source.getDirectEntity() == owner) return false;
        if (!HitboxRegistry.markDamageOnce(owner, source)) {
            return false;
        }
        System.out.printf("IVE BEEN HITTTTTTTTTTTTTTTTTTTT!! %s%n", this.region);

        // Determine which region(s) to target based on damage type
        HitboxEntity.Region[] targetRegions;

        if (source.is(DamageTypes.FALL)) {
            targetRegions = new HitboxEntity.Region[]{Region.LEG_LEFT, Region.LEG_RIGHT};
        } else if (source.is(DamageTypes.DROWN)) {
            targetRegions = new HitboxEntity.Region[]{Region.NONE};
        } else if (source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.LAVA)) {
            targetRegions = new HitboxEntity.Region[]{Region.TORSO, Region.LEG_LEFT, Region.LEG_RIGHT};
        } else {
            targetRegions = new HitboxEntity.Region[]{this.region};
        }

        float multiplier;
        try {
            multiplier = hitboxDamageMultipliers.get(getRegion().ordinal());
        } catch (Exception ignored) {
            multiplier = 1.0f;
        }

        owner.hurt(new DelegatedHitboxDamageSource(source), amount * multiplier);

        for (Region r : targetRegions) {
            HitboxRegistry.onHit(owner, r, source, amount * multiplier, owner.isDeadOrDying());
        }

        return true;
    }


    public Region getRegion() {
        return region;
    }
}