package com.ajustor.mushoku.magic;

import org.joml.Vector3f;
import org.joml.Quaternionf;
import net.minecraft.world.entity.Display;
import net.minecraft.util.RandomSource;
import com.ajustor.mushoku.registry.MkBlocks;
import com.ajustor.mushoku.block.QuagmireBlock;
import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.world.BlockFx;
import com.ajustor.mushoku.world.MagicTasks;
import com.ajustor.mushoku.world.Terrain;
import com.ajustor.mushoku.world.MagicWeather;
import com.ajustor.mushoku.world.TemporaryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.function.Consumer;

/**
 * Ce que font les sorts dans le monde. L'école dit la matière (feu, eau, vent, terre…), la forme dit
 * ce qu'on en fait (boule, lance, mur, pluie, explosion…), la puissance dit l'ampleur. Les sorts du
 * roman et les sorts créés passent par ici de la même façon.
 * <p>
 * Les grands sorts se jouent en plusieurs temps : le ciel se charge, puis il frappe.
 */
public final class SpellEffects {
	private SpellEffects() {
	}

	public static void cast(ServerPlayer player, Spell spell, float multiplier) {
		SpellVisuals.release(player, spell);
		ServerLevel level = player.level();
		effect(level, player, spell, multiplier);
		int every = isExodus(spell) ? 0 : isElectric(spell) ? 6 : repeatInterval(spell.form());
		if (every > 0) {
			// Un sort instantané se répète tant que le mage le maintient : chaque salve coûte le prix du sort.
			Casting.Channel channel = Casting.channel(player);
			channel.base(player, every);
			MagicTasks.sustain(every, channel::held, t -> {
				if (t > 0 && t % every == 0 && player.isAlive()) {
					effect(level, player, spell, multiplier);
				}
			}, () -> {
			});
		}
	}

	/** Le temps entre deux salves d'un sort instantané maintenu (0 : le sort dure de lui-même). */
	private static int repeatInterval(SpellForm form) {
		return switch (form) {
			case BOLT -> 30;
			case BURST -> 50;
			case CLEANSE -> 20;
			default -> 0;
		};
	}

	private static void effect(ServerLevel level, ServerPlayer player, Spell spell, float multiplier) {
		Element element = spell.element();
		int power = spell.power();
		switch (spell.form()) {
			case BALL, LANCE -> projectile(level, player, spell, multiplier);
			case WALL -> wall(level, player, element, power, multiplier);
			case RAIN -> {
				if (spell.id().equals("mist")) {
					mist(level, player, power);
				} else {
					rain(level, player, element, power, multiplier, spell.fusion());
				}
			}
			case BURST -> {
				if (isExodus(spell)) {
					exodus(level, player, power, multiplier);
				} else if (spell.id().equals("frost_nova")) {
					frostNova(level, player, power, multiplier);
				} else {
					burst(level, player, element, power, multiplier, spell.fusion());
				}
			}
			case MIRE -> mire(level, player, power, multiplier);
			case STORM -> storm(level, player, power, multiplier);
			case BOLT -> {
				if (isElectric(spell)) {
					electric(level, player, power, multiplier);
				} else {
					bolt(level, player, power, multiplier);
				}
			}
			case HEAL -> heal(level, player, power, multiplier);
			case SHIELD -> {
				if (spell.id().equals("disturb_magic")) {
					disturb(level, player);
				} else {
					shield(level, player, power);
				}
			}
			case CLEANSE -> cleanse(level, player, power);
		}
	}

	// ---- Boules et lances ---------------------------------------------------------------------

	private static void projectile(ServerLevel level, ServerPlayer player, Spell spell, float multiplier) {
		Charging.cast(player, spell, multiplier);
	}

