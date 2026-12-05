package com.ajustor.mushoku.character;

import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.particle.MkParticles;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Vex;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Les pouvoirs propres aux boss du roman :
 * <ul>
 * <li>Perugius, le roi dragon blindé, appelle ses familiers ;</li>
 * <li>Orsted, le dieu dragon, défait les sorts lancés près de lui (la magie de perturbation) ;</li>
 * <li>Badigadi, le roi démon immortel, se régénère sans cesse et se relève une fois quand on l'abat.</li>
 * </ul>
 */
public final class CharacterPowers {
	/** Le dernier tick où le boss a commenté son pouvoir, pour ne pas le répéter à chaque fois. */
	private static final Map<CharacterEntity, Integer> LAST_SHOUT = new WeakHashMap<>();
	private static final int MAX_FAMILIARS = 4;

	private CharacterPowers() {
	}

	/** Appelé à chaque tick d'un boss qui a une cible. */
	static void bossTick(CharacterEntity boss, ServerLevel level, NovelCharacter c, LivingEntity target) {
		switch (c) {
			case PERUGIUS -> {
				if (boss.tickCount % (boss.isEnraged() ? 160 : 260) == 0) {
					summonFamiliars(boss, level, target);
				}
			}
			case ORSTED -> {
				if (boss.tickCount % 2 == 0) {
					disrupt(boss, level);
				}
			}
			case BADIGADI -> {
				if (boss.tickCount % 20 == 0 && boss.getHealth() < boss.getMaxHealth()) {
					boss.heal(boss.isEnraged() ? 3 : 1.5f);
				}
			}
			default -> {
			}
		}
	}

	/** Perugius ouvre un cercle et appelle deux de ses familiers, qui se battent pour lui un moment. */
	private static void summonFamiliars(CharacterEntity boss, ServerLevel level, LivingEntity target) {
		int present = level.getEntitiesOfClass(Vex.class, boss.getBoundingBox().inflate(32), v -> v.getOwner() == boss).size();
		int count = Math.min(2, MAX_FAMILIARS - present);
		if (count <= 0) {
			return;
		}
		boss.startCasting(30);
		for (int i = 0; i < count; i++) {
			Vex vex = EntityTypes.VEX.create(level, EntitySpawnReason.MOB_SUMMONED);
			if (vex == null) {
				return;
			}
			double a = boss.getRandom().nextDouble() * Math.PI * 2;
			vex.snapTo(boss.getX() + Math.cos(a) * 1.5, boss.getY() + 1.5, boss.getZ() + Math.sin(a) * 1.5, 0, 0);
			vex.finalizeSpawn(level, level.getCurrentDifficultyAt(boss.blockPosition()), EntitySpawnReason.MOB_SUMMONED, null);
			vex.setOwner(boss);
			vex.setBoundOrigin(boss.blockPosition());
			vex.setLimitedLife(20 * (25 + boss.getRandom().nextInt(10)));
			vex.setCustomName(Component.translatable("entity.mushoku.perugius_familiar"));
			vex.setTarget(target);
			level.addFreshEntity(vex);
			level.sendParticles(MkParticles.glow(0xFFE08A, 0.3f, 20), true, true, vex.getX(), vex.getY(), vex.getZ(),
					20, 0.3, 0.3, 0.3, 0.05);
		}
		Fx.shockwave(level, boss.position(), 3, 0xFFE08A, 14);
		level.playSound(null, boss.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.2f, 1.1f);
		shoutSometimes(boss, "summon");
	}

	/** Orsted défait chaque sort lancé près de lui : le projectile se disperse en étincelles. */
	private static void disrupt(CharacterEntity boss, ServerLevel level) {
		boolean any = false;
		for (SpellProjectile shot : level.getEntitiesOfClass(SpellProjectile.class, boss.getBoundingBox().inflate(10),
				p -> p.getOwner() != boss)) {
			level.sendParticles(MkParticles.glow(0xC8D8FF, 0.25f, 10), true, true, shot.getX(), shot.getY(), shot.getZ(),
					16, 0.3, 0.3, 0.3, 0.08);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, shot.getX(), shot.getY(), shot.getZ(), 8, 0.2, 0.2, 0.2, 0.1);
			shot.discard();
			any = true;
		}
		if (any) {
			boss.startCasting(10);
			level.playSound(null, boss.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
			shoutSometimes(boss, "disrupt");
		}
	}

	/** Badigadi se relève : toute sa vie lui revient, dans une explosion de rires. */
	static void revive(CharacterEntity boss, ServerLevel level) {
		boss.setHealth(boss.getMaxHealth());
		boss.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 4));
		boss.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 60, 4));
		boss.startCasting(40);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY() + 1, boss.getZ(), 1, 0, 0, 0, 0);
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, boss.getX(), boss.getY() + 1, boss.getZ(), 80, 1, 1.2, 1, 0.1);
		level.sendParticles(MkParticles.glow(0xB070FF, 0.4f, 30), true, true, boss.getX(), boss.getY() + 1, boss.getZ(),
				60, 1.2, 1.2, 1.2, 0.2);
		level.playSound(null, boss.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.HOSTILE, 1.5f, 0.7f);
		Fx.shockwave(level, boss.position(), 8, 0xB070FF, 20);
	}

	private static void shoutSometimes(CharacterEntity boss, String key) {
		Integer last = LAST_SHOUT.get(boss);
		if (last == null || boss.tickCount - last > 400) {
			LAST_SHOUT.put(boss, boss.tickCount);
			boss.shout(key);
		}
	}
}
