package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.ajustor.mushoku.particle.MagicParticleOptions;
import com.ajustor.mushoku.particle.MkParticles;
import com.ajustor.mushoku.world.BlockFx;
import com.ajustor.mushoku.world.MagicTasks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les boules et les lances, de leur formation à leur départ.
 * <ul>
 * <li>Pendant l'incantation, le projectile se forme dans la main du mage, mot après mot.</li>
 * <li>Une fois le sort lancé, le projectile reste prêt dans la main, sans rien coûter, tant que la touche
 * reste tenue. Accroupi, le mage y verse son mana, sans limite : le projectile grossit, se densifie, et
 * partira d'autant plus fort et plus vite.</li>
 * <li>Il part quand la touche est lâchée. Si l'incantation est rompue, il se défait.</li>
 * </ul>
 * Le Canon de pierre a sa propre forme : un obus pointu qui tourne de plus en plus vite et, lâché,
 * perce la roche et transperce tout sur son passage.
 */
public final class Charging {
	private static final Map<UUID, Hold> HOLDS = new HashMap<>();
	/** Le temps de maintien gratuit, le temps que le projectile finisse de se former. */
	private static final int FREE_TICKS = 10;
	/** Le temps qu'il faut pour verser dans le projectile, une fois de plus, ce que le sort a coûté. */
	private static final int POUR_TICKS = 60;

	private Charging() {
	}

	/** Un projectile en train de se former, puis de se charger. */
	private static final class Hold {
		final Spell spell;
		float multiplier;
		/** La part de l'incantation déjà dite : le projectile se forme jusque-là. */
		float target;
		/** Sa formation visible, qui rattrape doucement {@link #target}. */
		float formed;
		boolean cast;
		boolean cancelled;
		Casting.Channel channel = Casting.Channel.NONE;
		int castTick = -1;
		/** Le mana versé : 1 au lancer, +1 chaque fois qu'on y a remis le coût du sort. */
		float charge = 1;
		/** Le mage n'a plus de mana à verser (prévenu une fois). */
		boolean dry;

		Hold(Spell spell, float multiplier) {
			this.spell = spell;
			this.multiplier = multiplier;
		}
	}

	public static boolean isProjectile(Spell spell) {
		return spell.form() == SpellForm.BALL || spell.form() == SpellForm.LANCE;
	}

	private static boolean isCannon(Spell spell) {
		return spell.form() == SpellForm.LANCE && spell.element() == Element.EARTH;
	}

	/** L'incantation d'un projectile commence : il va se former dans la main au fil des mots. */
	public static void form(ServerPlayer player, Spell spell, float multiplier) {
		cancel(player);
		if (!isProjectile(spell)) {
			return;
		}
		Hold hold = new Hold(spell, multiplier);
		HOLDS.put(player.getUUID(), hold);
		start(player, hold);
	}

	/** L'incantation avance : le projectile se forme d'autant. */
	public static void progress(ServerPlayer player, float progress) {
		Hold hold = HOLDS.get(player.getUUID());
		if (hold != null && !hold.cast) {
			hold.target = progress;
		}
	}

	/** L'incantation est rompue : le projectile qui se formait se défait. */
	public static void cancel(ServerPlayer player) {
		Hold hold = HOLDS.remove(player.getUUID());
		if (hold != null && !hold.cast) {
			hold.cancelled = true;
		}
	}

	/** Le sort est lancé : le projectile, déjà formé ou non, se charge jusqu'à ce que la touche soit lâchée. */
	public static void cast(ServerPlayer player, Spell spell, float multiplier) {
		Hold hold = HOLDS.remove(player.getUUID());
		if (hold == null || hold.cancelled || !hold.spell.id().equals(spell.id())) {
			if (hold != null) {
				hold.cancelled = true;
			}
			// Sans incantation (muei), le projectile se forme d'un coup.
			hold = new Hold(spell, multiplier);
			start(player, hold);
		}
		hold.multiplier = multiplier;
		hold.target = 1;
		hold.channel = Casting.channel(player);
		// Prêt à partir, il ne coûte rien à garder en main : seul le mana qu'on y verse se paie.
		hold.channel.free();
		hold.cast = true;
	}

