package com.ajustor.mushoku.sword;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.magic.Fx;
import com.ajustor.mushoku.registry.MkAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Les techniques d'épée, côté serveur : on les déclenche une épée à la main, elles coûtent de la fatigue
 * et demandent un temps de repos. La maîtrise monte à chaque technique qui porte, et rend la suivante plus
 * forte (jusqu'à deux fois plus à maîtrise complète).
 */
public final class SwordArts {
	/** Fin de la garde du Flux, en temps de jeu, par joueur. */
	private static final Map<UUID, Long> FLOW = new HashMap<>();
	/** Le Saut du Nord en cours : le moment du saut, par joueur. */
	private static final Map<UUID, Long> LEAP = new HashMap<>();
	private static final Map<UUID, Map<Technique, Long>> COOLDOWNS = new HashMap<>();

	private SwordArts() {
	}

	public static SwordData get(Player player) {
		return player.getAttachedOrElse(MkAttachments.SWORD, SwordData.DEFAULT);
	}

	public static void set(Player player, SwordData data) {
		player.setAttached(MkAttachments.SWORD, data);
	}

	public static boolean holdsSword(Player player) {
		return player.getMainHandItem().is(ItemTags.SWORDS);
	}

	public static void register() {
		// Le Flux passe avant l'œil démoniaque : un coup détourné n'a pas à être esquivé.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(SwordArts::allowDamage);
		// L'aura de combat, revue deux fois par seconde.
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 10 == 0) {
				for (ServerPlayer p : level.players()) {
					applyAura(p);
				}
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (LEAP.isEmpty()) {
				return;
			}
			for (ServerPlayer p : level.players()) {
				Long start = LEAP.get(p.getUUID());
				if (start == null) {
					continue;
				}
				long age = level.getGameTime() - start;
				if (age > 4 && (p.onGround() || p.isInWater())) {
					LEAP.remove(p.getUUID());
					slam(level, p);
				} else if (age > 80) {
					LEAP.remove(p.getUUID());
				}
			}
		});
	}

	private static final net.minecraft.resources.Identifier AURA = com.ajustor.mushoku.Mushoku.id("battle_aura");

	/**
	 * L'aura de combat (tōki) : le mana que les épéistes font circuler dans leur corps sans le savoir. Elle
	 * grandit avec la maîtrise des techniques d'épée (de 0 à 1), et n'agit que l'épée à la main : plus de
	 * force, de vitesse et de résistance, comme Ghislaine ou Eris.
	 */
	public static float aura(SwordData data) {
		float total = 0;
		for (Technique t : data.techniques()) {
			total += data.mastery(t);
		}
		return Math.min(1f, total / (SwordData.MAX_MASTERY * 3));
	}

	private static void applyAura(ServerPlayer player) {
		float aura = holdsSword(player) ? aura(get(player)) : 0;
		modifier(player, Attributes.ATTACK_DAMAGE, 4 * aura, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
		modifier(player, Attributes.MOVEMENT_SPEED, 0.2 * aura,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modifier(player, Attributes.ARMOR, 6 * aura, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
		modifier(player, Attributes.ATTACK_SPEED, 0.4 * aura,
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
	}

	private static void modifier(ServerPlayer player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
			double amount, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation operation) {
		var instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (amount <= 0) {
			instance.removeModifier(AURA);
		} else {
			instance.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(AURA, amount, operation));
		}
	}

	/** Le joueur choisit la technique prête. */
	public static void select(ServerPlayer player, String id) {
		Technique.byId(id).ifPresent(t -> set(player, get(player).select(t)));
	}

	/** Le joueur déclenche la technique prête. */
	public static void use(ServerPlayer player) {
		SwordData data = get(player);
		Optional<Technique> ready = data.ready();
		if (ready.isEmpty()) {
			player.sendOverlayMessage(Component.translatable("sword.mushoku.none").withStyle(ChatFormatting.GRAY));
			return;
		}
		Technique t = ready.get();
		if (!holdsSword(player)) {
			player.sendOverlayMessage(Component.translatable("sword.mushoku.no_sword").withStyle(ChatFormatting.RED));
			return;
		}
		ServerLevel level = (ServerLevel) player.level();
		long now = level.getGameTime();
		Map<Technique, Long> cds = COOLDOWNS.computeIfAbsent(player.getUUID(), u -> new EnumMap<>(Technique.class));
		long until = cds.getOrDefault(t, 0L);
		if (until > now && !player.isCreative()) {
			player.sendOverlayMessage(Component.translatable("sword.mushoku.resting", t.displayName(),
					String.format("%.1f", (until - now) / 20f)).withStyle(ChatFormatting.RED));
			return;
		}
		cds.put(t, now + t.cooldown());
		player.causeFoodExhaustion(t.exhaustion());
		float power = 1 + data.mastery(t) / SwordData.MAX_MASTERY;
		int hits = switch (t) {
			case QUICK_STRIKE -> dash(level, player, 4.5, 1.4f * power, t.style().color(), 0.6, false);
			case SWORD_OF_LIGHT -> dash(level, player, 9, 3.2f * power, 0xFFFFFFFF, 1.1, true);
			case FLOW -> {
				FLOW.put(player.getUUID(), now + 14 + Math.round(data.mastery(t) / 10));
				level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.PLAYERS, 0.6f, 1.6f);
				Fx.dome(level, Fx.newId(), player, 1.1, t.style().color(), 14);
				yield 0;
			}
			case WHIRLPOOL -> whirlpool(level, player, 1.6f * power);
			case FEINT -> feint(level, player, 2.0f * power);
			case NORTH_LEAP -> {
				Vec3 look = player.getLookAngle();
				player.setDeltaMovement(look.x * 0.9, 1.05, look.z * 0.9);
				player.needsSync = true;
				LEAP.put(player.getUUID(), now);
				level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.6f);
				yield 0;
			}
		};
		if (hits > 0) {
			practice(player, t, Math.min(3, hits) * 2f);
			if (t == Technique.SWORD_OF_LIGHT) {
				com.ajustor.mushoku.registry.MkAdvancements.award(player, "sword_of_light");
			}
		}
	}

	/** Repousse une créature dans cette direction (horizontale). */
	private static void push(Entity e, Vec3 dir, double strength) {
		e.push(dir.x * strength, 0.25 + strength * 0.1, dir.z * strength);
		e.needsSync = true;
	}

	private static void practice(ServerPlayer player, Technique t, float amount) {
		set(player, get(player).practice(t, amount));
	}

	/** Les dégâts d'une technique : ceux de l'arme tenue, multipliés. */
	private static boolean strike(ServerLevel level, ServerPlayer player, LivingEntity target, float multiplier) {
		float base = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		return target.hurtServer(level, level.damageSources().playerAttack(player), base * multiplier);
	}

	/** Ce qu'une technique peut toucher : ni soi, ni les autres joueurs, ni ses compagnons. */
	private static boolean foe(ServerPlayer player, Entity e) {
		return e instanceof LivingEntity living && living != player && living.isAlive() && !(living instanceof Player)
				&& !living.isAlliedTo(player)
				&& !(living instanceof CharacterEntity c && c.owner().filter(o -> o == player).isPresent());
	}

	/** Une taille droite : le joueur file en avant et tranche tout ce qu'il traverse. */
	private static int dash(ServerLevel level, ServerPlayer player, double reach, float multiplier, int color, double width,
			boolean light) {
		Vec3 dir = player.getLookAngle().multiply(1, 0, 1).normalize();
		if (dir.lengthSqr() < 1e-4) {
			return 0;
		}
		Vec3 from = player.position();
		// On avance jusqu'au premier obstacle.
		double travelled = 0;
		for (double d = 0.5; d <= reach; d += 0.5) {
			AABB moved = player.getBoundingBox().move(dir.scale(d));
			if (!level.noCollision(player, moved)) {
				break;
			}
			travelled = d;
		}
		Vec3 to = from.add(dir.scale(travelled));
		AABB path = player.getBoundingBox().expandTowards(dir.scale(travelled)).inflate(width, 0.4, width);
		int hits = 0;
		for (Entity e : level.getEntities(player, path, e -> foe(player, e))) {
			if (strike(level, player, (LivingEntity) e, multiplier)) {
				push(e, dir, light ? 0.9 : 0.4);
				hits++;
			}
		}
		player.teleportTo(to.x, to.y, to.z);
		Vec3 eye = new Vec3(0, player.getBbHeight() * 0.6, 0);
		Fx.arc(level, from.add(eye), to.add(eye), light ? 0.5 : 0.25, color, light ? 14 : 8);
		if (light) {
			Fx.shockwave(level, to, 2.5, color, 10);
			level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.5f, 1.8f);
		}
		level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, light ? 0.7f : 1.3f);
		return hits;
	}

	/** Le remous : une taille circulaire qui repousse tout autour, puis une courte garde du Flux. */
	private static int whirlpool(ServerLevel level, ServerPlayer player, float multiplier) {
		int hits = 0;
		for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(3.5, 1, 3.5), e -> foe(player, e))) {
			if (strike(level, player, (LivingEntity) e, multiplier)) {
				Vec3 away = e.position().subtract(player.position()).multiply(1, 0, 1).normalize();
				push(e, away, 1.1);
				hits++;
			}
		}
		FLOW.put(player.getUUID(), level.getGameTime() + 10);
		Fx.shockwave(level, player.position().add(0, 0.8, 0), 3.5, Technique.Style.WATER_GOD.color(), 12);
		level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.9f);
		level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.6f, 1.2f);
		return hits;
	}

	/** La feinte : le joueur disparaît de devant l'ennemi visé et le frappe dans le dos. */
	private static int feint(ServerLevel level, ServerPlayer player, float multiplier) {
		Vec3 eye = player.getEyePosition();
		Vec3 end = eye.add(player.getLookAngle().scale(10));
		LivingEntity target = null;
		double best = Double.MAX_VALUE;
		for (Entity e : level.getEntities(player, player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
				e -> foe(player, e))) {
			Optional<Vec3> hit = e.getBoundingBox().inflate(0.4).clip(eye, end);
			if (hit.isPresent() && hit.get().distanceToSqr(eye) < best) {
				best = hit.get().distanceToSqr(eye);
				target = (LivingEntity) e;
			}
		}
		if (target == null) {
			player.sendOverlayMessage(Component.translatable("sword.mushoku.no_target").withStyle(ChatFormatting.GRAY));
			return 0;
		}
		Vec3 facing = target.getLookAngle().multiply(1, 0, 1);
		if (facing.lengthSqr() < 1e-4) {
			facing = target.position().subtract(player.position()).multiply(1, 0, 1);
		}
		Vec3 behind = target.position().subtract(facing.normalize().scale(target.getBbWidth() + 0.9));
		Vec3 from = player.position();
		if (level.noCollision(player, player.getBoundingBox().move(behind.subtract(from)))) {
			Vec3 look = target.position().subtract(behind);
			float yaw = (float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90);
			player.teleportTo(level, behind.x, behind.y, behind.z, java.util.Set.of(), yaw, player.getXRot(), false);
		}
		Fx.arc(level, from.add(0, 1, 0), player.position().add(0, 1, 0), 0.15, Technique.Style.NORTH_GOD.color(), 6);
		level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.4f, 1.6f);
		return strike(level, player, target, multiplier) ? 1 : 0;
	}

	/** La retombée du Saut du Nord : une onde qui frappe et soulève tout autour. */
	private static void slam(ServerLevel level, ServerPlayer player) {
		float power = 1 + get(player).mastery(Technique.NORTH_LEAP) / SwordData.MAX_MASTERY;
		int hits = 0;
		for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(4, 1.5, 4), e -> foe(player, e))) {
			if (strike(level, player, (LivingEntity) e, 2.2f * power)) {
				e.setDeltaMovement(e.getDeltaMovement().add(0, 0.5, 0));
				hits++;
			}
		}
		Fx.shockwave(level, player.position().add(0, 0.2, 0), 4, Technique.Style.NORTH_GOD.color(), 14);
		level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f, 1.4f);
		if (hits > 0) {
			practice(player, Technique.NORTH_LEAP, Math.min(3, hits) * 2f);
		}
	}

	private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (!(entity instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		// Pas de dégâts de chute à la fin du Saut du Nord.
		if (LEAP.containsKey(player.getUUID()) && source.is(DamageTypeTags.IS_FALL)) {
			return false;
		}
		Long until = FLOW.get(player.getUUID());
		ServerLevel level = (ServerLevel) player.level();
		if (until == null || until < level.getGameTime() || !(source.getEntity() instanceof LivingEntity attacker)
				|| attacker == player) {
			return true;
		}
		// Le Flux : le coup glisse sur la lame, et sa force revient à l'attaquant.
		FLOW.remove(player.getUUID());
		if (source.getDirectEntity() instanceof Projectile projectile) {
			projectile.discard();
		}
		float mastery = get(player).mastery(Technique.FLOW) / SwordData.MAX_MASTERY;
		if (attacker.distanceToSqr(player) < 36) {
			attacker.hurtServer(level, level.damageSources().playerAttack(player), amount * (0.8f + mastery));
			Vec3 away = attacker.position().subtract(player.position()).multiply(1, 0, 1).normalize();
			push(attacker, away, 0.8);
		}
		Fx.shockwave(level, player.position().add(0, 1, 0), 1.6, Technique.Style.WATER_GOD.color(), 8);
		level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1f, 1.4f);
		practice(player, Technique.FLOW, 3);
		return false;
	}

	/** Ce qu'il reste à faire pour apprendre une technique avancée, ou vide si elle est à la portée. */
	public static Optional<Technique> missingPrerequisite(SwordData data, Technique t) {
		return t.prerequisite().filter(p -> data.mastery(p) < SwordData.TO_ADVANCE);
	}

	/** Les techniques encore à apprendre parmi ce programme, dans l'ordre. */
	public static List<Technique> remaining(SwordData data, List<Technique> curriculum) {
		List<Technique> list = new ArrayList<>();
		for (Technique t : curriculum) {
			if (!data.knows(t)) {
				list.add(t);
			}
		}
		return list;
	}
}
