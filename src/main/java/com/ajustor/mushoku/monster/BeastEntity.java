package com.ajustor.mushoku.monster;

import com.ajustor.mushoku.particle.MkParticles;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Un monstre de l'œuvre. Chaque espèce a son trait :
 * <ul>
 * <li>le coyote Pax chasse en meute : frappé, il appelle tous les siens ;</li>
 * <li>le loup acide crache de loin un jet corrosif qui empoisonne et ronge l'armure ;</li>
 * <li>la tortue de roche, frappée, rentre dans sa carapace : elle ne bouge plus et ne prend presque rien ;</li>
 * <li>l'hydre de manatite absorbe la magie ; chaque grosse blessure tranche une tête, qui repousse si l'on ne
 * cautérise pas la plaie par le feu. Quand toutes les têtes sont tombées, elle meurt.</li>
 * </ul>
 * Et les créatures de fantasy :
 * <ul>
 * <li>les gobelins vivent en bande : en frapper un, c'est avoir tout le camp sur le dos ; ils ne se battent
 * jamais entre eux. L'archer tire des flèches, le chaman lance des traits de feu (qui n'enflamment que leur
 * cible, pas le camp) et soigne les siens ; le hobgobelin pousse un cri de guerre qui les rend forts et vifs ;</li>
 * <li>le tréant est paisible tant qu'on ne le frappe pas ; ses coups enracinent, le feu lui fait double mal, et
 * il reprend des forces au soleil ;</li>
 * <li>l'ogre envoie voler ce qu'il frappe.</li>
 * </ul>
 */