	private static void start(ServerPlayer player, Hold hold) {
		if (isCannon(hold.spell)) {
			cannon(player, hold);
		} else if (hold.spell.form() == SpellForm.BALL && hold.spell.element() == Element.WATER) {
			waterBall(player, hold);
		} else {
			orb(player, hold);
		}
	}

	// ---- Charge -------------------------------------------------------------------------------

	/** La charge à partir de laquelle le projectile cesse de grossir et se comprime. */
	private static final float PEAK = 2.5f;

	/**
	 * La taille selon la charge : le projectile grossit d'abord, puis le mana qu'on y tasse le comprime.
	 * Très chargé, il redevient petit, sombre et dense, et ne cache plus la vue du mage.
	 */
	static float growth(float charge) {
		if (charge <= PEAK) {
			return 1 + 0.5f * (float) Math.log(charge);
		}
		float peak = 1 + 0.5f * (float) Math.log(PEAK);
		return Math.max(0.6f, peak * (float) Math.pow(PEAK / charge, 0.35));
	}

	/** Dit au mage où en est son projectile ; {@code formed < 0} efface l'affichage. */
	private static void status(ServerPlayer player, float formed, float charge, Element element) {
		ServerPlayNetworking.send(player, new MkNetwork.ChargeStatus(formed, charge, element.color()));
	}

	/** La vitesse aussi, jusqu'au triple. */
	private static float speedUp(float charge) {
		return Math.min(3f, 1 + 0.2f * (charge - 1));
	}

