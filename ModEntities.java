package com.illusionary;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
    private static final ResourceKey<EntityType<?>> PUPPET_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath("illusionary", "puppet"));

    public static final EntityType<PuppetEntity> PUPPET = Registry.register(BuiltInRegistries.ENTITY_TYPE, PUPPET_KEY,
            EntityType.Builder.<PuppetEntity>of(PuppetEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.1f)
                    .noSave()      // puppets never persist in the world
                    .noSummon()
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(PUPPET_KEY));

    public static void init() {
        FabricDefaultAttributeRegistry.register(PUPPET, PuppetEntity.createAttributes());
    }
}
