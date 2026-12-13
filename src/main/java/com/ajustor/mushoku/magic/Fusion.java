package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.world.TemporaryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Deux écoles d'attaque mêlées en un seul sort, comme le fait Rudeus : l'eau et la terre font la boue,
 * l'eau et le feu la vapeur. L'école principale garde la forme et les dégâts ; la seconde ajoute à chaque
 * coup un effet, et à l'impact une marque sur le terrain.
 */
public enum Fusion {
	/** Eau et terre : la boue qui englue (le Bourbier de Rudeus, en petit). */
	MUD(Element.WATER, Element.EARTH, 0x7A5A3A),
	/** Eau et feu : la vapeur brûlante qui aveugle. */
	STEAM(Element.WATER, Element.FIRE, 0xE8F0F4),
	/** Feu et terre : la roche en fusion. */
	MAGMA(Element.FIRE, Element.EARTH, 0xFF5A10),
	/** Feu et vent : le vent attise les flammes. */
	FIRESTORM(Element.FIRE, Element.WIND, 0xFFA040),
	/** Eau et vent : le nuage d'orage, et la foudre (comme Cumulonimbus). */
	THUNDER(Element.WATER, Element.WIND, 0xB8D8FF),
	/** Terre et vent : le sable arraché qui aveugle et repousse. */
	SANDSTORM(Element.EARTH, Element.WIND, 0xE0C890);

	private final Element a;
	private final Element b;
	private final int color;

	Fusion(Element a, Element b, int color) {
		this.a = a;
		this.b = b;
		this.color = color;
	}

	/** La combinaison de deux écoles, dans un ordre ou dans l'autre ; {@code null} si elles ne se mêlent pas. */
	public static Fusion of(Element first, Element second) {
		if (first == null || second == null || first == second) {
			return null;
		}
		for (Fusion fusion : values()) {
			if (fusion.a == first && fusion.b == second || fusion.a == second && fusion.b == first) {
				return fusion;
			}
		}
		return null;
	}

	public int color() {
		return 0xFF000000 | color;
	}

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	public Component displayName() {
		return Component.translatable("fusion.mushoku." + key());
	}

	/** Ce que la combinaison ajoute, en une phrase (pour la fiche du sort). */
	public Component description() {
		return Component.translatable("fusion.mushoku." + key() + ".desc");
	}

	/** La part des dégâts du coup que la combinaison ajoute (la foudre et la vapeur seulement). */
	public float bonusFactor() {
		return switch (this) {
			case THUNDER -> 0.5f;
			case STEAM -> 0.25f;
			default -> 0;
		};
	}

	/** Combien de temps dure ce que la combinaison laisse sur une cible, en ticks, pour un coup de {@code damage}. */
	public static int effectTicks(float damage) {
		return (int) (60 + Math.min(damage, 20) * 4);
	}

