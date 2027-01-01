package io.github.vickye2.kcounter.damage.util;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class FireExposureCheck {

    private FireExposureCheck() {}

    public record FireExposure(
            boolean standingOnFire,
            boolean insideFire,
            boolean soulFire,
            double submergedFraction, // 0.0 -> 1.0
            BlockPos primaryFirePos
    ) {
        public double submergedPercent() {
            return submergedFraction * 100.0;
        }

        public boolean anyFire() {
            return standingOnFire || insideFire;
        }
    }

    public static FireExposure check(LivingEntity entity) {
        Level level = entity.level();
        AABB body = entity.getBoundingBox();
        double bodyVolume = Math.max(1.0e-6, volume(body));

        // 1. Standing on fire (thin slice just beneath feet)
        AABB feetSupportBox = new AABB(
                body.minX,
                body.minY - 0.05,
                body.minZ,
                body.maxX,
                body.minY,
                body.maxZ
        );

        boolean standingOnFire = false;
        boolean soulFire = false;
        BlockPos primaryFirePos = null;

        for (BlockPos pos : BlockPos.betweenClosed(
                Mth.floor(feetSupportBox.minX),
                Mth.floor(feetSupportBox.minY),
                Mth.floor(feetSupportBox.minZ),
                Mth.floor(feetSupportBox.maxX),
                Mth.floor(feetSupportBox.maxY),
                Mth.floor(feetSupportBox.maxZ)
        )) {
            BlockState state = level.getBlockState(pos);
            if (isFireBlock(state)) {
                standingOnFire = true;
                soulFire |= state.is(Blocks.SOUL_FIRE);
                if (primaryFirePos == null) {
                    primaryFirePos = pos.immutable();
                }
            }
        }

        // 2. Inside fire + intersection volume for submersion %
        double submergedVolume = 0.0;
        boolean insideFire = false;

        int minX = Mth.floor(body.minX);
        int maxX = Mth.floor(body.maxX);
        int minY = Mth.floor(body.minY);
        int maxY = Mth.floor(body.maxY);
        int minZ = Mth.floor(body.minZ);
        int maxZ = Mth.floor(body.maxZ);

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!isFireBlock(state)) continue;

                    insideFire = true;
                    soulFire |= state.is(Blocks.SOUL_FIRE);
                    if (primaryFirePos == null) {
                        primaryFirePos = pos.immutable();
                    }

                    // Use the actual block collision/shape bounds if present, else full cube
                    AABB cell = new AABB(x, y, z, x + 1.0, y + 1.0, z + 1.0);
                    AABB overlap = intersect(body, cell);
                    if (overlap != null) {
                        submergedVolume += volume(overlap);
                    }
                }
            }
        }

        double fraction = Mth.clamp(submergedVolume / bodyVolume, 0.0, 1.0);

        return new FireExposure(
                standingOnFire,
                insideFire,
                soulFire,
                fraction,
                primaryFirePos
        );
    }

    public static boolean isFireBlock(BlockState state) {
        return state.getBlock() instanceof BaseFireBlock;
    }

    private static AABB intersect(AABB a, AABB b) {
        double minX = Math.max(a.minX, b.minX);
        double minY = Math.max(a.minY, b.minY);
        double minZ = Math.max(a.minZ, b.minZ);
        double maxX = Math.min(a.maxX, b.maxX);
        double maxY = Math.min(a.maxY, b.maxY);
        double maxZ = Math.min(a.maxZ, b.maxZ);

        if (minX >= maxX || minY >= maxY || minZ >= maxZ) {
            return null;
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static double volume(AABB box) {
        return Math.max(0.0, box.maxX - box.minX)
                * Math.max(0.0, box.maxY - box.minY)
                * Math.max(0.0, box.maxZ - box.minZ);
    }
}