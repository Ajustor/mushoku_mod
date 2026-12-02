package com.ajustor.mushoku.entity;

import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.SpellEffects;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.magic.SpellVisuals;
import com.ajustor.mushoku.registry.MkEntities;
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
	/** Un projectile qui n'a rien touché se dissipe au bout de ce temps. */
	private static final int LIFETIME = 100;

	private float damage;
	private int pierced;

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
	}

	public Element element() {
		return Element.values()[Mth.clamp(entityData.get(ELEMENT), 0, Element.values().length - 1)];
	}

	public SpellForm form() {
		return SpellForm.values()[Mth.clamp(entityData.get(FORM), 0, SpellForm.values().length - 1)];
	}

	public float power() {
		return entityData.get(POWER);
	}

	@Override
	protected double getDefaultGravity() {
		// La pierre retombe un peu ; le reste file droit.
		return element() == Element.EARTH && form() == SpellForm.BALL ? 0.01 : 0;
	}

	@Override
	protected float getAirDrag() {
		return 1.0f;
	}

	@Override
	public void tick() {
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
		if (form() == SpellForm.LANCE) {
			// La lance laisse un sillage d'air déchiré.
			level().addParticle(MkParticles.spark(0xFFFFFF, 0.16f, 8), getX(), getY(), getZ(), 0, 0, 0);
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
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
			boolean pierce = hit.getType() == HitResult.Type.ENTITY && form() == SpellForm.LANCE && power() >= 2
					&& pierced++ < 1;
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
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(ELEMENT, input.getIntOr("element", 0));
		entityData.set(FORM, input.getIntOr("form", 0));
		entityData.set(POWER, input.getFloatOr("power", 1f));
		damage = input.getFloatOr("damage", 4f);
	}
}