	/** L'effet de la combinaison sur une créature touchée par un coup de {@code damage}. */
	public void hit(ServerLevel level, Entity direct, Entity owner, LivingEntity target, float damage) {
		int ticks = effectTicks(damage);
		float bonus = damage * bonusFactor();
		switch (this) {
			case MUD -> {
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 3));
				target.setDeltaMovement(target.getDeltaMovement().multiply(0.3, 1, 0.3));
				splash(level, target.position(), 0x6A4A2A, 12);
			}
			case STEAM -> {
				target.setInvulnerableTime(0);
				target.hurtServer(level, level.damageSources().indirectMagic(direct, owner), bonus);
				target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks / 2, 0));
				cloud(level, target.position().add(0, target.getBbHeight() * 0.5, 0), 1.2, 16);
			}
			case MAGMA -> {
				target.igniteForSeconds(ticks / 20f + 2);
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks / 2, 1));
			}
			case FIRESTORM -> {
				target.igniteForSeconds(ticks / 20f + 4);
				Vec3 away = target.position().subtract(direct.position());
				away = away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize().scale(1.2);
				target.setDeltaMovement(target.getDeltaMovement().add(away.x, 0.45, away.z));
				target.needsSync = true;
			}
			case THUNDER -> {
				bolt(level, owner, target.position());
				target.setInvulnerableTime(0);
				target.hurtServer(level, level.damageSources().indirectMagic(direct, owner), bonus);
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 4));
			}
			case SANDSTORM -> {
				target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks / 2, 0));
				Vec3 away = target.position().subtract(direct.position());
				away = away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize().scale(0.9);
				target.setDeltaMovement(target.getDeltaMovement().add(away.x, 0.3, away.z));
				target.needsSync = true;
			}
		}
	}

	/** La marque que la combinaison laisse là où le sort frappe. */
	public void ground(ServerLevel level, Vec3 at, float power, Entity owner) {
		int radius = 1 + (int) Math.min(4, power / 2);
		int ticks = 100 + (int) Math.min(power, 8) * 20;
		RandomSource random = level.getRandom();
		switch (this) {
			case MUD -> {
				surface(level, at, radius, (pos, state) -> {
					if (TemporaryBlocks.place(level, pos, com.ajustor.mushoku.registry.MkBlocks.QUAGMIRE.defaultBlockState(), ticks, false)) {
						TemporaryBlocks.place(level, pos.below(), Blocks.MUD.defaultBlockState(), ticks, false);
					}
				});
				splash(level, at, 0x6A4A2A, 30);
				level.playSound(null, at.x, at.y, at.z, SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 2f, 0.5f);
			}
			case STEAM -> {
				cloud(level, at, radius + 1.5, 60);
				for (LivingEntity e : near(level, at, radius + 1.5, owner)) {
					e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
				}
				level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 2f, 0.6f);
			}
			case MAGMA -> {
				surface(level, at, radius, (pos, state) -> {
					if (random.nextFloat() < 0.75f) {
						TemporaryBlocks.place(level, pos, Blocks.MAGMA_BLOCK.defaultBlockState(), ticks, false);
					}
				});
				level.sendParticles(MkParticles.ember(0xFF6A10, 0.3f, 30), true, true, at.x, at.y + 0.3, at.z, 40,
						radius * 0.5, 0.2, radius * 0.5, 0.15);
				level.playSound(null, at.x, at.y, at.z, SoundEvents.LAVA_POP, SoundSource.PLAYERS, 2f, 0.6f);
			}
			case FIRESTORM -> {
				for (int i = 0; i < 48; i++) {
					double angle = i * 0.4;
					double r = 0.4 + i * (radius + 1.5) / 48.0;
					level.sendParticles(MkParticles.ember(0xFF8A20, 0.3f, 24), true, true, at.x + Math.cos(angle) * r,
							at.y + 0.2 + i * 0.05, at.z + Math.sin(angle) * r, 1, 0, 0.05, 0, 0.05);
				}
				for (LivingEntity e : near(level, at, radius + 1.5, owner)) {
					e.igniteForSeconds(4);
				}
				level.playSound(null, at.x, at.y, at.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 0.6f);
			}
			case THUNDER -> bolt(level, owner, at);
			case SANDSTORM -> {
				BlockState sand = Blocks.SAND.defaultBlockState();
				for (int i = 0; i < 40; i++) {
					double angle = random.nextDouble() * Math.PI * 2;
					double r = random.nextDouble() * (radius + 2);
					level.sendParticles(SpellVisuals.shard(sand), true, true, at.x + Math.cos(angle) * r, at.y + 0.3 + random.nextDouble() * 2,
							at.z + Math.sin(angle) * r, 1, 0, 0, 0, 0);
				}
				level.sendParticles(MkParticles.smoke(0xD8C08A, 1.4f, 40), true, true, at.x, at.y + 0.8, at.z, 20,
						radius, 0.6, radius, 0.05);
				for (LivingEntity e : near(level, at, radius + 2, owner)) {
					e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
				}
				level.playSound(null, at.x, at.y, at.z, SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 2f, 0.5f);
			}
		}
	}

	/** Le sillage du projectile : quelques particules de la seconde école. */
	public com.ajustor.mushoku.particle.MagicParticleOptions trail() {
		return switch (this) {
			case MUD -> MkParticles.splash(0x6A4A2A, 0.14f, 16);
			case STEAM, SANDSTORM -> MkParticles.smoke(color, 0.5f, 14);
			case MAGMA, FIRESTORM -> MkParticles.ember(color, 0.2f, 14);
			case THUNDER -> MkParticles.spark(color, 0.18f, 6);
		};
	}

	private static void bolt(ServerLevel level, Entity owner, Vec3 at) {
		LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt != null) {
			// Visuelle seulement : les dégâts sont ceux du sort, pas un incendie de plus.
			bolt.setPos(at);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
		}
		level.sendParticles(MkParticles.spark(0xA8D8FF, 0.28f, 8), true, true, at.x, at.y + 0.5, at.z, 30, 0.8, 0.5, 0.8, 0.5);
	}

	private static void splash(ServerLevel level, Vec3 at, int rgb, int count) {
		level.sendParticles(MkParticles.splash(rgb, 0.25f, 22), true, true, at.x, at.y + 0.3, at.z, count, 0.5, 0.1, 0.5, 0.3);
	}

	private static void cloud(ServerLevel level, Vec3 at, double radius, int count) {
		level.sendParticles(MkParticles.smoke(0xF0F6FA, 1.8f, 50), true, true, at.x, at.y + 0.5, at.z, count,
				radius * 0.5, 0.5, radius * 0.5, 0.03);
	}

	private static java.util.List<LivingEntity> near(ServerLevel level, Vec3 at, double radius, Entity owner) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, 2, radius),
				e -> e != owner && e.isAlive() && e.position().distanceToSqr(at) <= radius * radius);
	}

	/** Les blocs de sol naturel, en surface, dans un disque autour de {@code at}. */
	private static void surface(ServerLevel level, Vec3 at, int radius, java.util.function.BiConsumer<BlockPos, BlockState> action) {
		BlockPos origin = BlockPos.containing(at);
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				if (dx * dx + dz * dz > radius * radius + 1) {
					continue;
				}
				for (int dy = 2; dy >= -3; dy--) {
					BlockPos pos = origin.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (level.getBlockState(pos.above()).canBeReplaced() && SpellEffects.naturalGround(state)) {
						action.accept(pos, state);
						break;
					}
				}
			}
		}
	}
}