	public static void projectileHitEntity(ServerLevel level, SpellProjectile shot, Entity target, float damage) {
		Entity owner = shot.getOwner();
		if (target == owner) {
			return;
		}
		if (shot.drilling()) {
			// L'obus perceur ne laisse aucun répit : il traverse, quelle que soit la garde de la cible.
			target.setInvulnerableTime(0);
		}
		hurt(level, shot, owner, target, damage, shot.element(), shot.fusion());
		if (shot.fusion() != null) {
			shot.fusion().ground(level, shot.position(), shot.power(), owner);
		}
		if (shot.element() == Element.WATER && shot.form() == SpellForm.LANCE && target instanceof LivingEntity living) {
			// La lance de glace gèle ce qu'elle touche.
			living.setTicksFrozen(Math.max(living.getTicksFrozen(), 200));
			living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2));
		}
		if (shot.element() == Element.WATER && shot.form() == SpellForm.LANCE) {
			freeze(level, shot.position(), 1.5 + Math.min(shot.power(), 12) * 0.5);
		}
		impact(level, shot.position(), shot.element(), shot.power());
		if (!shot.drilling()) {
			blast(level, shot, shot.position(), target);
		}
	}

	/**
	 * La glace se répand depuis l'impact : l'eau gèle, le sol se couvre de givre et de pics de glace,
	 * et tout ce qui se trouve là est saisi par le froid. Le gel fond au bout d'un moment.
	 */
	private static void freeze(ServerLevel level, Vec3 at, double radius) {
		BlockPos center = BlockPos.containing(at);
		int r = (int) Math.ceil(radius);
		int ticks = (int) (200 + radius * 40);
		RandomSource random = level.getRandom();
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > radius + random.nextDouble() * 0.8 - 0.4) {
					continue;
				}
				for (int dy = 2; dy >= -3; dy--) {
					BlockPos pos = center.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					int delay = (int) (d * 1.5);
					if (state.getFluidState().is(net.minecraft.tags.FluidTags.WATER) && state.getBlock() == Blocks.WATER
							&& level.getBlockState(pos.above()).isAir()) {
						MagicTasks.later(delay, () -> TemporaryBlocks.place(level, pos, Blocks.ICE.defaultBlockState(), ticks, false));
						break;
					}
					if (!state.canBeReplaced() && level.getBlockState(pos.above()).canBeReplaced()
							&& level.getBlockState(pos.above()).getFluidState().isEmpty()) {
						BlockPos above = pos.above();
						BlockState frost = random.nextFloat() < 0.15f && d < radius * 0.7 ? Blocks.PACKED_ICE.defaultBlockState()
								: Blocks.SNOW.defaultBlockState();
						MagicTasks.later(delay, () -> {
							if (TemporaryBlocks.place(level, above, frost, ticks, true)) {
								level.sendParticles(MkParticles.glow(0xCFEFFF, 0.2f, 14), true, true, above.getX() + 0.5, above.getY() + 0.2,
										above.getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0.02);
							}
						});
						break;
					}
				}
			}
		}
		forEachLiving(level, null, at, radius, 3, e -> {
			e.setTicksFrozen(Math.max(e.getTicksFrozen(), 160));
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3));
			e.clearFire();
		});
		level.sendParticles(MkParticles.smoke(0xE8F8FF, 1f, 30), true, true, at.x, at.y + 0.3, at.z, 20, radius * 0.4, 0.2, radius * 0.4, 0.02);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.6f);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.POWDER_SNOW_PLACE, SoundSource.PLAYERS, 1.5f, 0.6f);
		Fx.shockwave(level, at, radius * 1.3, 0xBFEFFF, 14);
	}

	public static void projectileHitBlock(ServerLevel level, SpellProjectile shot, BlockHitResult hit) {
		if (shot.element() == Element.WATER && shot.form() == SpellForm.LANCE) {
			freeze(level, hit.getLocation(), 1.5 + Math.min(shot.power(), 12) * 0.5);
		}
		// Un perceur qui bute (roche trop dure, bord du monde) s'arrête là et éclate.
		shot.drilled(Float.MAX_VALUE);
		impact(level, hit.getLocation(), shot.element(), shot.power());
		if (shot.fusion() != null) {
			shot.fusion().ground(level, hit.getLocation(), shot.power(), shot.getOwner());
		}
		blast(level, shot, hit.getLocation(), null);
	}

	/**
	 * L'explosion d'un projectile puissant : un cratère (feu et terre), et une onde qui frappe et
	 * projette tout autour, d'autant plus loin que le tir était chargé.
	 */
	private static void blast(ServerLevel level, SpellProjectile shot, Vec3 at, Entity alreadyHit) {
		Entity owner = shot.getOwner();
		if (shot.element() == Element.WATER && shot.form() == SpellForm.BALL) {
			waterSplash(level, shot, at, alreadyHit);
			return;
		}
		double radius = craterRadius(shot.power());
		Terrain.crater(level, at, radius, shot.element(), owner);
		if (shot.power() < 3) {
			return;
		}
		double reach = Math.min(40, radius * 1.25);
		ServerPlayer caster = owner instanceof ServerPlayer p ? p : null;
		forEachLiving(level, caster, at, reach, reach, e -> {
			if (e == alreadyHit || e == owner) {
				return;
			}
			double d = e.position().distanceTo(at);
			float falloff = (float) Math.max(0, 1 - d / reach);
			if (falloff <= 0) {
				return;
			}
			hurt(level, shot, owner, e, shot.damage() * 0.6f * falloff, shot.element(), shot.fusion());
			Vec3 away = e.position().subtract(at);
			Vec3 push = away.lengthSqr() > 0.01 ? away.normalize().scale(0.6 + 1.4 * falloff) : Vec3.ZERO;
			e.setDeltaMovement(e.getDeltaMovement().add(push.x, 0.3 + 0.5 * falloff, push.z));
			e.needsSync = true;
		});
		SpellVisuals.shake(level, at, Math.min(96, 16 + radius * 4), (float) Math.min(1, 0.2 + radius * 0.05));
		Fx.shockwave(level, at, Math.min(48, reach * 1.2), shot.element() == Element.EARTH ? 0xFFD8A8 : shot.element().color(),
				(int) Math.min(40, 14 + radius));
		if (radius > 3) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS,
					(float) Math.min(8, 1 + radius * 0.3), 0.6f);
			level.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.2f, 0.7f);
		}
	}

	/**
	 * La Boule d'eau éclate : une gerbe d'eau jaillit, une vague renverse tout autour, éteint les feux,
	 * et le sol est noyé un instant avant que l'eau ne s'écoule.
	 */
	private static void waterSplash(ServerLevel level, SpellProjectile shot, Vec3 at, Entity alreadyHit) {
		Entity owner = shot.getOwner();
		float p = Math.min(shot.power(), 16);
		double radius = 1.5 + p * 0.6;
		int water = Charging.WATER;
		level.sendParticles(MkParticles.splash(water, 0.3f, 26), true, true, at.x, at.y + 0.3, at.z, (int) Math.min(220, 40 + p * 20),
				radius * 0.25, 0.2, radius * 0.25, 0.5 + p * 0.03);
		level.sendParticles(MkParticles.glow(0x9AD4FF, 0.3f, 14), true, true, at.x, at.y + 0.5, at.z, (int) Math.min(60, 10 + p * 5),
				radius * 0.3, 0.4, radius * 0.3, 0.2);
		level.sendParticles(MkParticles.ring(0xBFE4FF, (float) radius * 1.6f, 12), true, true, at.x, at.y + 0.2, at.z, 1, 0, 0, 0, 0);
		for (int k = 0; k < 3; k++) {
			double r = radius * (0.4 + k * 0.3);
			level.sendParticles(MkParticles.ripple(water, (float) r, 22 + k * 4), true, true, at.x, at.y + 0.1, at.z, 1, 0, 0, 0, 0);
		}
		// L'écume de la vague, qui roule vers l'extérieur.
		for (int i = 0; i < 24; i++) {
			double a = Mth.TWO_PI * i / 24;
			level.sendParticles(MkParticles.smoke(0xE8F4FF, 0.8f, 18), true, true, at.x + Math.cos(a) * radius * 0.3, at.y + 0.3,
					at.z + Math.sin(a) * radius * 0.3, 0, Math.cos(a), 0.1, Math.sin(a), 0.25 + p * 0.02);
		}
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, Math.min(6, 1.5f + p * 0.3f), 0.6f);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 1.2f, 0.7f);
		Fx.shockwave(level, at, radius * 1.4, 0x7FC0FF, 16);
		SpellVisuals.shake(level, at, 12 + radius * 2, Math.min(0.6f, 0.1f + p * 0.03f));
		// La vague renverse et trempe tout ce qui l'entoure.
		ServerPlayer caster = owner instanceof ServerPlayer sp ? sp : null;
		forEachLiving(level, caster, at, radius, radius, e -> {
			if (e == owner) {
				return;
			}
			double d = e.position().distanceTo(at);
			float falloff = (float) Math.max(0.2, 1 - d / radius);
			if (e != alreadyHit) {
				hurt(level, shot, owner, e, shot.damage() * 0.35f * falloff, Element.WATER);
			}
			Vec3 away = e.position().subtract(at);
			Vec3 push = away.horizontalDistanceSqr() > 0.01 ? new Vec3(away.x, 0, away.z).normalize() : Vec3.ZERO;
			double strength = (0.7 + p * 0.2) * falloff;
			e.setDeltaMovement(e.getDeltaMovement().add(push.x * strength, 0.35 + 0.15 * falloff * Math.min(p, 6), push.z * strength));
			e.clearFire();
			e.needsSync = true;
		});
		BlockPos center = BlockPos.containing(at);
		int r = (int) Math.ceil(radius);
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -2, -r), center.offset(r, 2, r))) {
			if (level.getBlockState(pos).is(BlockTags.FIRE) && pos.distSqr(center) <= radius * radius) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			}
		}
		// Le sol est noyé : de l'eau qui se répand, puis s'écoule et disparaît.
		int ticks = (int) Math.min(400, 40 + p * 25);
		int pools = Math.min(9, 1 + (int) (p / 2));
		for (int i = 0; i < pools; i++) {
			double a = level.getRandom().nextDouble() * Mth.TWO_PI;
			double d = i == 0 ? 0 : level.getRandom().nextDouble() * radius * 0.5;
			BlockPos column = BlockPos.containing(at.x + Math.cos(a) * d, at.y + 0.5, at.z + Math.sin(a) * d);
			for (int dy = 1; dy >= -2; dy--) {
				BlockPos pos = column.above(dy);
				if (level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos).getFluidState().isEmpty()
						&& level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
					TemporaryBlocks.place(level, pos, Blocks.WATER.defaultBlockState(), ticks, true);
					break;
				}
			}
		}
	}

	/** Le cratère d'un projectile : à peine un trou pour une petite boule, un gouffre pour un tir très chargé. */
	private static double craterRadius(float power) {
		return 0.4 + power * 0.45;
	}

	/** L'impact d'un projectile : un éclat de matière, d'autant plus grand que le sort est puissant. */
	private static void impact(ServerLevel level, Vec3 at, Element element, float power) {
		power = Math.min(power, 8);
		SpellVisuals.emit(level, SpellVisuals.matter(element), at.x, at.y, at.z, (int) (12 + power * 10), 0.3 + power * 0.1, 0.15);
		SpellVisuals.emit(level, SpellVisuals.dust(element, 1.2f), at.x, at.y, at.z, (int) (6 + power * 6), 0.4, 0.05);
		if (power >= 2) {
			SpellVisuals.emit(level, MkParticles.flare(0xFFD8A0, 3.5f, 9), at.x, at.y, at.z, 1, 0, 0);
		}
		// Des éclats de matière et, pour les gros projectiles, une onde dans le sol.
		if (power >= 1.5f) {
			BlockFx.debris(level, at, (int) (4 + power * 4), 0.3 + power * 0.08, element);
		}
		if (power >= 3) {
			BlockFx.groundWave(level, at, 2.5 + power, 7, 0.45f);
		}
		level.playSound(null, at.x, at.y, at.z, switch (element) {
			case FIRE -> SoundEvents.FIRECHARGE_USE;
			case WATER -> SoundEvents.GENERIC_SPLASH;
			case WIND -> SoundEvents.WIND_CHARGE_BURST.value();
			case EARTH -> SoundEvents.STONE_BREAK;
			default -> SoundEvents.AMETHYST_BLOCK_BREAK;
		}, SoundSource.PLAYERS, 1f, 0.9f);
	}

	// ---- Murs ---------------------------------------------------------------------------------

	/**
	 * Un mur qui surgit du sol, rangée par rangée, devant le mage et en travers de son regard. La terre
	 * donne de la roche, l'eau de la glace, le feu du magma ; le vent, un rideau qui repousse.
	 */
	private static void wall(ServerLevel level, ServerPlayer player, Element element, int power, float multiplier) {
		Direction facing = player.getDirection();
		Direction side = facing.getClockWise();
		BlockPos base = player.blockPosition().relative(facing, 3);
		int half = SpellStats.wallHalfWidth(power);
		int height = SpellStats.wallHeight(power);
		int duration = SpellStats.wallTicks(power);
		Casting.Channel channel = Casting.channel(player);
		if (element == Element.WIND) {
			channel.base(player, duration / 2);
			windWall(level, player, channel, Vec3.atBottomCenterOf(base), facing, half, height, duration / 2);
			return;
		}
		channel.base(player, duration);
		if (element == Element.EARTH) {
			earthWall(level, player, channel, power, multiplier, duration);
			return;
		}
		if (element == Element.FIRE) {
			fireWall(level, player, channel, base, facing, half, height + 1, power, multiplier, duration);
			return;
		}
		BlockState state = switch (element) {
			case WATER -> Blocks.PACKED_ICE.defaultBlockState();
			case FIRE -> Blocks.MAGMA_BLOCK.defaultBlockState();
			default -> Blocks.PACKED_MUD.defaultBlockState();
		};
		BlockState top = element == Element.EARTH ? Blocks.MUD_BRICKS.defaultBlockState() : state;
		// Le mur part du sol réel, même sur une pente.
		List<BlockPos> columns = new ArrayList<>();
		for (int i = -half; i <= half; i++) {
			BlockPos column = base.relative(side, i);
			for (int dy = 2; dy >= -3; dy--) {
				BlockPos below = column.above(dy - 1);
				if (!level.getBlockState(below).canBeReplaced() && level.getBlockState(column.above(dy)).canBeReplaced()) {
					column = column.above(dy);
					break;
				}
			}
			columns.add(column);
		}
		Map<BlockPos, Integer> placed = new LinkedHashMap<>();
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t < height * 2 && t % 2 == 0) {
				int row = t / 2;
				for (BlockPos column : columns) {
					BlockPos pos = column.above(row);
					if (TemporaryBlocks.place(level, pos, row == height - 1 ? top : state, duration - t + 40, true)) {
						placed.put(pos, row);
						level.sendParticles(SpellVisuals.shard(state), pos.getX() + 0.5, pos.getY(),
								pos.getZ() + 0.5, 8, 0.4, 0.1, 0.4, 0.1);
					}
				}
				level.playSound(null, base, element == Element.WATER ? SoundEvents.GLASS_PLACE : SoundEvents.ROOTED_DIRT_PLACE,
						SoundSource.PLAYERS, 1.2f, 0.6f + row * 0.1f);
			}
			if (t >= duration - 20 && t % 10 == 0) {
				// Le mage maintient le mur debout.
				placed.keySet().forEach(pos -> TemporaryBlocks.expireIn(level, pos, 40));
			}
			if (element == Element.FIRE && t % 3 == 0) {
				// Des flammes dansent sur le mur de magma tant qu'il tient.
				for (BlockPos column : columns) {
					BlockPos top2 = column.above(height);
					SpellVisuals.emit(level, MkParticles.ember(0xFF7A1A, 0.28f, 16), top2.getX() + 0.5, top2.getY(), top2.getZ() + 0.5, 2, 0.3, 0.02);
				}
			}
		}, () -> {
			// Le mur s'effondre, du sommet vers le sol.
			placed.forEach((pos, row) -> TemporaryBlocks.expireIn(level, pos, 1 + (height - 1 - row) * 3));
			level.playSound(null, base, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
		});
		SpellVisuals.shake(level, Vec3.atCenterOf(base), 10, 0.1f + power * 0.05f);
		BlockFx.debris(level, Vec3.atCenterOf(base), 6 + power * 4, 0.35, element);
	}

	/**
	 * Le Mur de feu : un rideau de flammes jaillit du sol devant le mage. Il ne retient rien, mais tout ce
	 * qui le franchit brûle et en est repoussé ; les flèches et les boules de feu ennemies s'y consument.
	 */
	private static void fireWall(ServerLevel level, ServerPlayer player, Casting.Channel channel, BlockPos base, Direction facing, int half,
			int height, int power, float multiplier, int duration) {
		Direction side = facing.getClockWise();
		Vec3 along = Vec3.atLowerCornerOf(side.getUnitVec3i());
		Vec3 normal = Vec3.atLowerCornerOf(facing.getUnitVec3i());
		// Le pied du rideau suit le sol.
		BlockPos ground = base;
		for (int dy = 2; dy >= -3; dy--) {
			if (!level.getBlockState(base.above(dy - 1)).canBeReplaced() && level.getBlockState(base.above(dy)).canBeReplaced()) {
				ground = base.above(dy);
				break;
			}
		}
		Vec3 foot = Vec3.atBottomCenterOf(ground);
		long id = Fx.newId();
		float damage = SpellStats.wallDamage(power) * multiplier;
		AABB box = new AABB(foot, foot).inflate(Math.abs(along.x) * (half + 0.5) + Math.abs(normal.x) * 0.8, 0,
				Math.abs(along.z) * (half + 0.5) + Math.abs(normal.z) * 0.8).expandTowards(0, height, 0);
		level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 2f, 0.5f);
		level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2f, 0.6f);
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t % 4 == 0) {
				Fx.flameSheet(level, id, foot, along, half + 0.5, height, 8);
			}
			for (int i = 0; i < 3; i++) {
				double s = (level.getRandom().nextDouble() * 2 - 1) * half;
				Vec3 p = foot.add(along.scale(s));
				level.sendParticles(MkParticles.ember(0xFF7A1A, 0.28f, 16), true, true, p.x, p.y + level.getRandom().nextDouble() * height, p.z, 1,
						0.2, 0.2, 0.2, 0.03);
			}
			if (t % 15 == 0) {
				level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 2f, 0.7f);
			}
			for (Entity e : level.getEntities(player, box)) {
				if (e instanceof net.minecraft.world.entity.projectile.Projectile && !(e instanceof SpellProjectile)) {
					// Les projectiles ennemis se consument dans le rideau.
					level.sendParticles(MkParticles.smoke(0x2A2630, 0.8f, 20), true, true, e.getX(), e.getY(), e.getZ(), 6, 0.1, 0.1, 0.1, 0.02);
					e.discard();
					continue;
				}
				if (t % 5 == 0 && e instanceof LivingEntity living) {
					hurt(level, player, player, living, damage, Element.FIRE);
					living.igniteForSeconds(5);
					// Celui qui traverse est rejeté du côté d'où il vient.
					double sideOf = Math.signum(e.position().subtract(foot).dot(normal));
					Vec3 push = normal.scale((sideOf == 0 ? 1 : sideOf) * 0.6);
					e.setDeltaMovement(e.getDeltaMovement().add(push.x, 0.2, push.z));
					e.needsSync = true;
				}
			}
		}, () -> level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.5f, 0.6f));
		SpellVisuals.shake(level, foot, 10, 0.1f + power * 0.05f);
	}

	/**
	 * Le Mur de terre, tel que Rudeus le dresse : le sol devant le mage se soulève d'un seul bloc, dans un
	 * grondement et un nuage de poussière, en un rempart incurvé qui l'abrite. La terre qu'il arrache
	 * laisse un fossé devant le mur. Quand le sort cesse, le mur s'enfonce dans le sol d'où il est venu.
	 */
	private static void earthWall(ServerLevel level, ServerPlayer player, Casting.Channel channel, int power, float multiplier,
			int duration) {
		Direction facing = player.getDirection();
		Direction side = facing.getClockWise();
		BlockPos base = player.blockPosition().relative(facing, 3);
		int half = 1 + power + (multiplier > 1.4f ? 1 : 0);
		int height = 2 + power;
		int thick = power >= 3 ? 2 : 1;
		int rise = 12;
		// Les blocs du mur, par colonne : la matière vient du sol sous chaque colonne.
		record Piece(BlockPos pos, BlockState state, int row, int delay) {
		}
		List<Piece> pieces = new ArrayList<>();
		List<BlockPos> trench = new ArrayList<>();
		for (int i = -half; i <= half; i++) {
			// Un arc : les extrémités se rabattent vers le mage.
			int back = (int) Math.round(i * i / (half * 2.2));
			for (int layer = 0; layer < thick; layer++) {
				BlockPos column = base.relative(side, i).relative(facing, layer - back);
				for (int dy = 2; dy >= -3; dy--) {
					BlockPos below = column.above(dy - 1);
					if (!level.getBlockState(below).canBeReplaced() && level.getBlockState(column.above(dy)).canBeReplaced()) {
						column = column.above(dy);
						break;
					}
				}
				BlockState ground = level.getBlockState(column.below());
				boolean rocky = naturalStone(ground);
				for (int row = 0; row < height; row++) {
					BlockPos pos = column.above(row);
					if (!level.getBlockState(pos).canBeReplaced()) {
						continue;
					}
					BlockState state = row == height - 1 ? (rocky ? Blocks.STONE_BRICKS : Blocks.MUD_BRICKS).defaultBlockState()
							: (rocky ? Blocks.STONE : Blocks.PACKED_MUD).defaultBlockState();
					pieces.add(new Piece(pos, state, row, Math.abs(i)));
				}
				if (layer == thick - 1) {
					// La terre arrachée laisse un fossé devant le mur.
					BlockPos dig = column.relative(facing).below();
					BlockState dug = level.getBlockState(dig);
					if ((softGround(dug) || naturalStone(dug)) && level.getBlockState(dig.above()).canBeReplaced()) {
						trench.add(dig);
					}
				}
			}
		}
		// Le mur sort de terre : chaque bloc monte depuis le sous-sol, du centre vers les bords.
		List<Display.BlockDisplay> rising = new ArrayList<>();
		for (Piece piece : pieces) {
			if (!BlockFx.hasRoom(1)) {
				break;
			}
			float drop = height + 0.5f;
			Display.BlockDisplay d = BlockFx.block(level, Vec3.atCenterOf(piece.pos()), piece.state(),
					BlockFx.centered(new Vector3f(0, -drop, 0), new Quaternionf(), 1.001f), rise + half + 4, false);
			BlockFx.animateLater(d, BlockFx.centered(new Vector3f(), new Quaternionf(), 1.001f), rise, 1 + piece.delay());
			rising.add(d);
		}
		Map<BlockPos, Integer> placed = new LinkedHashMap<>();
		Vec3 center = Vec3.atBottomCenterOf(base);
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t <= rise + half + 1) {
				// Poussière à la base, grondement, le sol tremble.
				for (int k = 0; k < 6; k++) {
					Piece p = pieces.isEmpty() ? null : pieces.get(level.getRandom().nextInt(pieces.size()));
					if (p != null && p.row() == 0) {
						level.sendParticles(MkParticles.smoke(0x8A7356, 1.1f, 30), true, true, p.pos().getX() + 0.5, p.pos().getY() + 0.2,
								p.pos().getZ() + 0.5, 1, 0.5, 0.1, 0.5, 0.03);
						level.sendParticles(SpellVisuals.shard(p.state()), true, true, p.pos().getX() + 0.5, p.pos().getY() + 0.3,
								p.pos().getZ() + 0.5, 2, 0.4, 0.1, 0.4, 0.15);
					}
				}
				if (t % 3 == 0) {
					level.playSound(null, base, SoundEvents.ROOTED_DIRT_PLACE, SoundSource.PLAYERS, 1.6f, 0.4f + t * 0.02f);
					level.playSound(null, base, SoundEvents.GRAVEL_BREAK, SoundSource.PLAYERS, 1.2f, 0.5f);
				}
				if (t % 4 == 0) {
					SpellVisuals.shake(level, center, 14, 0.12f + power * 0.04f);
				}
			}
			if (t == 2) {
				for (BlockPos dig : trench) {
					TemporaryBlocks.place(level, dig, Blocks.AIR.defaultBlockState(), duration + 40, false);
				}
			}
			if (t == rise + half + 1) {
				// Le mur est debout : les vrais blocs remplacent l'image qui montait.
				for (Piece piece : pieces) {
					if (TemporaryBlocks.place(level, piece.pos(), piece.state(), duration - t + 40, true)) {
						placed.put(piece.pos(), piece.row());
					}
				}
				rising.forEach(Display.BlockDisplay::discard);
				level.playSound(null, base, SoundEvents.MUD_BRICKS_PLACE, SoundSource.PLAYERS, 2f, 0.5f);
				BlockFx.groundWave(level, center, half + 2, 8, 0.25f);
			}
			if (t >= duration - 20 && t % 10 == 0) {
				// Le mage maintient le mur debout.
				placed.keySet().forEach(pos -> TemporaryBlocks.expireIn(level, pos, 40));
				trench.forEach(pos -> TemporaryBlocks.expireIn(level, pos, 40));
			}
		}, () -> {
			// Le mur s'enfonce dans le sol d'où il est venu, et le fossé se referme.
			placed.forEach((pos, row) -> {
				BlockState state = level.getBlockState(pos);
				TemporaryBlocks.expireIn(level, pos, 0);
				if (BlockFx.hasRoom(1)) {
					Display.BlockDisplay d = BlockFx.block(level, Vec3.atCenterOf(pos), state,
							BlockFx.centered(new Vector3f(), new Quaternionf(), 1.001f), 18, false);
					BlockFx.animateLater(d, BlockFx.centered(new Vector3f(0, -(height + 0.5f), 0), new Quaternionf(), 1.001f), 14, 1);
				}
			});
			trench.forEach(pos -> TemporaryBlocks.expireIn(level, pos, 14));
			level.playSound(null, base, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1.6f, 0.5f);
			SpellVisuals.shake(level, center, 12, 0.1f);
		});
	}

	/** Pendant l'incantation d'un mur de terre, le sol où il va se dresser frémit déjà. */
	public static void wallOmen(ServerPlayer player, float progress) {
		ServerLevel level = player.level();
		Direction facing = player.getDirection();
		Direction side = facing.getClockWise();
		BlockPos base = player.blockPosition().relative(facing, 3);
		for (int i = -3; i <= 3; i++) {
			if (level.getRandom().nextFloat() > 0.3f + progress * 0.5f) {
				continue;
			}
			BlockPos pos = base.relative(side, i);
			level.sendParticles(MkParticles.smoke(0x8A7356, 0.5f + progress * 0.6f, 20), true, true, pos.getX() + 0.5, pos.getY() + 0.1,
					pos.getZ() + 0.5, 1, 0.3, 0, 0.3, 0.01);
			level.sendParticles(SpellVisuals.shard(Blocks.DIRT.defaultBlockState()), true, true, pos.getX() + 0.5, pos.getY() + 0.1,
					pos.getZ() + 0.5, 1, 0.3, 0, 0.3, 0.08 + progress * 0.1);
		}
		level.playSound(null, base, SoundEvents.ROOTED_DIRT_STEP, SoundSource.PLAYERS, 0.6f + progress, 0.5f);
		SpellVisuals.shake(level, Vec3.atCenterOf(base), 8, 0.04f + progress * 0.08f);
	}

	// ---- Exodus Flame ---------------------------------------------------------------------------

	/** La Flamme d'Exode : un torrent de feu, et non une explosion. */
	static boolean isElectric(Spell spell) {
		return spell.id().equals("electric");
	}

	// ---- Sorts de Rudeus ------------------------------------------------------------------------

	/**
	 * Électrique, le sort que Rudeus a inventé : un courant jaillit de sa main et bondit d'ennemi en
	 * ennemi, en arcs crépitants. Il ne tue pas d'un coup, mais il saisit et engourdit ; tant que le mage
	 * le maintient, il ne lâche pas sa proie.
	 */
	private static void electric(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		Vec3 hand = Charging.muzzle(player);
		Vec3 look = player.getLookAngle();
		double range = 12 + power * 2;
		int jumps = 2 + power;
		float damage = (2.5f + power * 1.2f) * multiplier;
		List<LivingEntity> struck = new ArrayList<>();
		Vec3 from = hand;
		AABB area = player.getBoundingBox().inflate(range);
		for (int k = 0; k < jumps; k++) {
			Vec3 origin = from;
			boolean first = k == 0;
			LivingEntity next = level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive() && !struck.contains(e)
					&& !e.isAlliedTo(player)).stream()
					.filter(e -> {
						Vec3 to = e.getBoundingBox().getCenter();
						if (first) {
							// Le premier arc part devant le mage, vers ce qu'il vise.
							Vec3 d = to.subtract(origin);
							return d.length() < range && d.normalize().dot(look) > 0.75 && player.hasLineOfSight(e);
						}
						return to.distanceTo(origin) < 7 + power;
					})
					.min(java.util.Comparator.comparingDouble(e -> e.getBoundingBox().getCenter().distanceToSqr(origin)))
					.orElse(null);
			if (next == null) {
				break;
			}
			Vec3 to = next.getBoundingBox().getCenter();
			Fx.arc(level, from, to, first ? 0.16 : 0.11, 0xA8D4FF, 5);
			float wet = next.isInWaterOrRain() ? 1.5f : 1f;
			hurt(level, player, player, next, damage * wet / (1 + k * 0.25f), Element.WATER);
			next.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 3));
			next.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1));
			level.sendParticles(MkParticles.spark(0xCFE8FF, 0.25f, 6), true, true, to.x, to.y, to.z, 10, 0.3, 0.4, 0.3, 0.3);
			level.playSound(null, to.x, to.y, to.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.5f,
					1.6f + level.getRandom().nextFloat() * 0.4f);
			struck.add(next);
			from = to;
		}
		if (struck.isEmpty()) {
			// Personne à frapper : le courant se perd dans ce que vise le mage.
			HitResult hit = target(player, range);
			Vec3 to = hit.getLocation();
			Fx.arc(level, hand, to, 0.13, 0xA8D4FF, 4);
			level.sendParticles(MkParticles.spark(0xCFE8FF, 0.25f, 6), true, true, to.x, to.y, to.z, 8, 0.2, 0.2, 0.2, 0.3);
			if (hit.getType() == HitResult.Type.BLOCK && level.getRandom().nextFloat() < 0.1f) {
				Terrain.scorch(level, BlockPos.containing(to), ((BlockHitResult) hit).getDirection(), player);
			}
		}
		// De petits arcs crépitent autour de la main.
		for (int i = 0; i < 2; i++) {
			Vec3 spark = hand.add((level.getRandom().nextDouble() - 0.5) * 1.2, (level.getRandom().nextDouble() - 0.5) * 1.2,
					(level.getRandom().nextDouble() - 0.5) * 1.2);
			Fx.arc(level, hand, spark, 0.05, 0xCFE8FF, 3);
		}
		level.playSound(null, hand.x, hand.y, hand.z, SoundEvents.BEEHIVE_WORK, SoundSource.PLAYERS, 0.6f, 2f);
		if (level.getRandom().nextFloat() < 0.3f) {
			level.playSound(null, hand.x, hand.y, hand.z, SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.15f, 2f);
		}
	}

	/**
	 * La Nova de givre : un souffle d'hiver part du mage en anneau. Le sol blanchit sous lui, des pics de
	 * glace jaillissent sur son passage, et tout ce qu'il touche est saisi par le gel.
	 */
	private static void frostNova(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		Vec3 center = player.position();
		double radius = 5 + power * 2.5;
		int spread = 14;
		float damage = (3 + power * 2.5f) * multiplier;
		freeze(level, center, radius);
		Fx.shockwave(level, center, radius * 1.15, 0xBFEFFF, spread + 6);
		Fx.gust(level, center, radius, spread + 4);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 2f, 0.5f);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 2f, 0.5f);
		java.util.Set<LivingEntity> frozen = new java.util.HashSet<>();
		MagicTasks.run(spread, t -> {
			double r = radius * (t + 1) / spread;
			// Les pics de glace, au front de l'onde.
			int spikes = (int) (r * 1.1);
			for (int i = 0; i < spikes && BlockFx.hasRoom(1); i++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double d = r - level.getRandom().nextDouble() * radius / spread;
				iceSpike(level, center.add(Math.cos(a) * d, 0, Math.sin(a) * d), new Vec3(Math.cos(a), 0, Math.sin(a)),
						0.4 + level.getRandom().nextDouble() * 0.3 + power * 0.05, 1.2 + level.getRandom().nextDouble() * (1 + power * 0.4));
			}
			level.sendParticles(MkParticles.smoke(0xE8F8FF, 1.2f, 30), true, true, center.x, center.y + 0.3, center.z, 16, r * 0.5, 0.1, r * 0.5,
					0.01);
			if (t % 3 == 0) {
				level.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.5f + t * 0.05f);
			}
			forEachLiving(level, player, center, r, 4, e -> {
				if (!frozen.add(e)) {
					return;
				}
				hurt(level, player, player, e, damage, Element.WATER);
				e.setTicksFrozen(Math.max(e.getTicksFrozen(), 300));
				e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 4));
				e.setDeltaMovement(Vec3.ZERO);
				e.needsSync = true;
				// Une gangue de glace autour de la victime.
				iceSpike(level, e.position(), new Vec3(0, 0, 1), e.getBbWidth() * 1.3, e.getBbHeight() * 1.1);
			});
		});
		SpellVisuals.shake(level, center, 16 + radius, 0.2f + power * 0.05f);
	}

	/** Un pic de glace qui jaillit du sol, penché vers {@code outward}, puis fond. */
	private static void iceSpike(ServerLevel level, Vec3 at, Vec3 outward, double width, double height) {
		BlockPos column = BlockPos.containing(at);
		Vec3 foot = null;
		for (int dy = 2; dy >= -3; dy--) {
			BlockPos pos = column.above(dy);
			if (!level.getBlockState(pos.below()).canBeReplaced() && level.getBlockState(pos).canBeReplaced()) {
				foot = new Vec3(at.x, pos.getY(), at.z);
				break;
			}
		}
		if (foot == null) {
			return;
		}
		org.joml.Quaternionf tilt = new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) (outward.x * 0.45), 1, (float) (outward.z * 0.45))
				.rotateY(level.getRandom().nextFloat() * Mth.TWO_PI);
		org.joml.Vector3f size = new org.joml.Vector3f((float) width, (float) height, (float) width);
		BlockState ice = level.getRandom().nextFloat() < 0.35f ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
		int ttl = 140 + level.getRandom().nextInt(40);
		Display.BlockDisplay d = BlockFx.block(level, foot, ice, BlockFx.centered(new org.joml.Vector3f(0, -0.05f, 0), tilt,
				new org.joml.Vector3f((float) width, 0.05f, (float) width)), ttl, false);
		BlockFx.animateLater(d, BlockFx.centered(tilt.transform(new org.joml.Vector3f(0, (float) height / 2, 0)), tilt, size), 3, 1);
		// Elle fond en s'enfonçant.
		BlockFx.animateLater(d, BlockFx.centered(new org.joml.Vector3f(0, -0.05f, 0), tilt, new org.joml.Vector3f((float) width * 0.6f, 0.05f,
				(float) width * 0.6f)), 30, ttl - 32);
	}

	/**
	 * La Brume : un banc de brouillard s'élève autour du mage et noie tout dans le blanc. Les monstres
	 * perdent leur proie de vue, les autres joueurs n'y voient plus rien ; le mage, lui, s'y fond.
	 */
	private static void mist(ServerLevel level, ServerPlayer player, int power) {
		Vec3 center = player.position();
		double radius = 6 + power * 2;
		int duration = 200 + power * 60;
		long id = Fx.newId();
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, duration);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 2f, 0.5f);
		AABB area = new AABB(center, center).inflate(radius, 3, radius).expandTowards(0, radius * 0.6, 0);
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t % 10 == 0) {
				Fx.mist(level, id, center, radius, radius * 0.55, 20);
			}
			for (int i = 0; i < 6; i++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
				level.sendParticles(MkParticles.smoke(0xE4ECF2, 2.4f, 60), true, true, center.x + Math.cos(a) * r, center.y + 0.4,
						center.z + Math.sin(a) * r, 0, 0, 0.05, 0, 1);
			}
			if (t % 10 != 0) {
				return;
			}
			for (Entity e : level.getEntities((Entity) null, area)) {
				if (e.position().distanceToSqr(center) > radius * radius) {
					continue;
				}
				e.clearFire();
				if (e == player) {
					player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 25, 0, false, false));
				} else if (e instanceof net.minecraft.world.entity.Mob mob) {
					mob.setTarget(null);
					mob.getNavigation().stop();
					mob.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0));
				} else if (e instanceof LivingEntity living) {
					living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0));
				}
			}
		}, () -> {
		});
	}

	static boolean isExodus(Spell spell) {
		return spell.id().equals("exodus_flame");
	}

	/**
	 * La Flamme d'Exode : un torrent de feu jaillit de la main du mage, droit devant, tant qu'il le
	 * nourrit. Tout ce qui se trouve dans le cône brûle ; le sol se calcine, s'embrase, et finit par
	 * fondre sous le jet. Le torrent suit le regard du mage et s'allonge à mesure qu'il dure.
	 */
	private static void exodus(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		int base = 40 + power * 10;
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, base);
		double reach = (12 + power * 3) * Math.min(1.5, multiplier);
		float damage = (2.5f + power * 1.2f) * multiplier;
		long fxId = Fx.newId();
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1.5f, 0.5f);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2f, 0.5f);
		MagicTasks.sustain(base, () -> channel.held() && player.isAlive() && !player.isRemoved(), t -> {
			if (!player.isAlive() || player.isRemoved()) {
				return;
			}
			Vec3 origin = Charging.muzzle(player);
			Vec3 dir = player.getLookAngle();
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
			Vec3 up = side.cross(dir).normalize();
			// Le jet s'établit en quelques ticks, puis s'allonge tant qu'on le tient.
			double len = reach * Math.min(1, (t + 1) / 6.0) * (1 + Math.min(0.5, t / 200.0));
			Fx.cone(level, fxId, origin, dir, len, 0.17, 0xFF8030, 4);
			for (int i = 0; i < 60; i++) {
				double f = Math.pow(level.getRandom().nextDouble(), 0.8);
				double d = f * len;
				double spread = 0.2 + d * 0.18;
				Vec3 p = origin.add(dir.scale(d)).add(side.scale(level.getRandom().nextGaussian() * spread * 0.5))
						.add(up.scale(level.getRandom().nextGaussian() * spread * 0.5));
				Vec3 v = dir.scale(0.5 + level.getRandom().nextDouble() * 0.4);
				ParticleOptions flame = f < 0.15 ? MkParticles.glow(0xFFF4D0, 0.35f, 6)
						: f < 0.55 ? (i % 2 == 0 ? MkParticles.glow(0xFFA030, (float) (0.4 + d * 0.06), 8) : MkParticles.ember(0xFFB040, 0.3f, 10))
						: f < 0.9 ? MkParticles.glow(0xFF5A10, (float) (0.5 + d * 0.07), 9)
						: MkParticles.smoke(0x3A2A20, (float) (0.8 + d * 0.05), 24);
				level.sendParticles(flame, true, true, p.x, p.y, p.z, 0, v.x, v.y, v.z, 1);
			}
			level.sendParticles(MkParticles.flare(0xFFE0A0, 1.4f, 3), true, true, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
			if (t % 4 == 0) {
				// Tout ce qui est dans le cône brûle.
				Vec3 end = origin.add(dir.scale(len));
				AABB box = new AABB(origin, end).inflate(0.5 + len * 0.1);
				for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
					if (e == player || e.isAlliedTo(player) || !e.isAlive()) {
						continue;
					}
					Vec3 rel = e.position().add(0, e.getBbHeight() / 2, 0).subtract(origin);
					double along = rel.dot(dir);
					if (along < 0 || along > len) {
						continue;
					}
					double perp = rel.subtract(dir.scale(along)).length();
					if (perp <= 0.3 + along * 0.18 + e.getBbWidth() / 2) {
						hurt(level, player, player, e, damage, Element.FIRE);
						e.setDeltaMovement(e.getDeltaMovement().add(dir.scale(0.12)));
						e.needsSync = true;
					}
				}
				level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1f,
						0.5f + level.getRandom().nextFloat() * 0.3f);
			}
			if (t % 3 == 0) {
				// Le jet lèche le sol et les murs : ils se calcinent et s'embrasent.
				for (int k = 0; k < 3; k++) {
					Vec3 ray = dir.add(side.scale(level.getRandom().nextGaussian() * 0.12)).add(up.scale(level.getRandom().nextGaussian() * 0.12))
							.normalize();
					BlockHitResult hit = level.clip(new ClipContext(origin, origin.add(ray.scale(len)), ClipContext.Block.COLLIDER,
							ClipContext.Fluid.NONE, player));
					if (hit.getType() == HitResult.Type.BLOCK) {
						Terrain.scorch(level, hit.getBlockPos(), hit.getDirection(), player);
						if (t % 12 == 0 && k == 0) {
							// Sous un jet qui dure, la roche finit par fondre.
							Terrain.crater(level, hit.getLocation(), 1.1 + power * 0.2, Element.FIRE, player);
							level.sendParticles(MkParticles.flare(0xFF8030, 2.5f, 6), true, true, hit.getLocation().x, hit.getLocation().y,
									hit.getLocation().z, 1, 0, 0, 0, 0);
						}
					}
				}
			}
			if (t % 10 == 0) {
				level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2f, 0.6f);
				level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 2f, 0.7f);
			}
			if (t % 6 == 0) {
				SpellVisuals.shake(level, origin, 6, 0.06f);
			}
		}, () -> {
			// Le torrent s'éteint : une dernière bouffée de fumée.
			Vec3 origin = Charging.muzzle(player);
			level.sendParticles(MkParticles.smoke(0x4A3A30, 1f, 30), true, true, origin.x, origin.y, origin.z, 12, 0.3, 0.3, 0.3, 0.05);
			level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1f, 0.8f);
		});
	}

	/** Pendant l'incantation de la Flamme d'Exode, le feu s'enroule déjà dans la main du mage. */
	public static void flameOmen(ServerPlayer player, float progress) {
		ServerLevel level = player.level();
		Vec3 at = Charging.muzzle(player);
		int n = 4 + (int) (progress * 14);
		for (int i = 0; i < n; i++) {
			double a = level.getRandom().nextDouble() * Mth.TWO_PI;
			double r = 0.3 + (1 - progress) * 0.8 + level.getRandom().nextDouble() * 0.3;
			Vec3 from = at.add(Math.cos(a) * r, (level.getRandom().nextDouble() - 0.5) * r, Math.sin(a) * r);
			Vec3 v = at.subtract(from).scale(0.2);
			level.sendParticles(i % 3 == 0 ? MkParticles.ember(0xFFB040, 0.25f, 10) : MkParticles.glow(0xFF7A20, 0.2f + progress * 0.25f, 6),
					true, true, from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
		}
		level.sendParticles(MkParticles.glow(0xFFE0A0, 0.2f + progress * 0.6f, 4), true, true, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		if (level.getRandom().nextInt(3) == 0) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_AMBIENT, SoundSource.PLAYERS, 0.5f + progress, 0.8f);
		}
	}

	private static void windWall(ServerLevel level, ServerPlayer owner, Casting.Channel channel, Vec3 center, Direction facing, int half,
			int height, int duration) {
		Vec3 push = Vec3.atLowerCornerOf(facing.getUnitVec3i()).scale(0.6);
		Direction side = facing.getClockWise();
		AABB box = new AABB(center, center).inflate(Math.abs(side.getStepX()) * half + 0.8, height,
				Math.abs(side.getStepZ()) * half + 0.8).move(0, height / 2.0, 0);
		MagicTasks.sustain(duration, channel::held, t -> {
			for (int i = 0; i < 6; i++) {
				double s = (level.getRandom().nextDouble() * 2 - 1) * half;
				level.sendParticles(MkParticles.smoke(0xF0F0F5, 0.9f, 30), true, true, center.x + side.getStepX() * s,
						center.y + level.getRandom().nextDouble() * height, center.z + side.getStepZ() * s, 1, 0, 0.2, 0, 0.02);
			}
			if (t % 10 == 0) {
				level.sendParticles(MkParticles.ring(0xE8F4FF, 3f, 10), true, true, center.x, center.y + height / 2.0, center.z, 1, half / 2.0, 0.5,
						half / 2.0, 0);
			}
			for (Entity e : level.getEntities(owner, box)) {
				e.setDeltaMovement(e.getDeltaMovement().add(push));
				e.needsSync = true;
			}
		}, () -> {
		});
	}

	// ---- Pluies, cascades, tornades ------------------------------------------------------------

	/**
	 * Une zone frappée longtemps : une cascade d'eau qui écrase, une pluie de feu, une grêle de pierres,
	 * ou une tornade qui soulève tout.
	 */
	private static void rain(ServerLevel level, ServerPlayer player, Element element, int power, float multiplier, Fusion fusion) {
		Vec3 center = targetPoint(player, 32);
		if (fusion != null) {
			fusion.ground(level, center, power, player);
		}
		double radius = SpellStats.rainRadius(power);
		int duration = SpellStats.rainTicks(power);
		float damage = SpellStats.rainDamage(power) * multiplier;
		SpellVisuals.groundCircle(level, center.add(0, 0.1, 0), radius, element, 0, 6, 0.8f);
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, duration);
		MagicWeather.Kind sky = power >= 3 && (element == Element.WATER || element == Element.WIND) ? MagicWeather.Kind.RAIN
				: power >= 4 && element == Element.FIRE ? MagicWeather.Kind.CLEAR : null;
		if (element == Element.WIND) {
			tornado(level, player, channel, center, radius, duration, damage, power, sky);
			return;
		}
		long waterfall = Fx.newId();
		MagicTasks.sustain(duration, channel::held, t -> {
			if (element == Element.WATER) {
				if (t % 4 == 0) {
					Fx.waterfall(level, waterfall, center, radius * 0.75, 18, 8);
				}
				if (t == 8 || t > 8 && t % 25 == 0) {
					flood(level, center, radius, 60);
					level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 3f, 0.5f);
				}
				if (t >= 8 && t % 2 == 0) {
					level.sendParticles(MkParticles.splash(Charging.WATER, 0.3f, 22), true, true, center.x, center.y + 0.3, center.z, 12,
							radius * 0.4, 0.1, radius * 0.4, 0.4);
				}
			}
			if (sky != null && t % 20 == 0) {
				MagicWeather.hold(level, sky, 60);
			}
			double rot = t * 0.15;
			int drops = (int) (radius * radius * 1.5);
			for (int i = 0; i < drops; i++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
				double x = center.x + Math.cos(a) * r, z = center.z + Math.sin(a) * r;
				switch (element) {
					case FIRE -> {
						level.sendParticles(MkParticles.ember(0xFF7A1A, 0.28f, 16), true, true, x, center.y + 6, z, 0, 0, -1, 0, 0.6);
						level.sendParticles(MkParticles.glow(0xFF6A10, 0.22f, 30, 0.04f), true, true, x, center.y + 7, z, 1, 0, 0, 0, 0);
					}
					case EARTH -> level.sendParticles(SpellVisuals.shard(Blocks.GRAVEL.defaultBlockState()), true, true, x, center.y + 7, z, 1, 0, 0, 0, 0);
					default -> {
						if (i % 4 == 0) {
							level.sendParticles(MkParticles.glow(0x9AD4FF, 0.2f, 12, 0.03f), true, true, x, center.y + 0.2, z, 1, 0.1, 0, 0.1, 0.2);
						}
					}
				}
			}
			if (t % 4 == 0) {
				SpellVisuals.groundCircle(level, center.add(0, 0.1, 0), radius, element, rot, 6, 0.4f);
			}
			if (t % 10 == 0) {
				level.playSound(null, center.x, center.y, center.z, element == Element.FIRE ? SoundEvents.FIRE_AMBIENT
						: SoundEvents.WEATHER_RAIN_ABOVE, SoundSource.PLAYERS, 1.5f, 0.8f);
				forEachLiving(level, player, center, radius, 6, e -> {
					hurt(level, player, player, e, damage, element, fusion);
					if (element == Element.WATER) {
						// La cascade plaque au sol.
						e.setDeltaMovement(e.getDeltaMovement().add(0, -0.6, 0));
						e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1));
						e.needsSync = true;
					}
				});
			}
		}, () -> {
		});
	}

	/** L'eau de la cascade noie le sol autour de son pied, puis s'écoule. */
	private static void flood(ServerLevel level, Vec3 center, double radius, int ticks) {
		int r = (int) Math.ceil(radius);
		BlockPos c = BlockPos.containing(center);
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				if (dx * dx + dz * dz > radius * radius || level.getRandom().nextFloat() < 0.4f) {
					continue;
				}
				for (int dy = 2; dy >= -2; dy--) {
					BlockPos pos = c.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (state.is(BlockTags.FIRE)) {
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
					}
					if (state.canBeReplaced() && state.getFluidState().isEmpty()
							&& level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
						TemporaryBlocks.place(level, pos, Blocks.WATER.defaultBlockState(), ticks, true);
						break;
					}
				}
			}
		}
	}

	/**
	 * La Tornade : une colonne de vent qui s'évase vers le ciel. Elle arrache au sol de la terre, des
	 * pierres, des touffes d'herbe, qui tournent en montant ; elle aspire ce qui l'approche, le soulève
	 * et le recrache à son sommet. Elle avance là où le mage regarde, tant qu'il la maintient.
	 */
	private static void tornado(ServerLevel level, ServerPlayer player, Casting.Channel channel, Vec3 start, double radius,
			int duration, float damage, int power, MagicWeather.Kind sky) {
		double height = 8 + radius * 2;
		Vec3[] center = {start};
		RandomSource random = level.getRandom();
		// Les débris qui tournent dans la colonne : de vrais morceaux du sol, en image.
		record Debris(Display.BlockDisplay display, double[] state) {
		}
		List<Debris> debris = new ArrayList<>();
		int count = 10 + power * 4;
		long fxId = Fx.newId();
		level.playSound(null, start.x, start.y, start.z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 2f, 0.4f);
		MagicTasks.sustain(duration, () -> channel.held() && player.isAlive(), t -> {
			if (sky != null && t % 20 == 0) {
				MagicWeather.hold(level, sky, 60);
			}
			// La tornade avance lentement vers là où le mage regarde, en suivant le sol.
			Vec3 goal = targetPoint(player, 40);
			Vec3 step = goal.subtract(center[0]).multiply(1, 0, 1);
			if (step.lengthSqr() > 0.04) {
				step = step.normalize().scale(Math.min(0.18, step.length()));
			}
			Vec3 next = center[0].add(step);
			BlockPos ground = BlockFx.surface(level, next.x, next.z);
			center[0] = ground != null && Math.abs(ground.getY() + 1 - next.y) < 4 ? new Vec3(next.x, ground.getY() + 1, next.z) : next;
			Vec3 c = center[0];
			double grow = Math.min(1, (t + 1) / 20.0);
			double h = height * grow;
			if (t % 2 == 0) {
				Fx.spiral(level, fxId, c, radius, h, 0xD8E8F8, 6);
			}
			// L'entonnoir : des filets de vent qui tournent de plus en plus vite et s'évasent en montant.
			for (int k = 0; k < 3; k++) {
				for (double y = 0; y < h; y += 0.6) {
					double f = y / height;
					double r = 0.5 + radius * 0.9 * Math.pow(f, 1.3);
					double a = t * 0.55 + y * 0.6 + k * Mth.TWO_PI / 3;
					double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
					double vx = -Math.sin(a) * 0.35, vz = Math.cos(a) * 0.35;
					level.sendParticles(random.nextInt(3) == 0 ? MkParticles.glow(0xDDE6EE, 0.16f, 10)
							: MkParticles.smoke(f < 0.25 ? 0xB8A890 : 0xE8ECF0, (float) (0.6 + f * 1.2), 18), true, true, x, c.y + y, z, 0, vx,
							0.12, vz, 1);
				}
			}
			// À la base, la poussière soulevée tourbillonne.
			for (int i = 0; i < 6; i++) {
				double a = random.nextDouble() * Mth.TWO_PI;
				double r = radius * (0.4 + random.nextDouble() * 0.6);
				level.sendParticles(MkParticles.smoke(0x9A8466, 1.2f, 24), true, true, c.x + Math.cos(a) * r, c.y + 0.2, c.z + Math.sin(a) * r,
						0, -Math.sin(a), 0.15, Math.cos(a), 0.3);
			}
			if (t % 2 == 0) {
				// Les débris : arrachés à la base, ils montent en spirale et sont recrachés au sommet.
				if (debris.size() < count && BlockFx.hasRoom(1)) {
					BlockPos under = BlockFx.surface(level, c.x + (random.nextDouble() - 0.5) * radius, c.z + (random.nextDouble() - 0.5) * radius);
					BlockState piece = under != null ? level.getBlockState(under) : Blocks.DIRT.defaultBlockState();
					float size = 0.25f + random.nextFloat() * 0.35f;
					Display.BlockDisplay d = BlockFx.block(level, c, piece, BlockFx.centered(new Vector3f(), new Quaternionf(), size),
							Integer.MAX_VALUE, false);
					d.setPosRotInterpolationDuration(2);
					debris.add(new Debris(d, new double[] {random.nextDouble() * Mth.TWO_PI, 0, size}));
				}
				for (Debris piece : debris) {
					double[] st = piece.state();
					st[1] += 0.25 + random.nextDouble() * 0.1;
					if (st[1] > h) {
						// Recraché au sommet, il repart d'en bas.
						st[1] = 0;
					}
					double f = st[1] / height;
					st[0] += 0.55 - f * 0.2;
					double r = 0.4 + radius * 0.85 * Math.pow(f, 1.3);
					piece.display().setPos(c.x + Math.cos(st[0]) * r, c.y + st[1], c.z + Math.sin(st[0]) * r);
					if (t % 6 == 0) {
						BlockFx.animate(piece.display(), BlockFx.centered(new Vector3f(),
								new Quaternionf().rotateXYZ((float) st[0], (float) st[1], (float) st[0] * 0.5f), (float) st[2]), 6);
					}
				}
			}
			if (t % 8 == 0) {
				level.playSound(null, c.x, c.y, c.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 3f, 0.4f);
				level.playSound(null, c.x, c.y + h / 2, c.z, SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 1.2f, 0.5f);
			}
			if (t % 10 == 0) {
				SpellVisuals.shake(level, c, radius * 4, 0.08f);
			}
			// Ce qui approche est aspiré, soulevé en tournant, puis recraché au sommet.
			forEachLiving(level, player, c, radius * 1.8, h, e -> {
				Vec3 toAxis = c.subtract(e.position()).multiply(1, 0, 1);
				double dist = toAxis.length();
				double rel = (e.getY() - c.y) / h;
				Vec3 inward = dist > 0.01 ? toAxis.scale(1 / dist) : Vec3.ZERO;
				Vec3 swirl = new Vec3(-inward.z, 0, inward.x);
				Vec3 motion;
				if (rel > 0.8) {
					motion = e.getDeltaMovement().add(inward.scale(-0.6)).add(swirl.scale(0.4)).add(0, 0.2, 0);
				} else {
					double pull = dist > radius ? 0.12 : 0.05;
					motion = e.getDeltaMovement().scale(0.7).add(inward.scale(pull)).add(swirl.scale(0.35)).add(0, dist < radius ? 0.2 : 0.05, 0);
				}
				e.setDeltaMovement(motion);
				e.needsSync = true;
				if (dist < radius) {
					e.fallDistance = 0;
				}
				if (t % 10 == 0 && dist < radius * 1.2) {
					hurt(level, player, player, e, damage * 0.6f, Element.WIND);
				}
			});
		}, () -> {
			// La tornade s'essouffle : les débris retombent, le vent se disperse.
			for (Debris piece : debris) {
				Display.BlockDisplay d = piece.display();
				BlockFx.animate(d, BlockFx.centered(new Vector3f(0, -3, 0), new Quaternionf().rotateX(1.5f), 0.01f), 20);
				MagicTasks.later(22, d::discard);
			}
			Vec3 c = center[0];
			level.sendParticles(MkParticles.smoke(0xE8ECF0, 1.5f, 30), true, true, c.x, c.y + 2, c.z, 30, radius * 0.6, 2, radius * 0.6, 0.1);
			level.sendParticles(MkParticles.ring(0xE8F4FF, (float) radius * 2.5f, 14), true, true, c.x, c.y + 0.5, c.z, 1, 0, 0, 0, 0);
			level.playSound(null, c.x, c.y, c.z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.5f, 0.6f);
		});
	}

	/** Pendant l'incantation d'une tornade, un tourbillon de poussière naît déjà là où le mage regarde. */
	public static void tornadoOmen(ServerPlayer player, float progress, long tick) {
		ServerLevel level = player.level();
		Vec3 c = targetPoint(player, 40);
		double h = 1 + progress * 5;
		for (double y = 0; y < h; y += 0.5) {
			double r = 0.3 + y * 0.2 * progress;
			double a = tick * 0.6 + y * 0.9;
			level.sendParticles(MkParticles.smoke(y < 1 ? 0x9A8466 : 0xE8ECF0, 0.5f + progress * 0.5f, 12), true, true,
					c.x + Math.cos(a) * r, c.y + y, c.z + Math.sin(a) * r, 0, -Math.sin(a), 0.1, Math.cos(a), 0.25);
		}
		if (tick % 10 == 0) {
			level.playSound(null, c.x, c.y, c.z, SoundEvents.BREEZE_IDLE_AIR, SoundSource.PLAYERS, 0.5f + progress, 0.6f);
		}
	}

	// ---- Explosions -----------------------------------------------------------------------------

	/**
	 * Une explosion : autour du mage pour les petits sorts, sur la cible pour les grands. Les grands se
	 * chargent d'abord (la matière converge), puis éclatent : onde de choc, colonnes de flammes,
	 * secousse.
	 */
	private static void burst(ServerLevel level, ServerPlayer player, Element element, int power, float multiplier, Fusion fusion) {
		boolean far = SpellStats.burstAtTarget(power);
		Vec3 center = far ? targetPoint(player, 40) : player.position();
		if (fusion != null && (far || fusion != Fusion.MUD && fusion != Fusion.MAGMA)) {
			// La marque de la combinaison, mais pas de boue ni de magma sous les pieds du mage.
			fusion.ground(level, center, power, player);
		}
		double radius = SpellStats.burstRadius(power);
		float damage = SpellStats.burstDamage(power) * multiplier;
		int charge = far ? 14 : 0;
		if (element == Element.FIRE && power >= 4) {
			MagicWeather.hold(level, MagicWeather.Kind.CLEAR, 600);
		}
		if (charge > 0) {
			MagicTasks.run(charge, t -> {
				double r = radius * (1 - (double) t / charge);
				for (int i = 0; i < 24; i++) {
					double a = Mth.TWO_PI * i / 24 + t * 0.3;
					level.sendParticles(SpellVisuals.matter(element), true, true, center.x + Math.cos(a) * r, center.y + 1,
							center.z + Math.sin(a) * r, 1, 0, 0.3, 0, 0);
				}
				SpellVisuals.groundCircle(level, center.add(0, 0.1, 0), radius * 0.8, element, t * 0.2, 7, 0.5f);
			});
			level.playSound(null, center.x, center.y, center.z, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 2f, 0.6f);
		}
		MagicTasks.later(charge, () -> {
			SpellVisuals.emit(level, far ? MkParticles.flare(0xFFE6BC, 9f, 14) : MkParticles.flare(0xFFD8A0, 3.5f, 9), center.x, center.y + 1,
					center.z, far ? 2 : 3, radius * 0.2, 0);
			SpellVisuals.emit(level, SpellVisuals.matter(element), center.x, center.y + 1, center.z, 80 + power * 40, radius * 0.4,
					0.4);
			SpellVisuals.shockwave(level, center, radius * 1.4, element, 10);
			Fx.shockwave(level, center, radius * 1.8, element.color(), 20);
			// La terre se soulève en anneau, des blocs arrachés volent en gerbe.
			BlockFx.groundWave(level, center, radius * 1.7, 12, 0.55f + power * 0.1f);
			BlockFx.debris(level, center, 16 + power * 8, 0.5 + power * 0.1, element);
			if (far) {
				Terrain.crater(level, center, radius * 0.6 * multiplier, element, player);
			}
			if (far) {
				// La colonne de lumière qui s'abat du ciel au moment de l'explosion.
				BlockFx.beam(level, center.add(0, 48, 0), center.add(0, -1, 0), element, 2.2f + power * 0.6f, 14);
			}
			if (element == Element.WIND) {
				SpellVisuals.emit(level, MkParticles.ring(0xE8F4FF, 9f, 14), center.x, center.y + 1, center.z, 1, 0, 0);
				Fx.gust(level, center, radius * 2.2, 18);
			}
			if (element == Element.FIRE && power >= 3) {
				firePillars(level, center, radius, power);
			}
			level.playSound(null, center.x, center.y, center.z, element == Element.WIND ? SoundEvents.WIND_CHARGE_BURST.value()
					: SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2f + power, 0.7f);
			SpellVisuals.impact(level, center, 20 + power * 10, 0.3f + power * 0.15f, element, 0.2f + power * 0.12f);
			if (far) {
				// Les grandes explosions : une seconde onde, plus large, et un champignon qui monte au ciel.
				MagicTasks.later(6, () -> SpellVisuals.shockwave(level, center, radius * 2.4, element, 14));
				MagicTasks.run(30, t -> {
					double h = 1 + t * (0.5 + power * 0.1);
					double cap = Math.min(radius, 1 + t * 0.25);
					SpellVisuals.emit(level, MkParticles.smoke(0x2A2630, 1.6f, 40), center.x, center.y + h * 0.6, center.z, 4, 0.5, 0.02);
					SpellVisuals.emit(level, SpellVisuals.matter(element), center.x, center.y + h * 0.5, center.z, 6, 0.4, 0.05);
					for (int i = 0; i < 16; i++) {
						double a = Mth.TWO_PI * i / 16 + t * 0.1;
						level.sendParticles(t % 2 == 0 ? MkParticles.smoke(0x3A3438, 2.4f, 60) : SpellVisuals.dust(element, 2f), true,
								true, center.x + Math.cos(a) * cap, center.y + h, center.z + Math.sin(a) * cap, 1, 0.2, 0.2,
								0.2, 0.01);
					}
				});
			}
			forEachLiving(level, player, center, radius, radius, e -> {
				double d = e.position().distanceTo(center);
				float falloff = (float) Math.max(0.3, 1 - d / radius);
				hurt(level, player, player, e, damage * falloff, element, fusion);
				Vec3 away = e.position().subtract(center).normalize().scale((element == Element.WIND ? 2.2 : 1.1) * falloff);
				e.setDeltaMovement(e.getDeltaMovement().add(away.x, 0.4 + away.y * 0.5, away.z));
				e.needsSync = true;
			});
		});
	}

	/** Des colonnes de feu qui jaillissent en cercle puis montent au ciel. */
	private static void firePillars(ServerLevel level, Vec3 center, double radius, int power) {
		int pillars = 6 + power * 2;
		long[] ids = new long[pillars];
		for (int k = 0; k < pillars; k++) {
			ids[k] = Fx.newId();
		}
		MagicTasks.run(30, t -> {
			if (t % 2 == 0) {
				for (int k = 0; k < pillars; k++) {
					double a = Mth.TWO_PI * k / pillars + t * 0.02;
					Vec3 foot = center.add(Math.cos(a) * radius * 0.8, 0, Math.sin(a) * radius * 0.8);
					Fx.cone(level, ids[k], foot, new Vec3(0, 1, 0), Math.min(t + 2, 14) * 0.8, 0.05, 0xFF8030, 5);
				}
			}
			for (int k = 0; k < pillars; k++) {
				double a = Mth.TWO_PI * k / pillars + t * 0.02;
				double x = center.x + Math.cos(a) * radius * 0.8, z = center.z + Math.sin(a) * radius * 0.8;
				for (int y = 0; y < Math.min(t, 12); y++) {
					level.sendParticles(y % 3 == 0 ? MkParticles.ember(0xFF5A10, 0.42f, 24) : MkParticles.ember(0xFF7A1A, 0.28f, 16), true, true, x, center.y + y * 0.7, z,
							1, 0.15, 0.1, 0.15, 0.02);
				}
			}
			if (t % 5 == 0) {
				level.sendParticles(MkParticles.smoke(0x2A2630, 1.6f, 40), true, true, center.x, center.y + 8, center.z, 10, radius * 0.5, 1,
						radius * 0.5, 0.02);
			}
		});
	}

	// ---- Bourbier --------------------------------------------------------------------------------

	/**
	 * Le Bourbier, comme dans le roman : le sol fond en une boue sans fond qui s'étend depuis le point
	 * visé. Ce qui s'y trouve s'enfonce jusqu'à la taille, n'avance plus qu'à peine et ne peut plus
	 * sauter ; la surface bouillonne. À la fin du sort, la boue sèche et relâche ses prisonniers.
	 */
	private static void mire(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		Vec3 center = targetPoint(player, 32);
		int radius = 3 + power;
		int duration = 200 + power * 50;
		BlockPos origin = BlockPos.containing(center);
		RandomSource random = level.getRandom();
		List<BlockPos> surface = new ArrayList<>();
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				// Un bord irrégulier, comme une flaque qui s'étale.
				if (d > radius + random.nextDouble() * 1.2 - 0.6) {
					continue;
				}
				for (int dy = 2; dy >= -3; dy--) {
					BlockPos pos = origin.offset(dx, dy, dz);
					BlockState state = level.getBlockState(pos);
					if (level.getBlockState(pos.above()).canBeReplaced() && (softGround(state) || naturalStone(state))) {
						surface.add(pos);
						int delay = (int) (d * 2.2 + random.nextInt(3));
						MagicTasks.later(delay, () -> liquefy(level, pos, duration - delay));
						break;
					}
				}
			}
		}
		// Le sort frappe le sol : une onde, puis la boue qui gicle au centre.
		BlockFx.groundWave(level, center, radius + 1, 10, 0.3f);
		level.sendParticles(MkParticles.splash(QuagmireBlock.MUD_COLOR, 0.3f, 24), true, true, center.x, center.y + 0.3,
				center.z, 30, 0.6, 0.1, 0.6, 0.35);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 2.5f, 0.45f);
		level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 1.5f, 0.5f);
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, duration);
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t >= duration - 20 && t % 10 == 0) {
				// Le mage maintient le sort : la boue ne sèche pas.
				for (BlockPos pos : surface) {
					TemporaryBlocks.expireIn(level, pos, 40);
					TemporaryBlocks.expireIn(level, pos.below(), 40);
				}
			}
			if (t % 4 == 0) {
				// Ce qui s'enlise est aspiré vers le fond et englué : les monstres aussi luttent en vain.
				forEachLiving(level, player, center, radius + 0.5, 3, e -> {
					if (level.getBlockState(BlockPos.containing(e.position())).is(MkBlocks.QUAGMIRE)
							|| level.getBlockState(BlockPos.containing(e.position()).below()).is(MkBlocks.QUAGMIRE)) {
						e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 3 + power / 2, false, false));
						e.setDeltaMovement(e.getDeltaMovement().multiply(0.5, 1, 0.5).add(0, -0.03, 0));
						e.needsSync = true;
						if (random.nextFloat() < 0.4f) {
							level.sendParticles(MkParticles.splash(QuagmireBlock.MUD_COLOR, 0.2f, 18), true, true, e.getX(),
									Math.floor(e.getY()) + 0.95, e.getZ(), 3, e.getBbWidth() * 0.6, 0.05, e.getBbWidth() * 0.6, 0.15);
						}
					}
				});
			}
		}, () -> {
			// La boue sèche : on relâche ce qu'elle tenait, sinon il resterait pris dans la terre.
			forEachLiving(level, null, center, radius + 1.5, 4, e -> {
				BlockPos feet = BlockPos.containing(e.position());
				if (level.getBlockState(feet).is(MkBlocks.QUAGMIRE)) {
					e.teleportTo(e.getX(), feet.getY() + 1.0, e.getZ());
				}
			});
			for (BlockPos pos : surface) {
				TemporaryBlocks.expireIn(level, pos, 3);
				TemporaryBlocks.expireIn(level, pos.below(), 3);
				if (random.nextFloat() < 0.35f) {
					level.sendParticles(MkParticles.smoke(0x9A8466, 0.7f, 30), true, true, pos.getX() + 0.5, pos.getY() + 1.1,
							pos.getZ() + 0.5, 1, 0.3, 0.05, 0.3, 0.01);
				}
			}
			level.playSound(null, center.x, center.y, center.z, SoundEvents.MUD_BREAK, SoundSource.PLAYERS, 1.5f, 1.2f);
		});
	}

	/** Un bloc de sol fond en boue : il s'enfonce dans la boue qui le remplace, qui gicle. */
	private static void liquefy(ServerLevel level, BlockPos pos, int ticks) {
		BlockState original = level.getBlockState(pos);
		if (!TemporaryBlocks.place(level, pos, MkBlocks.QUAGMIRE.defaultBlockState(), ticks, false)) {
			return;
		}
		// La couche du dessous devient une boue ferme : on s'enfonce jusqu'à la taille, pas plus.
		BlockState below = level.getBlockState(pos.below());
		if (softGround(below) || naturalStone(below)) {
			TemporaryBlocks.place(level, pos.below(), Blocks.MUD.defaultBlockState(), ticks, false);
		}
		RandomSource random = level.getRandom();
		if (BlockFx.hasRoom(1)) {
			// Le bloc d'origine s'affaisse et disparaît dans la boue.
			Display.BlockDisplay sinking = BlockFx.block(level, Vec3.atCenterOf(pos), original,
					BlockFx.centered(new Vector3f(), new Quaternionf(), 1.002f), 16, false);
			BlockFx.animateLater(sinking, BlockFx.centered(new Vector3f(0, -0.8f, 0),
					new Quaternionf().rotateXYZ((random.nextFloat() - 0.5f) * 0.4f, 0, (random.nextFloat() - 0.5f) * 0.4f),
					0.96f), 14, 1);
		}
		level.sendParticles(MkParticles.splash(QuagmireBlock.MUD_COLOR, 0.2f, 20), true, true, pos.getX() + 0.5,
				pos.getY() + 0.95, pos.getZ() + 0.5, 3, 0.3, 0.05, 0.3, 0.12);
		if (random.nextFloat() < 0.4f) {
			level.sendParticles(MkParticles.ripple(QuagmireBlock.MUD_COLOR, 1.2f, 22), true, true, pos.getX() + 0.5,
					pos.getY() + 0.91, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
		}
		if (random.nextFloat() < 0.2f) {
			level.playSound(null, pos, SoundEvents.MUD_PLACE, SoundSource.BLOCKS, 0.7f, 0.6f + random.nextFloat() * 0.3f);
		}
	}

	/** Du sol naturel, terre ou roche, que la magie peut changer un temps. */
	static boolean naturalGround(BlockState state) {
		return softGround(state) || naturalStone(state);
	}

	private static boolean naturalStone(BlockState state) {
		return state.is(BlockTags.BASE_STONE_OVERWORLD);
	}

	private static boolean softGround(BlockState state) {
		return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)
				|| state.is(Blocks.CLAY) || state.is(Blocks.SNOW_BLOCK);
	}

	// ---- Orage (Cumulonimbus) ----------------------------------------------------------------------

	/**
	 * Le sort saint de l'eau. Un nuage noir se forme au-dessus de la cible, grandit, puis lâche la pluie
	 * et la foudre pendant dix secondes. La foudre cherche les créatures hostiles sous le nuage.
	 */
	private static void storm(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		Vec3 center = targetPoint(player, 64);
		double radius = 8 + power * 2;
		double cloud = center.y + 16;
		int gather = 50;
		int duration = gather + 200 + power * 20;
		level.playSound(null, center.x, cloud, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 6f, 0.5f);
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, duration);
		List<Puff> mass = cloudMass(level, center, cloud, radius, power, gather);
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t % 40 == 0 && t >= gather) {
				// Le nuage roule sur lui-même, lentement.
				drift(level, mass, t);
			}
			if (t % 20 == 0) {
				MagicWeather.hold(level, t < gather ? MagicWeather.Kind.RAIN : MagicWeather.Kind.THUNDER, 60);
			}
			double r = t < gather ? radius * (t + 1) / gather : radius;
			// Le nuage : un disque épais de fumée et de nuées qui tourne lentement.
			int puffs = (int) (r * 6);
			for (int i = 0; i < puffs; i++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double d = Math.sqrt(level.getRandom().nextDouble()) * r;
				level.sendParticles(i % 3 == 0 ? MkParticles.smoke(0xF0F0F5, 0.9f, 30) : MkParticles.smoke(0x2A2630, 1.6f, 40), true, true,
						center.x + Math.cos(a + t * 0.01) * d, cloud + level.getRandom().nextGaussian() * 0.8,
						center.z + Math.sin(a + t * 0.01) * d, 1, 0, 0, 0, 0.01);
			}
			if (t < gather) {
				if (t % 4 == 0) {
					SpellVisuals.groundCircle(level, new Vec3(center.x, cloud - 1, center.z), r, Element.WATER, -t * 0.05, 9, 0.5f);
				}
				return;
			}
			// La pluie battante.
			for (int i = 0; i < r * 4; i++) {
				double a = level.getRandom().nextDouble() * Mth.TWO_PI;
				double d = Math.sqrt(level.getRandom().nextDouble()) * r;
				level.sendParticles(MkParticles.glow(0x6FB8FF, 0.16f, 30, 0.05f), true, true, center.x + Math.cos(a) * d, cloud - 1,
						center.z + Math.sin(a) * d, 1, 0, 0, 0, 0);
			}
			if ((t - gather) % Math.max(6, 16 - power * 2) == 0) {
				strike(level, player, center, radius, (4 + power * 2) * multiplier);
				flash(level, mass);
			} else if (level.getRandom().nextInt(25) == 0) {
				// Des éclairs qui restent dans le nuage : il s'illumine de l'intérieur, et le tonnerre roule.
				flash(level, mass);
				level.playSound(null, center.x, cloud, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 3f, 0.4f);
			}
			if (t % 10 == 0) {
				// La pluie éteint les feux sous le nuage.
				BlockPos c = BlockPos.containing(center);
				for (int k = 0; k < 20; k++) {
					BlockPos column = c.offset((int) ((level.getRandom().nextDouble() * 2 - 1) * radius), 0,
							(int) ((level.getRandom().nextDouble() * 2 - 1) * radius));
					BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, column);
					if (level.getBlockState(top).is(BlockTags.FIRE)) {
						level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
					}
				}
			}
		}, () -> {
			// Le nuage se défait : ses nuées s'étirent et se dissipent.
			for (Puff puff : mass) {
				Display.BlockDisplay d = puff.display();
				Vector3f at = new Vector3f((level.getRandom().nextFloat() - 0.5f) * 6, 2 + level.getRandom().nextFloat() * 3,
						(level.getRandom().nextFloat() - 0.5f) * 6);
				BlockFx.animate(d, BlockFx.centered(at, new Quaternionf(), 0.01f), 40);
				MagicTasks.later(42, d::discard);
			}
		});
	}

	/**
	 * Le Cumulonimbus lui-même : une masse de nuées sombres, faite de dizaines de volutes qui se
	 * rassemblent au-dessus de la cible et grossissent ; le dessous est presque noir.
	 */
	/** Une volute du nuage, et où elle se trouve. */
	private record Puff(Display.BlockDisplay display, Vector3f offset, Quaternionf rotation, Vector3f scale) {
	}

	private static List<Puff> cloudMass(ServerLevel level, Vec3 center, double cloud, double radius, int power,
			int gather) {
		List<Puff> puffs = new ArrayList<>();
		int count = 30 + power * 8;
		for (int i = 0; i < count && BlockFx.hasRoom(1); i++) {
			double a = level.getRandom().nextDouble() * Mth.TWO_PI;
			double d = Math.sqrt(level.getRandom().nextDouble()) * radius;
			double edge = d / radius;
			// Le cœur du nuage est plus haut, plus épais ; les bords s'effilochent.
			double y = cloud + (level.getRandom().nextDouble() - 0.3) * 3 * (1.2 - edge);
			boolean below = y < cloud;
			BlockState state = (below ? Blocks.WOOL.black() : level.getRandom().nextFloat() < 0.6f ? Blocks.WOOL.gray()
					: Blocks.WOOL.lightGray()).defaultBlockState();
			float size = (float) ((2.5 + level.getRandom().nextDouble() * 3) * (1.3 - edge * 0.6));
			Vec3 pos = new Vec3(center.x + Math.cos(a) * d, y, center.z + Math.sin(a) * d);
			Display.BlockDisplay puff = BlockFx.block(level, new Vec3(center.x, cloud, center.z), state,
					BlockFx.centered(new Vector3f(), new Quaternionf(), 0.01f), Integer.MAX_VALUE, false);
			puff.setViewRange(8f);
			Vector3f offset = pos.subtract(center.x, cloud, center.z).toVector3f();
			Quaternionf rot = new Quaternionf().rotateY((float) (level.getRandom().nextDouble() * Mth.TWO_PI));
			puff.setTransformation(BlockFx.centered(offset.mul(0.1f, 1, 0.1f, new Vector3f()), rot, 0.01f));
			BlockFx.animateLater(puff, BlockFx.centered(offset, rot, new Vector3f(size, size * 0.6f, size)),
					gather - (int) (edge * gather * 0.5), 1 + (int) (edge * gather * 0.5));
			puffs.add(new Puff(puff, offset, rot, new Vector3f(size, size * 0.6f, size)));
		}
		return puffs;
	}

	/** Les nuées bougent un peu, comme un nuage qui roule. */
	private static void drift(ServerLevel level, List<Puff> puffs, int t) {
		for (Puff puff : puffs) {
			if (level.getRandom().nextInt(3) != 0) {
				continue;
			}
			puff.offset().add((level.getRandom().nextFloat() - 0.5f) * 0.8f, (level.getRandom().nextFloat() - 0.5f) * 0.3f,
					(level.getRandom().nextFloat() - 0.5f) * 0.8f);
			puff.rotation().rotateY(0.1f);
			BlockFx.animate(puff.display(), BlockFx.centered(puff.offset(), puff.rotation(), puff.scale()), 40);
		}
	}

	/** Un éclair illumine le nuage de l'intérieur, un court instant. */
	private static void flash(ServerLevel level, List<Puff> puffs) {
		if (puffs.isEmpty()) {
			return;
		}
		// Les volutes proches de l'éclair s'allument : on voit sa forme à travers le nuage.
		Vector3f hub = puffs.get(level.getRandom().nextInt(puffs.size())).offset();
		List<Display.BlockDisplay> lit = new ArrayList<>();
		for (Puff puff : puffs) {
			if (puff.offset().distanceSquared(hub) < 30 || level.getRandom().nextInt(6) == 0) {
				puff.display().setBrightnessOverride(net.minecraft.util.Brightness.FULL_BRIGHT);
				lit.add(puff.display());
			}
		}
		MagicTasks.later(3, () -> lit.forEach(d -> d.setBrightnessOverride(null)));
	}

	private static void strike(ServerLevel level, ServerPlayer owner, Vec3 center, double radius, float damage) {
		List<LivingEntity> targets = new ArrayList<>();
		forEachLiving(level, owner, center, radius, 12, e -> {
			if (e instanceof net.minecraft.world.entity.monster.Enemy) {
				targets.add(e);
			}
		});
		Vec3 at;
		if (!targets.isEmpty()) {
			LivingEntity target = targets.get(level.getRandom().nextInt(targets.size()));
			at = target.position();
			hurt(level, owner, owner, target, damage, Element.WATER);
		} else {
			double a = level.getRandom().nextDouble() * Mth.TWO_PI;
			double d = Math.sqrt(level.getRandom().nextDouble()) * radius;
			BlockPos ground = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
					BlockPos.containing(center.x + Math.cos(a) * d, center.y, center.z + Math.sin(a) * d));
			at = Vec3.atBottomCenterOf(ground);
		}
		lightning(level, owner, at, true);
		BlockFx.beam(level, at.add(0, 32, 0), at, Element.WATER, 0.55f, 6);
		Fx.shockwave(level, at, 5, 0xA8D8FF, 10);
		Fx.bolt(level, at, 30, 0.25, 0x8FC8FF, 8);
		BlockFx.debris(level, at, 5, 0.35, Element.EARTH);
		SpellVisuals.impact(level, at, 24, 0.35f, Element.WATER, 0.25f);
	}

	private static void lightning(ServerLevel level, ServerPlayer owner, Vec3 at, boolean visualOnly) {
		LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt != null) {
			bolt.setPos(at);
			bolt.setCause(owner);
			bolt.setVisualOnly(visualOnly);
			level.addFreshEntity(bolt);
		}
		level.sendParticles(MkParticles.spark(0xA8D8FF, 0.28f, 8), true, true, at.x, at.y + 0.5, at.z, 40, 1, 0.5, 1, 0.5);
	}

	// ---- Foudre (Lightning) ----------------------------------------------------------------------

	/** Un cercle s'ouvre dans le ciel au-dessus de la cible ; trois éclairs tombent coup sur coup. */
	private static void bolt(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		HitResult hit = target(player, 64);
		Entity targetEntity = hit instanceof EntityHitResult e ? e.getEntity() : null;
		Vec3 at = hit.getLocation();
		int charge = 16;
		MagicTasks.run(charge, t -> {
			Vec3 now = targetEntity != null && targetEntity.isAlive() ? targetEntity.position() : at;
			SpellVisuals.groundCircle(level, now.add(0, 12, 0), 2 + t * 0.25, Element.WATER, t * 0.3, 7, 0.6f);
			level.sendParticles(MkParticles.spark(0xA8D8FF, 0.28f, 8), true, true, now.x, now.y + 6, now.z, 10, 0.3, 5, 0.3, 0.1);
		});
		for (int k = 0; k < 3; k++) {
			int strikeIndex = k;
			MagicTasks.later(charge + k * 5, () -> {
				Vec3 now = targetEntity != null && targetEntity.isAlive() ? targetEntity.position() : at;
				lightning(level, player, now, strikeIndex > 0);
				BlockFx.beam(level, now.add(0, 14, 0), now, Element.WATER, strikeIndex == 0 ? 1.3f : 0.7f, 8);
				Fx.bolt(level, now, 40, strikeIndex == 0 ? 0.35 : 0.2, 0x8FC8FF, 10);
				Fx.shockwave(level, now, strikeIndex == 0 ? 7 + power : 3, 0xA8D8FF, 12);
				if (strikeIndex == 0) {
					BlockFx.debris(level, now, 10 + power * 2, 0.45, Element.EARTH);
					BlockFx.groundWave(level, now, 4 + power, 8, 0.5f);
				}
				forEachLiving(level, player, now, 2.5, 3, e -> hurt(level, player, player, e,
						(6 + power * 2) * multiplier / (strikeIndex + 1), Element.WATER));
				SpellVisuals.impact(level, now, 32, 0.5f, Element.WATER, strikeIndex == 0 ? 0.45f : 0.2f);
			});
		}
	}

	// ---- Soins, barrières, purification --------------------------------------------------------------

	private static void heal(ServerLevel level, ServerPlayer player, int power, float multiplier) {
		List<LivingEntity> targets = new ArrayList<>();
		if (power >= 4) {
			// La guérison sainte soigne tout le monde autour du mage, sauf les créatures hostiles.
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8))) {
				if (!(e instanceof net.minecraft.world.entity.monster.Enemy)) {
					targets.add(e);
				}
			}
			pillarOfLight(level, player.position(), 8);
		} else {
			targets.add(lookedAtLiving(player, 8));
		}
		float amount = SpellStats.healAmount(power) * multiplier;
		for (LivingEntity target : targets) {
			target.heal(amount);
			if (power >= 2) {
				target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, SpellStats.healRegenSeconds(power) * 20, power - 2));
			}
			if (power >= 4) {
				removeHarmful(target);
			}
			helix(level, target, Element.HEALING, 20);
			Fx.helix(level, target, Element.HEALING.color(), 30);
		}
		// Tant qu'on maintient le sort, la lumière continue de couler dans les blessés.
		int base = 40;
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, base);
		MagicTasks.sustain(base, channel::held, t -> {
			if (t >= base && t % 10 == 0) {
				for (LivingEntity target : targets) {
					if (target.isAlive() && target.distanceToSqr(player) < 16 * 16) {
						target.heal(amount / 4);
						helix(level, target, Element.HEALING, 10);
						Fx.helix(level, target, Element.HEALING.color(), 20);
					}
				}
			}
		}, () -> {
		});
	}

	private static void shield(ServerLevel level, ServerPlayer player, int power) {
		int duration = SpellStats.shieldTicks(power);
		player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, SpellStats.shieldAmplifier(power)));
		if (power >= 2) {
			player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, duration, power - 2));
		}
		// Tant qu'on la maintient, la barrière tient au-delà de sa durée.
		Casting.Channel channel = Casting.channel(player);
		channel.base(player, duration);
		long domeId = Fx.newId();
		MagicTasks.sustain(duration, channel::held, t -> {
			if (t % 20 == 0) {
				Fx.dome(level, domeId, player, 1.6 + power * 0.25, Element.BARRIER.color(), 40);
			}
			if (t >= duration - 20 && t % 20 == 0) {
				player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 40, power * 2 - 1));
				if (power >= 2) {
					player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 40, power - 2));
				}
			}
		}, () -> {
		});
		// Une sphère de lumière se referme autour du mage.
		MagicTasks.run(20, t -> {
			double r = 1.8 - t * 0.03;
			int n = 40;
			for (int i = 0; i < n; i++) {
				double phi = Math.acos(1 - 2.0 * (i + 0.5) / n);
				double theta = Mth.PI * (1 + Math.sqrt(5)) * i + t * 0.2;
				level.sendParticles(i % 2 == 0 ? MkParticles.spark(0xFFFFFF, 0.22f, 20) : SpellVisuals.dust(Element.BARRIER, 1f), true, true,
						player.getX() + Math.cos(theta) * Math.sin(phi) * r, player.getY() + 1 + Math.cos(phi) * r,
						player.getZ() + Math.sin(theta) * Math.sin(phi) * r, 1, 0, 0, 0, 0);
			}
		});
	}

	/**
	 * La magie de perturbation : le mage brouille le mana autour de lui. Les projectiles des autres se
	 * dispersent en étincelles, et les mages proches perdent le sort qu'ils formaient.
	 */
	private static void disturb(ServerLevel level, ServerPlayer player) {
		AABB zone = player.getBoundingBox().inflate(12);
		int undone = 0;
		for (com.ajustor.mushoku.entity.SpellProjectile shot : level.getEntitiesOfClass(com.ajustor.mushoku.entity.SpellProjectile.class, zone,
				p -> p.getOwner() != player)) {
			level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, shot.getX(), shot.getY(), shot.getZ(), 10, 0.2, 0.2, 0.2, 0.1);
			shot.discard();
			undone++;
		}
		for (ServerPlayer other : level.getEntitiesOfClass(ServerPlayer.class, zone, p -> p != player)) {
			if (Casting.interrupt(other)) {
				undone++;
			}
		}
		for (com.ajustor.mushoku.character.CharacterEntity c : level.getEntitiesOfClass(com.ajustor.mushoku.character.CharacterEntity.class,
				zone, c -> c.getTarget() == player)) {
			c.startCasting(40);
		}
		Fx.shockwave(level, player.position().add(0, 1, 0), 12, 0xC8D8FF, 14);
		level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.2f, 0.6f);
		if (undone > 0) {
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cast.mushoku.disturbed", undone));
		}
	}

	private static void cleanse(ServerLevel level, ServerPlayer player, int power) {
		LivingEntity target = lookedAtLiving(player, 8);
		removeHarmful(target);
		if (power >= 2) {
			target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0));
		}
		helix(level, target, Element.DETOX, 16);
	}

	private static void removeHarmful(LivingEntity target) {
		List<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>> harmful = new ArrayList<>();
		for (MobEffectInstance effect : target.getActiveEffects()) {
			if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
				harmful.add(effect.getEffect());
			}
		}
		harmful.forEach(target::removeEffect);
		target.setTicksFrozen(0);
		target.clearFire();
	}

	/** Une double hélice de lumière qui monte le long de la créature. */
	private static void helix(ServerLevel level, LivingEntity target, Element element, int ticks) {
		MagicTasks.run(ticks, t -> {
			for (int k = 0; k < 2; k++) {
				double a = t * 0.6 + k * Mth.PI;
				double y = target.getY() + (double) t / ticks * target.getBbHeight() * 1.3;
				level.sendParticles(SpellVisuals.matter(element), true, true, target.getX() + Math.cos(a) * 0.8, y,
						target.getZ() + Math.sin(a) * 0.8, 1, 0, 0, 0, 0);
				level.sendParticles(SpellVisuals.dust(element, 1f), true, true, target.getX() + Math.cos(a) * 0.8, y,
						target.getZ() + Math.sin(a) * 0.8, 1, 0, 0, 0, 0);
			}
		});
		level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
				SoundSource.PLAYERS, 1f, 1.2f);
	}

	/** Une colonne de lumière qui descend du ciel sur le mage. */
	private static void pillarOfLight(ServerLevel level, Vec3 at, double radius) {
		BlockFx.beam(level, at.add(0, -0.5, 0), at.add(0, 40, 0), Element.HEALING, (float) radius * 1.1f, 34);
		MagicTasks.run(40, t -> {
			for (int i = 0; i < 12; i++) {
				double a = Mth.TWO_PI * i / 12 + t * 0.1;
				level.sendParticles(MkParticles.spark(0xFFFFFF, 0.22f, 20), true, true, at.x + Math.cos(a) * 1.5, at.y + 20 - t * 0.5,
						at.z + Math.sin(a) * 1.5, 1, 0, 0, 0, 0);
			}
			SpellVisuals.groundCircle(level, at.add(0, 0.1, 0), radius, Element.HEALING, t * 0.05, 9, 0.4f);
		});
		level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2f, 1.4f);
	}

	// ---- Outils -------------------------------------------------------------------------------------

	/** Ce que regarde le mage : une créature, sinon un bloc, sinon le point au bout de la portée. */
	public static HitResult target(ServerPlayer player, double range) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(range));
		BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, player));
		Vec3 reach = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, reach,
				player.getBoundingBox().expandTowards(reach.subtract(eye)).inflate(1),
				e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator(), eye.distanceToSqr(reach));
		return entity != null ? entity : block;
	}

	/** Le point au sol que vise le mage. */
	public static Vec3 targetPoint(ServerPlayer player, double range) {
		HitResult hit = target(player, range);
		Vec3 at = hit instanceof EntityHitResult e ? e.getEntity().position() : hit.getLocation();
		BlockPos ground = BlockPos.containing(at);
		// On descend jusqu'au sol, au plus de 12 blocs.
		for (int i = 0; i < 12 && player.level().getBlockState(ground.below()).canBeReplaced(); i++) {
			ground = ground.below();
		}
		return new Vec3(at.x, ground.getY(), at.z);
	}

	private static LivingEntity lookedAtLiving(ServerPlayer player, double range) {
		HitResult hit = target(player, range);
		return hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity living ? living : player;
	}

	/** Chaque créature vivante de la zone, sauf le mage et ses alliés. */
	private static void forEachLiving(ServerLevel level, ServerPlayer owner, Vec3 center, double radius, double height,
			Consumer<LivingEntity> action) {
		AABB box = new AABB(center.x - radius, center.y - 2, center.z - radius, center.x + radius, center.y + height,
				center.z + radius);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
			if (e != owner && e.isAlive() && (owner == null || !e.isAlliedTo(owner))
					&& e.position().multiply(1, 0, 1).distanceTo(center.multiply(1, 0, 1)) <= radius) {
				action.accept(e);
			}
		}
	}

	/** Blesse avec de la magie ; le feu enflamme, l'eau éteint, le vent repousse. */
	/** Un coup d'un sort combiné : celui de l'école principale, puis l'effet de la combinaison. */
	private static void hurt(ServerLevel level, Entity direct, Entity owner, Entity target, float damage, Element element,
			Fusion fusion) {
		hurt(level, direct, owner, target, damage, element);
		if (fusion != null && target != owner && target instanceof LivingEntity living && living.isAlive()) {
			fusion.hit(level, direct, owner, living, damage);
		}
	}

	private static void hurt(ServerLevel level, Entity direct, Entity owner, Entity target, float damage, Element element) {
		if (target == owner) {
			return;
		}
		target.hurtServer(level, level.damageSources().indirectMagic(direct, owner), damage);
		switch (element) {
			case FIRE -> target.igniteForSeconds(4);
			case WATER -> target.clearFire();
			case WIND -> {
				Vec3 away = target.position().subtract(direct.position()).normalize().scale(0.8);
				target.setDeltaMovement(target.getDeltaMovement().add(away.x, 0.3, away.z));
				target.needsSync = true;
			}
			default -> {
			}
		}
	}
}