public class BeastEntity extends Monster implements net.minecraft.world.entity.monster.RangedAttackMob {
	private static final Map<EntityType<?>, Beast> BY_TYPE = new HashMap<>();
	/** Les têtes encore debout (l'hydre). */
	private static final EntityDataAccessor<Integer> HEADS = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.INT);
	/** La tortue est-elle rentrée dans sa carapace ? */
	private static final EntityDataAccessor<Boolean> SHELL = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.BOOLEAN);
	/** Le loup ouvre la gueule pour cracher (ticks restants). */
	private static final EntityDataAccessor<Integer> SPIT = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.INT);

	public static final int HYDRA_HEADS = 9;
	/** Les dégâts qu'il faut infliger d'un coup... ou en cumul, pour trancher une tête. */
	public static final float SEVER_DAMAGE = 40;
	/** Le temps qu'une tête tranchée met à repousser. */
	public static final int REGROW_TICKS = 160;
	private static final int SHELL_TICKS = 60;

	private ServerBossEvent bossBar;
	/** Les blessures accumulées depuis la dernière tête tranchée. */
	private float wounds;
	/** Les têtes tranchées qui repoussent, et dans combien de ticks la prochaine. */
	private int severed;
	private int regrowIn;
	private int shellTicks;
	private int spitCooldown;
	/** Un crachat en vol : sa cible et le temps qu'il lui reste. */
	private LivingEntity spitTarget;
	private int spitFlight;
	private Vec3 spitFrom;
	/** Le cri de guerre du hobgobelin, et le soin du chaman : le temps avant le prochain. */
	private int warCryCooldown;
	private int healCooldown;
	/** Le rayon où les gobelins se portent secours. */
	public static final double RALLY_RANGE = 16;

	public BeastEntity(EntityType<? extends BeastEntity> type, Level level) {
		super(type, level);
		if (beast() == Beast.MANATITE_HYDRA) {
			bossBar = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.PURPLE,
					BossEvent.BossBarOverlay.NOTCHED_10);
			xpReward = 300;
			setPersistenceRequired();
		} else {
			xpReward = switch (beast()) {
				case ROCK_TURTLE, HOBGOBLIN, TREANT -> 12;
				case ACID_WOLF -> 10;
				case OGRE -> 20;
				case GOBLIN_SHAMAN -> 8;
				default -> 5;
			};
		}
	}

	public static void bind(EntityType<?> type, Beast beast) {
		BY_TYPE.put(type, beast);
	}

	public Beast beast() {
		return BY_TYPE.get(getType());
	}

	public static AttributeSupplier.Builder attributes(Beast b) {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, b.health())
				.add(Attributes.ATTACK_DAMAGE, b.damage())
				.add(Attributes.MOVEMENT_SPEED, b.speed())
				.add(Attributes.ARMOR, b.armor())
				.add(Attributes.KNOCKBACK_RESISTANCE, b.knockback())
				.add(Attributes.FOLLOW_RANGE, b == Beast.PAX_COYOTE ? 40 : 24)
				.add(Attributes.STEP_HEIGHT, b.scale() > 1.5f ? 1.5 : 1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HEADS, HYDRA_HEADS);
		builder.define(SHELL, false);
		builder.define(SPIT, 0);
	}

	@Override
	protected void registerGoals() {
		Beast b = beast();
		goalSelector.addGoal(0, new FloatGoal(this));
		if (b != null && b.ranged()) {
			// L'archer et le chaman gardent leurs distances.
			goalSelector.addGoal(2, new net.minecraft.world.entity.ai.goal.RangedAttackGoal(this, 1.0,
					b == Beast.GOBLIN_ARCHER ? 30 : 50, b == Beast.GOBLIN_ARCHER ? 50 : 70, 15f));
		} else {
			goalSelector.addGoal(2, new MeleeAttackGoal(this, b == Beast.PAX_COYOTE ? 1.3 : 1.1, true) {
				@Override
				public boolean canUse() {
					return !inShell() && super.canUse();
				}
			});
		}
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
			@Override
			public boolean canUse() {
				return !inShell() && super.canUse();
			}
		});
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10f));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		// Un gobelin touché par une flèche perdue d'un autre gobelin ne se retourne pas contre lui.
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return !(getLastHurtByMob() instanceof BeastEntity other && kin(other)) && super.canUse();
			}
		});
		if (b != null && b.aggressive()) {
			targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
		}
	}

	// ---- État lu par le client -------------------------------------------------------------------

	public int heads() {
		return entityData.get(HEADS);
	}

	public boolean inShell() {
		return entityData.get(SHELL);
	}

	public int spitTicks() {
		return entityData.get(SPIT);
	}

	// ---- Comportement ------------------------------------------------------------------------------

	/** De la même bande : la même meute de coyotes, ou la famille des gobelins. */
	public boolean kin(BeastEntity other) {
		Beast b = beast();
		return other.beast() == b || b.goblin() && other.beast().goblin();
	}

	/**
	 * Les siens accourent : toucher un coyote, c'est avoir toute la meute sur le dos ; toucher un gobelin, tout
	 * le camp. (Seulement les siens : la tortue d'à côté ne s'en mêle pas.)
	 */
	private void rally(ServerLevel level, LivingEntity attacker) {
		Beast b = beast();
		if (b != Beast.PAX_COYOTE && !b.goblin()) {
			return;
		}
		double range = b == Beast.PAX_COYOTE ? getAttributeValue(Attributes.FOLLOW_RANGE) : RALLY_RANGE;
		for (BeastEntity other : level.getEntitiesOfClass(BeastEntity.class, getBoundingBox().inflate(range, 8, range),
				e -> e != this && e.isAlive() && kin(e) && e.getTarget() == null)) {
			other.setTarget(attacker);
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		Beast b = beast();
		if (b == Beast.ROCK_TURTLE && shellTicks > 0 && --shellTicks == 0) {
			entityData.set(SHELL, false);
		}
		if (inShell()) {
			getNavigation().stop();
		}
		int spit = entityData.get(SPIT);
		if (spit > 0) {
			entityData.set(SPIT, spit - 1);
		}
		if (b == Beast.ACID_WOLF) {
			acidTick(level);
		}
		if (b == Beast.MANATITE_HYDRA) {
			hydraTick(level);
		}
		if (b == Beast.GOBLIN_SHAMAN) {
			boltTick(level);
			shamanHeal(level);
		}
		if (b == Beast.HOBGOBLIN) {
			warCry(level);
		}
		if (b == Beast.TREANT && tickCount % 40 == 0 && getHealth() < getMaxHealth() && level.isBrightOutside()
				&& level.canSeeSky(blockPosition())) {
			// Au soleil, le tréant reprend des forces.
			heal(1);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		Beast b = beast();
		if (b == Beast.ROCK_TURTLE) {
			if (inShell() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				// La carapace encaisse presque tout.
				amount *= 0.15f;
				level.playSound(null, blockPosition(), SoundEvents.STONE_HIT, SoundSource.HOSTILE, 1f, 0.6f);
			} else if (source.getEntity() != null) {
				entityData.set(SHELL, true);
				shellTicks = SHELL_TICKS;
				level.playSound(null, blockPosition(), SoundEvents.TURTLE_EGG_CRACK, SoundSource.HOSTILE, 1f, 0.5f);
			}
		}
		if (b == Beast.MANATITE_HYDRA) {
			return hydraHurt(level, source, amount);
		}
		if (b == Beast.TREANT && source.is(DamageTypeTags.IS_FIRE)) {
			amount *= 2;
		}
		if (source.getEntity() instanceof BeastEntity other && kin(other) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			// Les flèches perdues d'un archer ne blessent pas ses frères.
			return false;
		}
		boolean hurt = super.hurtServer(level, source, amount);
		if (hurt && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof BeastEntity other && kin(other))) {
			rally(level, attacker);
		}
		return hurt;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hit = super.doHurtTarget(level, target);
		Beast b = beast();
		if (hit && b == Beast.TREANT && target instanceof LivingEntity living) {
			// Des racines jaillissent du sol et retiennent la cible.
			living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), this);
			level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
					net.minecraft.world.level.block.Blocks.ROOTED_DIRT.defaultBlockState()), target.getX(), target.getY() + 0.2, target.getZ(),
					30, 0.4, 0.2, 0.4, 0.1);
		}
		if (hit && b == Beast.OGRE) {
			// Le tronc envoie voler sa cible.
			Vec3 away = target.position().subtract(position()).multiply(1, 0, 1).normalize();
			target.push(away.x * 1.6, 0.55, away.z * 1.6);
			target.needsSync = true;
			level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.6f, 0.5f);
		}
		if (hit && b == Beast.MANATITE_HYDRA) {
			// Les têtes mordent tout ce qui se trouve devant elle.
			Vec3 front = position().add(getLookAngle().multiply(1, 0, 1).normalize().scale(2.5));
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3),
					e -> e != this && e != target && e.isAlive() && e.position().distanceTo(front) < 3.5)) {
				e.hurtServer(level, damageSources().mobAttack(this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6f);
			}
		}
		return hit;
	}

	// ---- Le loup acide ------------------------------------------------------------------------------

	private void acidTick(ServerLevel level) {
		if (spitTarget != null) {
			// Le jet vole vers sa cible : une traînée de gouttes vertes.
			spitFlight--;
			Vec3 to = spitTarget.getEyePosition().add(0, -0.3, 0);
			double t = 1 - spitFlight / 10.0;
			Vec3 at = spitFrom.lerp(to, t);
			level.sendParticles(new DustParticleOptions(0x9CFF3C, 1.4f), at.x, at.y, at.z, 6, 0.08, 0.08, 0.08, 0);
			level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0);
			if (spitFlight <= 0) {
				splash(level, spitTarget);
				spitTarget = null;
			}
			return;
		}
		if (spitCooldown > 0) {
			spitCooldown--;
			return;
		}
		LivingEntity target = getTarget();
		if (target == null || !target.isAlive() || !hasLineOfSight(target)) {
			return;
		}
		double dist = distanceTo(target);
		if (dist < 4 || dist > 16) {
			return;
		}
		spitCooldown = 70 + random.nextInt(40);
		entityData.set(SPIT, 12);
		getLookControl().setLookAt(target);
		spitTarget = target;
		spitFlight = 10;
		spitFrom = getEyePosition().add(getLookAngle().scale(1.2));
		level.playSound(null, blockPosition(), SoundEvents.LLAMA_SPIT, SoundSource.HOSTILE, 1.4f, 0.6f);
	}

	/** Le jet touche : brûlure, poison, et l'armure rongée. */
	private void splash(ServerLevel level, LivingEntity target) {
		if (!target.isAlive() || target.distanceTo(this) > 20) {
			return;
		}
		target.hurtServer(level, damageSources().mobProjectile(this, this), 5);
		target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1), this);
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack armor = target.getItemBySlot(slot);
			if (!armor.isEmpty() && armor.isDamageableItem()) {
				armor.hurtAndBreak(4, target, slot);
			}
		}
		level.sendParticles(new DustParticleOptions(0x9CFF3C, 1.8f), target.getX(), target.getY() + 1, target.getZ(), 30, 0.4, 0.6, 0.4, 0);
		level.playSound(null, target.blockPosition(), SoundEvents.LAVA_EXTINGUISH, SoundSource.HOSTILE, 0.8f, 1.6f);
	}

	// ---- Les gobelins ----------------------------------------------------------------------------------

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		if (!(level() instanceof ServerLevel level)) {
			return;
		}
		entityData.set(SPIT, 14);
		if (beast() == Beast.GOBLIN_ARCHER) {
			ItemStack bow = new ItemStack(net.minecraft.world.item.Items.BOW);
			ItemStack ammo = new ItemStack(net.minecraft.world.item.Items.ARROW);
			net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow =
					net.minecraft.world.entity.projectile.ProjectileUtil.getMobArrow(this, ammo, power, bow);
			double dx = target.getX() - getX();
			double dy = target.getY(0.3333) - arrow.getY();
			double dz = target.getZ() - getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			net.minecraft.world.entity.projectile.Projectile.spawnProjectileUsingShoot(arrow, level, ammo, dx, dy + dist * 0.2, dz, 1.6f,
					14 - level.getDifficulty().getId() * 4);
			playSound(SoundEvents.SKELETON_SHOOT, 1f, 1.4f / (getRandom().nextFloat() * 0.4f + 0.8f));
		} else if (beast() == Beast.GOBLIN_SHAMAN && spitTarget == null) {
			// Un trait de feu qui vole jusqu'à sa cible : il ne brûle qu'elle, jamais le camp ni la forêt.
			spitTarget = target;
			spitFlight = 12;
			spitFrom = getEyePosition().add(getLookAngle().scale(0.8)).add(0, 0.6, 0);
			level.playSound(null, blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 0.8f, 1.6f);
		}
	}

	private void boltTick(ServerLevel level) {
		if (spitTarget == null) {
			return;
		}
		spitFlight--;
		Vec3 at = spitFrom.lerp(spitTarget.getEyePosition().add(0, -0.4, 0), 1 - spitFlight / 12.0);
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 4, 0.05, 0.05, 0.05, 0.01);
		level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
		if (spitFlight <= 0) {
			LivingEntity target = spitTarget;
			spitTarget = null;
			if (target.isAlive() && target.distanceTo(this) < 24) {
				target.hurtServer(level, damageSources().indirectMagic(this, this), 4);
				target.igniteForSeconds(3);
				level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1, target.getZ(), 20, 0.3, 0.5, 0.3, 0.03);
			}
		}
	}

	/** Le chaman soigne les gobelins blessés autour de lui. */
	private void shamanHeal(ServerLevel level) {
		if (--healCooldown > 0) {
			return;
		}
		healCooldown = 100;
		for (BeastEntity other : level.getEntitiesOfClass(BeastEntity.class, getBoundingBox().inflate(8),
				e -> e.isAlive() && kin(e) && e.getHealth() < e.getMaxHealth())) {
			other.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0), this);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, other.getX(), other.getY() + other.getBbHeight(), other.getZ(), 8, 0.3, 0.3, 0.3, 0);
			entityData.set(SPIT, 14);
		}
	}

	/** Le hobgobelin voit un ennemi : son cri de guerre galvanise les gobelins alentour. */
	private void warCry(ServerLevel level) {
		if (warCryCooldown > 0) {
			warCryCooldown--;
			return;
		}
		LivingEntity target = getTarget();
		if (target == null || !target.isAlive()) {
			return;
		}
		warCryCooldown = 400;
		level.playSound(null, blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2f, 1.5f);
		for (BeastEntity other : level.getEntitiesOfClass(BeastEntity.class, getBoundingBox().inflate(RALLY_RANGE, 6, RALLY_RANGE),
				e -> e.isAlive() && kin(e))) {
			other.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 0), this);
			other.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 0), this);
			if (other.getTarget() == null) {
				other.setTarget(target);
			}
		}
	}

	// ---- L'hydre de manatite ---------------------------------------------------------------------------

	private boolean hydraHurt(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(level, source, amount);
		}
		if (source.is(DamageTypeTags.IS_FIRE)) {
			// Le feu sur une plaie fraîche : la tête ne repoussera pas.
			if (severed > 0) {
				severed--;
				regrowIn = REGROW_TICKS;
				level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() * 0.8, getZ(), 30, 1, 0.5, 1, 0.02);
				level.playSound(null, blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.HOSTILE, 1.5f, 0.6f);
				if (heads() == 0 && severed == 0) {
					return super.hurtServer(level, finalBlow(level), Float.MAX_VALUE);
				}
			}
			return false;
		}
		if (source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.MAGIC)) {
			// Les écailles de manatite boivent la magie.
			level.sendParticles(MkParticles.glow(0x8A6AD8, 0.35f, 20), true, true, getX(), getY() + getBbHeight() / 2, getZ(),
					40, getBbWidth() / 2, getBbHeight() / 3, getBbWidth() / 2, 0.05);
			level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.5f, 0.7f);
			return false;
		}
		boolean hurt = super.hurtServer(level, source, Math.min(amount, getHealth() - 1));
		if (hurt) {
			wounds += amount;
			while (wounds >= SEVER_DAMAGE && heads() > 0) {
				wounds -= SEVER_DAMAGE;
				sever(level);
			}
		}
		return hurt;
	}

	private void sever(ServerLevel level) {
		entityData.set(HEADS, heads() - 1);
		severed++;
		regrowIn = REGROW_TICKS;
		level.sendParticles(new DustParticleOptions(0x6A1020, 2f), getX(), getY() + getBbHeight() * 0.85, getZ(), 50, 1.2, 0.6, 1.2, 0);
		level.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_HURT, SoundSource.HOSTILE, 1.6f, 1.4f);
		if (heads() == 0) {
			// Sans têtes, même si les plaies n'ont pas été brûlées, elle s'effondre.
			severed = 0;
			super.hurtServer(level, finalBlow(level), Float.MAX_VALUE);
		}
	}

	/** Le coup de grâce, porté au nom du dernier assaillant : c'est lui qui a vaincu l'hydre (quêtes, butin). */
	private DamageSource finalBlow(ServerLevel level) {
		return new DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
				.getOrThrow(DamageTypes.GENERIC_KILL), getLastHurtByMob());
	}

	private void hydraTick(ServerLevel level) {
		if (severed > 0 && --regrowIn <= 0) {
			severed--;
			entityData.set(HEADS, Math.min(HYDRA_HEADS, heads() + 1));
			heal(SEVER_DAMAGE);
			regrowIn = REGROW_TICKS;
			level.playSound(null, blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2f, 0.4f);
			level.sendParticles(MkParticles.glow(0x8A6AD8, 0.4f, 30), true, true, getX(), getY() + getBbHeight() * 0.8, getZ(),
					40, 1, 0.5, 1, 0.05);
		}
		bossBar.setProgress(heads() / (float) HYDRA_HEADS);
		if (tickCount % 10 == 0) {
			for (ServerPlayer p : level.players()) {
				boolean near = p.distanceToSqr(this) < 48 * 48;
				if (near) {
					bossBar.addPlayer(p);
				} else {
					bossBar.removePlayer(p);
				}
			}
		}
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		if (bossBar != null) {
			bossBar.removePlayer(player);
		}
	}

	@Override
	public void remove(RemovalReason reason) {
		if (bossBar != null) {
			bossBar.removeAllPlayers();
		}
		super.remove(reason);
	}

	// ---- Sons ------------------------------------------------------------------------------------------------

	private static net.minecraft.world.entity.animal.wolf.WolfSoundVariant.WolfSoundSet wolf(boolean angry) {
		return SoundEvents.WOLF_SOUNDS.get(angry ? net.minecraft.world.entity.animal.wolf.WolfSoundVariants.SoundSet.ANGRY
				: net.minecraft.world.entity.animal.wolf.WolfSoundVariants.SoundSet.CLASSIC).adultSounds();
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return switch (beast()) {
			case PAX_COYOTE -> wolf(false).ambientSound().value();
			case ACID_WOLF -> wolf(true).growlSound().value();
			case ROCK_TURTLE -> SoundEvents.TURTLE_AMBIENT_LAND;
			case MANATITE_HYDRA -> SoundEvents.RAVAGER_AMBIENT;
			case GOBLIN, GOBLIN_ARCHER, GOBLIN_SHAMAN -> SoundEvents.PILLAGER_AMBIENT;
			case HOBGOBLIN -> SoundEvents.VINDICATOR_AMBIENT;
			case TREANT -> null;
			case OGRE -> SoundEvents.HOGLIN_AMBIENT;
		};
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return switch (beast()) {
			case PAX_COYOTE, ACID_WOLF -> wolf(false).hurtSound().value();
			case ROCK_TURTLE -> SoundEvents.TURTLE_HURT;
			case MANATITE_HYDRA -> SoundEvents.RAVAGER_HURT;
			case GOBLIN, GOBLIN_ARCHER, GOBLIN_SHAMAN -> SoundEvents.PILLAGER_HURT;
			case HOBGOBLIN -> SoundEvents.VINDICATOR_HURT;
			case TREANT -> SoundEvents.WOOD_HIT;
			case OGRE -> SoundEvents.HOGLIN_HURT;
		};
	}

	@Override
	protected SoundEvent getDeathSound() {
		return switch (beast()) {
			case PAX_COYOTE, ACID_WOLF -> wolf(false).deathSound().value();
			case ROCK_TURTLE -> SoundEvents.TURTLE_DEATH;
			case MANATITE_HYDRA -> SoundEvents.ENDER_DRAGON_DEATH;
			case GOBLIN, GOBLIN_ARCHER, GOBLIN_SHAMAN -> SoundEvents.PILLAGER_DEATH;
			case HOBGOBLIN -> SoundEvents.VINDICATOR_DEATH;
			case TREANT -> SoundEvents.WOOD_BREAK;
			case OGRE -> SoundEvents.HOGLIN_DEATH;
		};
	}

	@Override
	public float getVoicePitch() {
		// Des voix aiguës pour les gobelins, graves pour l'ogre.
		Beast b = beast();
		float base = super.getVoicePitch();
		return b == Beast.GOBLIN || b == Beast.GOBLIN_ARCHER || b == Beast.GOBLIN_SHAMAN ? base * 1.45f : b == Beast.OGRE ? base * 0.6f : base;
	}

	@Override
	protected float getSoundVolume() {
		return beast() == Beast.MANATITE_HYDRA ? 2f : 1f;
	}

	// ---- Sauvegarde ----------------------------------------------------------------------------------------------

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Heads", heads());
		output.putInt("Severed", severed);
		output.putFloat("Wounds", wounds);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		entityData.set(HEADS, input.getIntOr("Heads", HYDRA_HEADS));
		severed = input.getIntOr("Severed", 0);
		wounds = input.getFloatOr("Wounds", 0);
		if (bossBar != null) {
			bossBar.setName(getDisplayName());
		}
	}
}
