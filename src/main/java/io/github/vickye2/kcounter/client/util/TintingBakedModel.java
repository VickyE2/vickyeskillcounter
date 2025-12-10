package io.github.vickye2.kcounter.client.util;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class TintingBakedModel implements BakedModel {
    private final BakedModel parent;
    private final int tint;

    public TintingBakedModel(BakedModel parent, int tint) {
        this.parent = parent;
        this.tint = tint;
    }

    @Override
    public @NotNull List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, @NotNull RandomSource rand) {
        List<BakedQuad> quads = parent.getQuads(state, side, rand);
        List<BakedQuad> tinted = new ArrayList<>(quads.size());

        for (BakedQuad q : quads) {
            int[] v = q.getVertices().clone();
            // Modify vertex color data
            for (int i = 0; i < v.length; i += 8) {
                v[i + 3] = tint; // vertex color
            }
            tinted.add(new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade()));
        }
        return tinted;
    }

    @Override
    public boolean useAmbientOcclusion() {
        return parent.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return parent.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return parent.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return parent.isCustomRenderer();
    }

    @Override
    public @NotNull TextureAtlasSprite getParticleIcon() {
        return parent.getParticleIcon();
    }

    @Override
    public @NotNull ItemOverrides getOverrides() {
        return parent.getOverrides();
    }
}
