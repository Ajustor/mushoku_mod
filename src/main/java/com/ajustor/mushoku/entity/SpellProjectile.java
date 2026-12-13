package com.ajustor.mushoku.entity;

import com.ajustor.mushoku.magic.Fusion;

import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.SpellEffects;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.magic.SpellVisuals;
import com.ajustor.mushoku.registry.MkEntities;
import com.ajustor.mushoku.world.Terrain;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Une boule ou une lance de magie en vol. Elle n'a pas de modèle : elle est faite de particules,
 * qui disent son école (flammes, eau, pierre, vent) et grossissent avec sa puissance.
 */
public class SpellProjectile extends ThrowableProjectile {
	private static final EntityDataAccessor<Integer> ELEMENT = SynchedEntityData.defineId(SpellProjectile.class,
			EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> FORM = SynchedEntityData.defineId(SpellProjectile.class,
			EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(SpellProjectile.class,
			EntityDataSerializers.FLOAT);
	/** La combinaison qu'il porte (ordinal de {@link Fusion}), ou -1. */
	private static final EntityDataAccessor<Integer> FUSION = SynchedEntityData.defineId(SpellProjectile.class,
			EntityDataSerializers.INT);
	/** Un projectile qui n'a rien touché se dissipe au bout de ce temps. */
	private static final int LIFETIME = 100;

	private float damage;
	private int pierced;
	/** Ce qu'un obus perceur peut encore creuser (en blocs), et la largeur de son tunnel. */
	private float drill;
	private float drillRadius;
	/** Un perceur ne frappe chaque créature qu'une fois. */
	private final java.util.Set<java.util.UUID> struck = new java.util.HashSet<>();

	public SpellProjectile(EntityType<? extends SpellProjectile> type, Level level) {
		super(type, level);
	}

	public SpellProjectile(Level level, LivingEntity owner, Element element, SpellForm form, float power, float damage) {
		this(MkEntities.SPELL_PROJECTILE, level);
		setOwner(owner);
		setPos(owner.getX(), owner.getEyeY() - 0.15, owner.getZ());
		entityData.set(ELEMENT, element.ordinal());
		entityData.set(FORM, form.ordinal());
		entityData.set(POWER, power);
		this.damage = damage;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(ELEMENT, 0);
		builder.define(FORM, 0);
		builder.define(POWER, 1f);
		builder.define(FUSION, -1);
	}

	public Element element() {
		return Element.values()[Mth.clamp(entityData.get(ELEMENT), 0, Element.values().length - 1)];
	}

	public SpellForm form() {
		return SpellForm.values()[Mth.clamp(entityData.get(FORM), 0, SpellForm.values().length - 1)];
	}

	/** Le projectile porte une combinaison de deux écoles (rien si {@code fusion} est {@code null}). */
	public SpellProjectile fuse(Fusion fusion) {
		entityData.set(FUSION, fusion == null ? -1 : fusion.ordinal());
		return this;
	}

	public Fusion fusion() {
		int i = entityData.get(FUSION);
		return i >= 0 && i < Fusion.values().length ? Fusion.values()[i] : null;
	}

	/** Fait de ce projectile un perceur : il traverse les créatures et creuse {@code depth} blocs de roche. */
	public void drill(float depth, float radius) {
		drill = depth;
		drillRadius = radius;
	}

	public boolean drilling() {
		return drill > 0;
	}

	/** L'obus a creusé {@code depth} blocs de plus. */
	public void drilled(float depth) {
		drill -= depth;
	}

	public float damage() {
		return damage;
	}

	public float power() {
		return entityData.get(POWER);
	}

	@Override
	protected double getDefaultGravity() {
		// La pierre retombe un peu ; le reste file droit.
		if (drilling()) {
			return 0;
		}
		return element() == Element.EARTH && form() == SpellForm.BALL ? 0.01 : 0;
	}

	@Override
	protected float getAirDrag() {
		return 1.0f;
	}

	@Override
	public void tick() {
		if (drill > 0 && level() instanceof ServerLevel level) {
			// L'obus vrille dans la roche : il creuse devant lui le tunnel où il va passer.
			Vec3 motion = getDeltaMovement();
			int dug = Terrain.sweep(level, position(), position().add(motion), drillRadius, getOwner());
			if (dug > 0) {
				drill -= (float) motion.length();
				if (tickCount % 2 == 0) {
					level.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.STONE_BREAK,
							net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.5f);
				}
				level.sendParticles(MkParticles.spark(0xFFE0B0, 0.25f, 6), true, true, getX(), getY(), getZ(), 6, 0.3, 0.3, 0.3, 0.4);
				SpellVisuals.shake(level, position(), 12, 0.15f);
			}
		}
		super.tick();
		if (level().isClientSide()) {
			trail();
		} else if (tickCount > LIFETIME) {
			discard();
		}
	}

	/** La traînée : un noyau dense, et des éclats qui s'en détachent. */
	private void trail() {
		Element element = element();
		float power = power();
		Vec3 motion = getDeltaMovement();
		int count = 2 + (int) (power * 3);
		double size = 0.08 + power * 0.06;
		for (int i = 0; i < count; i++) {
			double t = random.nextDouble();
			double x = Mth.lerp(t, xo, getX()) + random.nextGaussian() * size;
			double y = Mth.lerp(t, yo, getY()) + random.nextGaussian() * size;
			double z = Mth.lerp(t, zo, getZ()) + random.nextGaussian() * size;
			level().addParticle(SpellVisuals.matter(element), x, y, z, -motion.x * 0.05, -motion.y * 0.05, -motion.z * 0.05);
			level().addParticle(MkParticles.glow(element.color(), (float) (0.3 + power * 0.12), 10),
					x, y, z, 0, 0, 0);
		}
		if (random.nextInt(3) == 0) {
			level().addParticle(SpellVisuals.accent(element), getX(), getY(), getZ(), 0, 0, 0);
		}
		Fusion fusion = fusion();
		if (fusion != null) {
			// La seconde école s'enroule autour de la première.
			for (int i = 0; i < 3; i++) {
				double a = tickCount * 0.9 + i * Mth.TWO_PI / 3;
				double r = size * 2 + 0.15;
				level().addParticle(fusion.trail(), getX() + Math.cos(a) * r, getY() + Math.sin(a) * r, getZ() + Math.sin(a) * r * 0.5,
						-motion.x * 0.05, -motion.y * 0.05, -motion.z * 0.05);
			}
		}
		if (form() == SpellForm.BALL && element == Element.WATER) {
			// La boule d'eau ruisselle en vol : des gouttes s'en détachent et tombent.
			double spread = 0.3 + Math.min(2, power * 0.08);
			for (int i = 0; i < 3; i++) {
				level().addParticle(MkParticles.splash(0x3F8FE0, 0.14f, 20), getX() + random.nextGaussian() * spread,
						getY() - spread * 0.5, getZ() + random.nextGaussian() * spread, motion.x * 0.3, -0.05, motion.z * 0.3);
			}
		}
		if (form() == SpellForm.LANCE) {
			// La lance laisse un sillage d'air déchiré.
			level().addParticle(MkParticles.spark(0xFFFFFF, 0.16f, 8), getX(), getY(), getZ(), 0, 0, 0);
		}
	}

	/** Le vent arraché par l'obus qui tourne : des filets d'air qui s'enroulent derrière lui en s'évasant. */
	private void windSpiral(Vec3 motion, float power) {
		if (motion.lengthSqr() < 1e-4) {
			return;
		}
		Vec3 dir = motion.normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(dir).normalize();
		double base = 0.25 + Math.min(2, power * 0.04);
		for (int strand = 0; strand < 4; strand++) {
			for (int s = 0; s < 5; s++) {
				double a = tickCount * 1.3 + strand * Math.PI / 2 + s * 0.7;
				double r = base * (1 + s * 0.45);
				Vec3 p = position().subtract(dir.scale(s * 0.7)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
				level().addParticle(MkParticles.glow(s < 2 ? 0xFFFFFF : 0xD8E8F0, 0.12f, 5), p.x, p.y, p.z, 0, 0, 0);
			}
		}
		if (random.nextInt(2) == 0) {
			level().addParticle(MkParticles.smoke(0xC8BFB0, 0.6f, 12), getX() - dir.x * 1.5, getY() - dir.y * 1.5,
					getZ() - dir.z * 1.5, 0, 0, 0);
		}
	}

	@Override
	protected boolean canHitEntity(net.minecraft.world.entity.Entity entity) {
		return super.canHitEntity(entity) && !struck.contains(entity.getUUID());
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		if (drilling()) {
			struck.add(hit.getEntity().getUUID());
		}
		super.onHitEntity(hit);
		if (level() instanceof ServerLevel level) {
			SpellEffects.projectileHitEntity(level, this, hit.getEntity(), damage);
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (level() instanceof ServerLevel level) {
			SpellEffects.projectileHitBlock(level, this, hit);
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!level().isClientSide()) {
			// Une lance puissante transperce une première cible.
			boolean pierce = drilling() || hit.getType() == HitResult.Type.ENTITY && form() == SpellForm.LANCE
					&& power() >= 2 && pierced++ < 1;
			if (!pierce) {
				discard();
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("element", entityData.get(ELEMENT));
		output.putInt("form", entityData.get(FORM));
		output.putFloat("power", power());
		output.putFloat("damage", damage);
		output.putInt("fusion", entityData.get(FUSION));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(ELEMENT, input.getIntOr("element", 0));
		entityData.set(FORM, input.getIntOr("form", 0));
		entityData.set(POWER, input.getFloatOr("power", 1f));
		damage = input.getFloatOr("damage", 4f);
		entityData.set(FUSION, input.getIntOr("fusion", -1));
	}
}
