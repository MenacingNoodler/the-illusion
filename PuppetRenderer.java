package com.illusionary.client;

import com.illusionary.PuppetEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public class PuppetRenderer extends MobRenderer<PuppetEntity, PuppetRenderState, PuppetModel> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("illusionary", "puppet"), "main");
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath("illusionary", "textures/entity/puppet.png");

    public PuppetRenderer(EntityRendererProvider.Context context) {
        super(context, new PuppetModel(context.bakeLayer(LAYER)), 0.25f);
    }

    @Override
    public PuppetRenderState createRenderState() { return new PuppetRenderState(); }

    @Override
    public void extractRenderState(PuppetEntity entity, PuppetRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.attack = entity.attackProgress(partialTick);
    }

    @Override
    public Identifier getTextureLocation(PuppetRenderState state) { return TEXTURE; }

    /** Always fully lit, so puppets glow in the dark. */
    @Override
    protected int getBlockLightLevel(PuppetEntity entity, BlockPos pos) { return 15; }
}
