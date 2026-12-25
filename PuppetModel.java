package com.illusionary.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Head, halo, body, arms, a two-piece wisp tail and three orbiting shards. */
public class PuppetModel extends EntityModel<PuppetRenderState> {
    private final ModelPart all, head, halo, rightArm, leftArm, tail, tip, orbit;

    public PuppetModel(ModelPart root) {
        super(root);
        all = root.getChild("all");
        head = all.getChild("head");
        halo = all.getChild("halo");
        rightArm = all.getChild("right_arm");
        leftArm = all.getChild("left_arm");
        tail = all.getChild("tail");
        tip = tail.getChild("tip");
        orbit = all.getChild("orbit");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition all = mesh.getRoot().addOrReplaceChild("all", CubeListBuilder.create(), PartPose.ZERO);
        all.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8),
                PartPose.offset(0, 11, 0));
        all.addOrReplaceChild("halo", CubeListBuilder.create()
                .texOffs(0, 28).addBox(-4, 0, -5, 8, 1, 1)
                .texOffs(0, 28).addBox(-4, 0, 4, 8, 1, 1)
                .texOffs(0, 32).addBox(-5, 0, -4, 1, 1, 8)
                .texOffs(0, 32).addBox(4, 0, -4, 1, 1, 8), PartPose.offset(0, 0, 0));
        all.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 16).addBox(-3, 0, -2, 6, 8, 4),
                PartPose.offset(0, 11, 0));
        all.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(20, 16).addBox(-2, -1, -1, 2, 8, 2),
                PartPose.offset(-3, 12, 0));
        all.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(20, 16).mirror().addBox(0, -1, -1, 2, 8, 2),
                PartPose.offset(3, 12, 0));
        PartDefinition tail = all.addOrReplaceChild("tail",
                CubeListBuilder.create().texOffs(28, 16).addBox(-2, 0, -1.5f, 4, 3, 3), PartPose.offset(0, 19, 0));
        tail.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(44, 16).addBox(-1, 0, -1, 2, 3, 2),
                PartPose.offset(0, 3, 0));
        PartDefinition orbit = all.addOrReplaceChild("orbit", CubeListBuilder.create(), PartPose.offset(0, 14, 0));
        for (int i = 0; i < 3; i++) {
            float a = i * Mth.TWO_PI / 3;
            orbit.addOrReplaceChild("shard" + i, CubeListBuilder.create().texOffs(20, 28).addBox(-0.5f, -2, -0.5f, 1, 4, 1),
                    PartPose.offsetAndRotation(Mth.cos(a) * 8, 0, Mth.sin(a) * 8, 0, 0, 0.4f));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(PuppetRenderState state) {
        super.setupAnim(state); // resets every part to its default pose
        float t = state.ageInTicks;
        float move = Math.min(1, state.walkAnimationSpeed);

        // idle: bob, sway, spinning halo and shards
        all.y += Mth.sin(t * 0.12f) * 1.2f - 1;
        halo.y += Mth.sin(t * 0.2f) * 0.5f;
        halo.yRot = t * 0.08f;
        orbit.yRot = -t * 0.14f;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        head.xRot = state.xRot * Mth.DEG_TO_RAD;
        head.zRot = Mth.sin(t * 0.05f) * 0.12f;
        rightArm.zRot = 0.2f + Mth.sin(t * 0.1f) * 0.12f;
        leftArm.zRot = -rightArm.zRot;
        tail.xRot = Mth.sin(t * 0.15f) * 0.2f;
        tip.xRot = Mth.sin(t * 0.15f - 1) * 0.35f;

        // flying: lean forward, arms and tail trail behind
        all.xRot = move * 0.25f;
        rightArm.xRot = leftArm.xRot = move * 0.9f;
        tail.xRot += move * 0.6f;
        tip.xRot += move * 0.4f;

        // attack: arms swing overhead while the body spins
        if (state.attack > 0) {
            float swing = Mth.sin(state.attack * Mth.PI);
            rightArm.xRot = leftArm.xRot = -2.6f * swing;
            all.yRot = state.attack * Mth.TWO_PI;
            orbit.yRot += state.attack * Mth.TWO_PI;
        }

        // summon: unfold out of nothing
        if (t < 20) {
            float grow = t / 20;
            all.xScale = all.yScale = all.zScale = grow;
            all.y += 16 * (1 - grow); // keeps it growing from its middle
            all.yRot += (1 - grow) * Mth.TWO_PI * 2;
        }
    }
}
