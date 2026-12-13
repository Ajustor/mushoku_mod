package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.entity.SpellProjectile;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class MkEntities {
	public static final EntityType<SpellProjectile> SPELL_PROJECTILE = register("spell_projectile",
			EntityType.Builder.<SpellProjectile>of(SpellProjectile::new, MobCategory.MISC)
					.sized(0.4f, 0.4f).clientTrackingRange(8).updateInterval(1));

	/** Le passage d'un portail ancien (voir {@link com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity}). */
	public static final EntityType<com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity> DUNGEON_PORTAL = register("dungeon_portal",
			EntityType.Builder.<com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity>of(
					com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity::new, MobCategory.MISC)
					.sized(2.4f, 3.4f).clientTrackingRange(8).updateInterval(20).noSummon());

	private MkEntities() {
	}

	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(String name,
			EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, Mushoku.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void register() {
	}
}