	/**
	 * Accroupi, le mage verse son mana dans le projectile prêt : la charge monte d'un palier chaque fois qu'il
	 * y a remis le coût du sort. Sans mana, elle s'arrête là, et le projectile reste prêt.
	 */
	private static void pour(ServerPlayer player, Hold hold, int t) {
		if (!hold.cast || t - hold.castTick < FREE_TICKS || !player.isShiftKeyDown()) {
			return;
		}
		float drain = hold.channel.cost() / POUR_TICKS;
		if (Mana.has(player, drain)) {
			Mana.spend(player, drain);
			hold.charge += 1f / POUR_TICKS;
			hold.dry = false;
		} else if (!hold.dry) {
			hold.dry = true;
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("cast.mushoku.charge_dry"));
		}
	}

	/** Fait avancer la formation ; renvoie la charge, et sonne à chaque palier. */
	private static float advance(ServerPlayer player, ServerLevel level, Hold hold, int t, Vec3 at, float before) {
		if (hold.cast) {
			if (hold.castTick < 0) {
				hold.castTick = t;
			}
			hold.formed = Math.min(1f, hold.formed + Math.max(0.12f, (1 - hold.formed) * 0.25f));
		} else {
			hold.formed += (hold.target - hold.formed) * 0.25f;
		}
		pour(player, hold, t);
		float charge = hold.cast ? hold.charge : 1;
		if ((int) charge > (int) before) {
			level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1f,
					Math.min(2f, 0.6f + (int) charge * 0.12f));
			level.playSound(null, at.x, at.y, at.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.6f,
					Math.min(2f, 0.8f + (int) charge * 0.1f));
		}
		return charge;
	}

	private static boolean released(Hold hold, int t) {
		return hold.cast && hold.formed > 0.97f && t - hold.castTick >= 2 && !hold.channel.held();
	}

	// ---- Boules et lances ---------------------------------------------------------------------

	private static void orb(ServerPlayer player, Hold hold) {
		ServerLevel level = player.level();
		Spell spell = hold.spell;
		boolean lance = spell.form() == SpellForm.LANCE;
		Element element = spell.element();
		Display.BlockDisplay core = BlockFx.hasRoom(1) ? BlockFx.block(level, muzzle(player), BlockFx.bodyState(element, lance),
				BlockFx.centered(new Vector3f(), new Quaternionf(), 0.01f), Integer.MAX_VALUE, element != Element.EARTH) : null;
		if (core != null) {
			core.setPosRotInterpolationDuration(1);
			BlockFx.follow(core, player);
		}
		float[] charge = {1};
		boolean[] done = {false};
		MagicTasks.sustain(1, () -> !done[0], t -> {
			if (hold.cancelled || !player.isAlive() || player.isRemoved()) {
				status(player, -1, 0, element);
				if (core != null) {
					core.discard();
				}
				Vec3 at = muzzle(player);
				level.sendParticles(SpellVisuals.matter(element), true, true, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.05);
				done[0] = true;
				return;
			}
			Vec3 at = muzzle(player);
			charge[0] = advance(player, level, hold, t, at, charge[0]);
			float power = spell.power() * hold.multiplier;
			if (released(hold, t)) {
				status(player, -1, 0, element);
				done[0] = true;
				if (core != null) {
					core.discard();
				}
				fireOrb(level, player, spell, hold.multiplier, charge[0]);
				return;
			}
			status(player, hold.formed, charge[0], element);
			float size = Math.max(0.01f, BlockFx.bodySize(power) * growth(charge[0]) * hold.formed);
			if (core != null) {
				core.setPos(at.x, at.y, at.z);
				Vector3f scale = lance ? new Vector3f(size * 0.45f, size * 0.45f, size * 2.2f) : new Vector3f(size);
				Quaternionf rot = lance ? aimAlong(player.getLookAngle()).rotateZ(t * 0.6f)
						: new Quaternionf().rotateXYZ(t * 0.3f, t * 0.21f, t * 0.13f);
				BlockFx.animate(core, BlockFx.centered(new Vector3f(), rot, scale), 1);
			}
			if (hold.formed < 0.02f) {
				return;
			}
			// Le mana afflue de tout autour vers le projectile, de plus en plus dense.
			int count = Math.min(14, 1 + (int) (hold.formed * 2 + charge[0] * 2));
			double reach = size * (lance ? 1.2 : 0.8) + 0.8;
			for (int i = 0; i < count; i++) {
				Vec3 dir = randomDir(level);
				Vec3 from = at.add(dir.scale(reach + level.getRandom().nextDouble()));
				Vec3 v = dir.scale(-0.18);
				level.sendParticles(i % 2 == 0 ? SpellVisuals.matter(element) : MkParticles.glow(element.color(), 0.18f, 6), true, true,
						from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
			}
			level.sendParticles(MkParticles.glow(element.color(), Math.min(3f, (0.25f + charge[0] * 0.15f) * hold.formed), 4), true,
					true, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			if (t % 5 == 0) {
				level.playSound(null, at.x, at.y, at.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f * hold.formed,
						Math.min(2f, 0.5f + charge[0] * 0.2f));
			}
		}, () -> {
		});
	}

	private static void fireOrb(ServerLevel level, ServerPlayer player, Spell spell, float multiplier, float c) {
		boolean lance = spell.form() == SpellForm.LANCE;
		float power = spell.power() * multiplier;
		float damage = SpellStats.projectileDamage(spell.element(), spell.form(), spell.power()) * multiplier;
		SpellProjectile shot = new SpellProjectile(level, player, spell.element(), spell.form(), power * c, damage * c)
				.fuse(spell.fusion());
		shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, (lance ? 3.2f : 1.6f) * speedUp(c), lance ? 0.2f : 0.8f);
		level.addFreshEntity(shot);
		if (spell.element() == Element.WIND) {
			// La lame d'air : un croissant tranchant, plus grand à mesure qu'il est chargé.
			Fx.blade(level, shot, Math.min(4, 0.8 + power * 0.3 * growth(c) + (c - 1) * 0.15), 0xE8F4FF);
		} else {
			BlockFx.body(level, shot, spell.element(), lance, power * growth(c), shot.getDeltaMovement());
			if (spell.element() == Element.FIRE && !lance) {
				// Une comète de flammes autour du cœur de braise.
				Fx.fireball(level, shot, Math.min(3, BlockFx.bodySize(power * growth(c)) * 0.75 + 0.3));
			}
		}
		Vec3 at = muzzle(player);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, Math.min(4f, 0.4f + c * 0.3f),
				Math.max(0.5f, 1.3f - c * 0.1f));
		if (c > 1.5f) {
			recoil(player, c * 0.6f);
			SpellVisuals.shake(level, at, 6, Math.min(0.8f, 0.04f * c));
		}
	}

	// ---- La Boule d'eau ---------------------------------------------------------------------------

	/** La couleur de l'eau des sorts. */
	public static final int WATER = 0x3F8FE0;

	/**
	 * La Boule d'eau, le premier sort de Rudeus : une sphère d'eau tremblotante se rassemble au-dessus
	 * de la main, goutte après goutte, grossit à mesure qu'on la nourrit, file en ruisselant et éclate
	 * en une gerbe qui renverse tout et noie le sol.
	 */
	private static void waterBall(ServerPlayer player, Hold hold) {
		ServerLevel level = player.level();
		Spell spell = hold.spell;
		List<Display.BlockDisplay> parts = new java.util.ArrayList<>();
		if (BlockFx.hasRoom(4)) {
			// Trois cubes de verre tournés les uns par rapport aux autres : une sphère, vue de loin ; un
			// cœur plus sombre lui donne de la profondeur.
			for (int i = 0; i < 4; i++) {
				Display.BlockDisplay d = BlockFx.block(level, muzzle(player), i == 3 ? Blocks.STAINED_GLASS.blue().defaultBlockState()
						: Blocks.STAINED_GLASS.lightBlue().defaultBlockState(), BlockFx.centered(new Vector3f(), new Quaternionf(), 0.01f),
						Integer.MAX_VALUE, false);
				d.setPosRotInterpolationDuration(1);
				BlockFx.follow(d, player);
				parts.add(d);
			}
		}
		Vector3f riding = new Vector3f(0, -0.15f, 0);
		float[] charge = {1};
		float[] size = {0};
		boolean[] done = {false};
		SpellProjectile[] shot = {null};
		MagicTasks.sustain(1, () -> !done[0], t -> {
			if (shot[0] != null) {
				if (shot[0].isRemoved()) {
					done[0] = true;
				} else if (t % 2 == 0) {
					wobble(parts, size[0], t, riding, 2);
				}
				return;
			}
			Vec3 at = muzzle(player).add(0, 0.25, 0);
			if (hold.cancelled || !player.isAlive() || player.isRemoved()) {
				// L'incantation rompue : l'eau retombe en pluie.
				status(player, -1, 0, Element.WATER);
				parts.forEach(Display.BlockDisplay::discard);
				level.sendParticles(MkParticles.splash(WATER, 0.2f, 20), true, true, at.x, at.y, at.z, 20, 0.2, 0.1, 0.2, 0.1);
				level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.6f, 1.2f);
				done[0] = true;
				return;
			}
			charge[0] = advance(player, level, hold, t, at, charge[0]);
			float power = spell.power() * hold.multiplier;
			size[0] = Math.max(0.01f, (0.45f + power * 0.15f) * growth(charge[0]) * hold.formed);
			if (released(hold, t)) {
				status(player, -1, 0, Element.WATER);
				float c = charge[0];
				float damage = SpellStats.projectileDamage(Element.WATER, SpellForm.BALL, spell.power()) * hold.multiplier;
				SpellProjectile ball = new SpellProjectile(level, player, Element.WATER, SpellForm.BALL, power * c, damage * c)
						.fuse(spell.fusion());
				ball.setPos(at.x, at.y, at.z);
				ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.6f * speedUp(c), 0.5f);
				level.addFreshEntity(ball);
				for (Display.BlockDisplay d : parts) {
					d.startRiding(ball, true, false);
					BlockFx.follow(d, ball);
				}
				shot[0] = ball;
				level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.8f + c * 0.1f,
						Math.max(0.5f, 1.2f - c * 0.05f));
				if (c > 1.5f) {
					recoil(player, c * 0.5f);
				}
				return;
			}
			status(player, hold.formed, charge[0], Element.WATER);
			for (Display.BlockDisplay d : parts) {
				d.setPos(at.x, at.y, at.z);
			}
			wobble(parts, size[0], t, new Vector3f(), 1);
			if (hold.formed < 0.02f) {
				return;
			}
			// L'eau se rassemble de l'air ambiant, goutte après goutte ; la sphère ruisselle.
			int count = Math.min(12, 2 + (int) (hold.formed * 3 + charge[0]));
			for (int i = 0; i < count; i++) {
				Vec3 dir = randomDir(level);
				Vec3 from = at.add(dir.scale(size[0] * 0.8 + 1 + level.getRandom().nextDouble()));
				Vec3 v = dir.scale(-0.16);
				level.sendParticles(i % 3 == 0 ? MkParticles.glow(0x9AD4FF, 0.14f, 8) : MkParticles.splash(WATER, 0.12f, 8), true, true,
						from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
			}
			if (t % 3 == 0) {
				level.sendParticles(MkParticles.splash(WATER, 0.12f, 18), true, true, at.x, at.y - size[0] * 0.5, at.z, 1,
						size[0] * 0.25, 0, size[0] * 0.25, 0);
			}
			if (t % 8 == 0) {
				level.playSound(null, at.x, at.y, at.z, SoundEvents.WATER_AMBIENT, SoundSource.PLAYERS, 0.5f + hold.formed * 0.4f,
						Math.min(2f, 0.8f + charge[0] * 0.1f));
			}
		}, () -> {
		});
	}

	/** La sphère d'eau tremble comme un liquide retenu : elle s'étire et se tasse sans cesse. */
	private static void wobble(List<Display.BlockDisplay> parts, float size, int t, Vector3f center, int ticks) {
		float w = 0.09f * (float) Math.sin(t * 0.45);
		for (int i = 0; i < parts.size(); i++) {
			float s = i == 3 ? size * 0.62f : size;
			Vector3f scale = new Vector3f(s * (1 + w), s * (1 - w), s * (1 + w * 0.5f));
			Quaternionf rot = switch (i) {
				case 1 -> new Quaternionf().rotateY((float) Math.PI / 4 + t * 0.03f);
				case 2 -> new Quaternionf().rotateX((float) Math.PI / 4).rotateZ((float) Math.PI / 4 + t * 0.02f);
				default -> new Quaternionf().rotateY(t * 0.05f);
			};
			BlockFx.animate(parts.get(i), BlockFx.centered(center, rot, scale), ticks);
		}
	}

	// ---- Le Canon de pierre ---------------------------------------------------------------------

	private static void cannon(ServerPlayer player, Hold hold) {
		ServerLevel level = player.level();
		Spell spell = hold.spell;
		List<Display.BlockDisplay> parts = BlockFx.bullet(level, muzzle(player));
		parts.forEach(d -> BlockFx.follow(d, player));
		Vector3f riding = new Vector3f(0, -0.15f, 0);
		float[] spin = {0};
		float[] charge = {1};
		float[] flightSize = {0};
		boolean[] dense = {false};
		boolean[] done = {false};
		SpellProjectile[] shot = {null};
		Quaternionf[] aim = {aimAlong(player.getLookAngle())};
		MagicTasks.sustain(1, () -> !done[0], t -> {
			if (shot[0] != null) {
				if (shot[0].isRemoved()) {
					done[0] = true;
				} else if (t % 2 == 0) {
					// En vol, l'obus vrille sur lui-même.
					spin[0] += 2.2f;
					for (int i = 0; i < parts.size(); i++) {
						BlockFx.animate(parts.get(i), BlockFx.bulletPart(i, aim[0], spin[0], flightSize[0], riding), 2);
					}
				}
				return;
			}
			Vec3 at = muzzle(player);
			if (hold.cancelled || !player.isAlive() || player.isRemoved()) {
				// L'incantation rompue : la pierre se défait en gravats.
				status(player, -1, 0, Element.EARTH);
				parts.forEach(Display.BlockDisplay::discard);
				level.sendParticles(SpellVisuals.shard(Blocks.STONE.defaultBlockState()), true, true, at.x, at.y, at.z, 14, 0.2, 0.2,
						0.2, 0.1);
				level.playSound(null, at.x, at.y, at.z, SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8f, 0.8f);
				done[0] = true;
				return;
			}
			charge[0] = advance(player, level, hold, t, at, charge[0]);
			float power = spell.power() * hold.multiplier;
			float size = Math.min(1f, 0.3f + power * 0.07f);
			flightSize[0] = size * growth(charge[0]);
			if (released(hold, t)) {
				status(player, -1, 0, Element.EARTH);
				shot[0] = fireCannon(level, player, spell, hold.multiplier, charge[0], flightSize[0], parts);
				aim[0] = aimAlong(shot[0].getDeltaMovement());
				return;
			}
			aim[0] = aimAlong(player.getLookAngle());
			status(player, hold.formed, charge[0], Element.EARTH);
			if (charge[0] >= PEAK && !dense[0]) {
				// Le mana tassé dans l'obus le rend plus dense : la pierre noircit.
				dense[0] = true;
				for (int i = 0; i < parts.size(); i++) {
					parts.get(i).setBlockState(i == 0 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState()
							: Blocks.POLISHED_BLACKSTONE.defaultBlockState());
				}
				level.playSound(null, at.x, at.y, at.z, SoundEvents.DEEPSLATE_PLACE, SoundSource.PLAYERS, 1.2f, 0.6f);
			}
			float scale = Math.max(0.01f, flightSize[0] * hold.formed);
			// La rotation s'emballe à mesure que l'obus se forme, puis se charge.
			spin[0] += Math.min(2.4f, 0.1f + hold.formed * 1.2f + (charge[0] - 1) * 0.25f);
			for (int i = 0; i < parts.size(); i++) {
				Display.BlockDisplay d = parts.get(i);
				d.setPos(at.x, at.y, at.z);
				BlockFx.animate(d, BlockFx.bulletPart(i, aim[0], spin[0], scale, new Vector3f()), 1);
			}
			if (hold.formed < 0.02f) {
				return;
			}
			gather(level, player, at, hold.formed, charge[0]);
			// Un anneau de mana tourne autour de l'obus : il reste visible même quand l'obus est énorme.
			Vector3f side = aim[0].transform(new Vector3f(1, 0, 0), new Vector3f());
			Vector3f up = aim[0].transform(new Vector3f(0, 1, 0), new Vector3f());
			for (int k = 0; k < 6; k++) {
				double a = t * 0.5 + k * Mth.TWO_PI / 6;
				double ring = scale * 0.9 + 0.35 + Math.sqrt(charge[0] - 1) * 0.35;
				level.sendParticles(MkParticles.glow(dense[0] ? 0xFFB070 : Element.EARTH.color(), 0.22f, 5), true, true,
						at.x + (side.x * Math.cos(a) + up.x * Math.sin(a)) * ring, at.y + (side.y * Math.cos(a) + up.y * Math.sin(a)) * ring,
						at.z + (side.z * Math.cos(a) + up.z * Math.sin(a)) * ring, 1, 0, 0, 0, 0);
			}
			if (charge[0] >= 3 && t % 2 == 0) {
				level.sendParticles(MkParticles.spark(0xFFE0B0, 0.2f, 5), true, true, at.x, at.y, at.z, 3, scale * 0.6, scale * 0.6,
						scale * 0.6, 0.05);
			}
			if (t % 3 == 0) {
				level.playSound(null, at.x, at.y, at.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.3f + hold.formed * 0.5f,
						Math.min(2f, 0.6f + hold.formed * 0.6f + (charge[0] - 1) * 0.1f));
			}
			if (hold.cast && t % 4 == 0) {
				SpellVisuals.shake(level, at, 4, Math.min(0.5f, 0.03f + (charge[0] - 1) * 0.03f));
			}
		}, () -> {
		});
	}

	/** Le sol autour du mage est arraché par éclats, qui filent vers l'obus en formation. */
	private static void gather(ServerLevel level, ServerPlayer player, Vec3 focus, float formed, float charge) {
		int count = Math.min(8, 1 + (int) (formed * 2 + charge));
		for (int i = 0; i < count; i++) {
			double r = 3.5 + level.getRandom().nextDouble() * 5;
			double a = level.getRandom().nextDouble() * Mth.TWO_PI;
			double x = player.getX() + Math.cos(a) * r, z = player.getZ() + Math.sin(a) * r;
			BlockPos ground = BlockFx.surface(level, x, z);
			BlockState state = ground != null && Math.abs(ground.getY() - player.getY()) < 6 ? level.getBlockState(ground)
					: Blocks.STONE.defaultBlockState();
			double y = ground != null ? ground.getY() + 1.05 : player.getY();
			Vec3 from = new Vec3(x, y, z);
			int life = 14;
			Vec3 v = focus.subtract(from).scale(1.0 / life);
			level.sendParticles(new MagicParticleOptions(MkParticles.SHARD, state.getBlock().defaultMapColor().col, 0.22f, life, 0),
					true, true, from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
		}
	}

	private static SpellProjectile fireCannon(ServerLevel level, ServerPlayer player, Spell spell, float multiplier, float c,
			float size, List<Display.BlockDisplay> parts) {
		float power = spell.power() * multiplier;
		float damage = SpellStats.projectileDamage(Element.EARTH, SpellForm.LANCE, spell.power()) * multiplier;
		SpellProjectile bullet = new SpellProjectile(level, player, Element.EARTH, SpellForm.LANCE, power * c, damage * c)
				.fuse(spell.fusion());
		// Il s'enfonce dans la roche d'autant plus profond qu'il était chargé.
		// Plus l'obus est dense, plus le tunnel qu'il arrache est large.
		bullet.drill(6 + c * 4, Math.min(8f, 0.7f + size * 0.3f + 0.45f * (float) Math.sqrt(c)));
		Vec3 at = muzzle(player);
		bullet.setPos(at.x, at.y + 0.15, at.z);
		bullet.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 4.2f * speedUp(c), 0f);
		level.addFreshEntity(bullet);
		Fx.drill(level, bullet, Math.min(3, 0.5 + size * 0.8 + 0.12 * Math.sqrt(c)), c >= PEAK ? 0xFFC890 : 0xD8ECFF);
		for (Display.BlockDisplay d : parts) {
			d.startRiding(bullet, true, false);
			BlockFx.follow(d, bullet);
		}
		// Le tir : l'air claque, le mage recule sous le choc.
		recoil(player, 0.4f + c * 0.25f);
		Vec3 look = player.getLookAngle();
		int burst = (int) Math.min(40, 6 + c * 3);
		level.sendParticles(MkParticles.smoke(0xB8AE9C, 0.8f, 14), true, true, at.x, at.y, at.z, burst, 0.15, 0.15, 0.15, 0.08);
		level.sendParticles(MkParticles.spark(0xFFE8C0, 0.25f, 6), true, true, at.x + look.x, at.y + look.y, at.z + look.z, burst, 0.1,
				0.1, 0.1, 0.4);
		level.sendParticles(MkParticles.flare(0xFFE0B0, Math.min(6f, 1.2f + c * 0.5f), 4), true, true, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, Math.min(3f, 0.8f + c * 0.15f),
				Math.max(0.6f, 1.5f - c * 0.08f));
		level.playSound(null, at.x, at.y, at.z, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 0.9f, 0.8f);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 1.2f, 1.6f);
		SpellVisuals.shake(level, at, 8, Math.min(0.9f, 0.1f + c * 0.05f));
		return bullet;
	}

	// ---- Outils ---------------------------------------------------------------------------------

	/** Le mage est repoussé en arrière par le départ du tir. */
	private static void recoil(ServerPlayer player, float strength) {
		Vec3 look = player.getLookAngle();
		double s = Math.min(3, strength);
		player.push(-look.x * s, -look.y * s * 0.4 + 0.1, -look.z * s);
		player.needsSync = true;
	}

	/** Là où le projectile se forme : devant la main droite du mage. */
	static Vec3 muzzle(ServerPlayer player) {
		Vec3 look = player.getLookAngle();
		Vec3 right = look.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1e-4 ? Vec3.ZERO : right.normalize();
		return player.getEyePosition().add(look.scale(1.3)).add(right.scale(0.3)).add(0, -0.25, 0);
	}

	static Quaternionf aimAlong(Vec3 dir) {
		return dir.lengthSqr() < 1e-6 ? new Quaternionf()
				: new Quaternionf().rotationTo(0, 0, 1, (float) dir.x, (float) dir.y, (float) dir.z);
	}

	private static Vec3 randomDir(ServerLevel level) {
		return new Vec3(level.getRandom().nextGaussian(), level.getRandom().nextGaussian(), level.getRandom().nextGaussian()).normalize();
	}
}
