package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.registry.MkAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * L'œil démoniaque de prévoyance que Kishirika offre au joueur, pour toujours : il voit une seconde dans
 * l'avenir. Un coup porté par un adversaire (au corps à corps ou par un projectile) a une chance d'être
 * esquivé : il fait un pas de côté.
 */
public final class DemonEye {
	/** La chance d'esquiver un coup. */
	private static final float DODGE = 0.3f;

	private DemonEye() {
	}

	public static boolean has(Player player) {
		return Boolean.TRUE.equals(player.getAttached(MkAttachments.DEMON_EYE));
	}

	public static void give(Player player) {
		player.setAttached(MkAttachments.DEMON_EYE, true);
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "demon_eye");
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof Player player) || !has(player) || source.getEntity() == null || source.getEntity() == entity
					|| !(entity.level() instanceof ServerLevel level)) {
				return true;
			}
			if (entity.getRandom().nextFloat() >= DODGE) {
				return true;
			}
			dodge(level, entity, source.getEntity().position());
			return false;
		});
	}

	private static void dodge(ServerLevel level, LivingEntity entity, Vec3 from) {
		// Un pas de côté, perpendiculaire à l'attaque.
		Vec3 away = entity.position().subtract(from).multiply(1, 0, 1).normalize();
		Vec3 side = new Vec3(-away.z, 0, away.x).scale(entity.getRandom().nextBoolean() ? 0.55 : -0.55);
		entity.push(side.x + away.x * 0.15, 0.08, side.z + away.z * 0.15);
		entity.needsSync = true;
		level.sendParticles(MkParticles.glow(0x8A5CFF, 0.2f, 12), true, true, entity.getX(), entity.getEyeY(), entity.getZ(),
				10, 0.25, 0.25, 0.25, 0.02);
		level.playSound(null, entity.blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.6f, 1.6f);
	}
}
