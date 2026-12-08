package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.item.StaffItem;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Le lancer des sorts, côté serveur. Le client dit ce que le joueur fait (il commence une incantation,
 * il la finit, il lance sans incantation) ; le serveur vérifie tout : le sort est-il connu, le mana
 * suffit-il, le sort est-il prêt, l'incantation a-t-elle duré assez longtemps pour avoir été dite ?
 */
public final class Casting {
	/** Le temps minimal entre deux sorts, quels qu'ils soient. */
	private static final int GLOBAL_COOLDOWN = 8;
	/** Le muei coûte plus cher tant qu'on ne le maîtrise pas. */
	private static final float SILENT_COST = 1.25f;

	private static final Map<UUID, Chant> CHANTS = new HashMap<>();
	private static final Map<UUID, Map<String, Long>> COOLDOWNS = new HashMap<>();
	private static final Map<UUID, Channel> CHANNELS = new HashMap<>();

	private Casting() {
	}

	/**
	 * Une incantation en cours : le sort, le tick où elle a commencé, et la part des mots déjà dits.
	 * La magie ne se forme qu'à mesure que les mots sont prononcés.
	 */
	public static final class Chant {
		private final Spell spell;
		private final long start;
		private float progress;

		Chant(Spell spell, long start) {
			this.spell = spell;
			this.start = start;
		}

		public Spell spell() {
			return spell;
		}

		public long start() {
			return start;
		}

		public float progress() {
			return progress;
		}
	}

	/**
	 * Un sort qu'on maintient : tant que la touche reste tenue, le mage continue d'y verser son mana et
	 * le sort dure. La durée de base est payée par le coût du sort ; au-delà, le mana s'écoule au même
	 * rythme. Lâcher la touche, ou ne plus avoir de mana, laisse le sort s'achever.
	 */
	public static final class Channel {
		/** Un sort qui ne se maintient pas. */
		public static final Channel NONE = new Channel(0);

		private final float cost;
		private boolean held;
		private long paidUntil = Long.MAX_VALUE;
		private float drain;

		private Channel(float cost) {
			this.cost = cost;
			this.held = cost > 0;
		}

		/** Le sort se maintient encore. */
		public boolean held() {
			return held;
		}

		/** Le sort ne coûte plus rien à maintenir (un projectile qui a atteint sa pleine charge). */
		public void free() {
			paidUntil = Long.MAX_VALUE;
		}

		/** Le sort dure {@code ticks} ticks de lui-même : au-delà, le maintien coûte au même rythme. */
		public void base(ServerPlayer player, int ticks) {
			paidUntil = player.level().getGameTime() + ticks;
			drain = cost / Math.max(1, ticks);
		}
	}

	/** Le maintien du sort en train d'être lancé (ou {@link Channel#NONE}). */
	public static Channel channel(ServerPlayer player) {
		return CHANNELS.getOrDefault(player.getUUID(), Channel.NONE);
	}

	public static void register() {
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Channel channel = CHANNELS.remove(handler.player.getUUID());
			if (channel != null) {
				channel.held = false;
			}
			CHANTS.remove(handler.player.getUUID());
			COOLDOWNS.remove(handler.player.getUUID());
		});
		// Pendant l'incantation, le cercle magique se dessine autour du mage, visible de tous.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			CHANNELS.entrySet().removeIf(entry -> {
				Channel channel = entry.getValue();
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player == null || !player.isAlive()) {
					channel.held = false;
				}
				if (channel.held && player.level().getGameTime() >= channel.paidUntil) {
					if (Mana.has(player, channel.drain)) {
						Mana.spend(player, channel.drain);
					} else {
						channel.held = false;
						fail(player, "cast.mushoku.channel_empty");
					}
				}
				return !channel.held;
			});
			CHANTS.entrySet().removeIf(entry -> {
				ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
				if (player == null || !player.isAlive()) {
					return true;
				}
				Chant chant = entry.getValue();
				long elapsed = server.overworld().getGameTime() - chant.start();
				// Une incantation abandonnée depuis longtemps s'éteint d'elle-même.
				if (elapsed > chant.spell().chantTicks() * 4L + 200) {
					Charging.cancel(player);
					return true;
				}
				// Rien ne se forme tant qu'aucun mot n'a été dit.
				if (chant.progress() > 0) {
					SpellVisuals.chanting(player, chant.spell(), chant.progress(), elapsed);
					if (chant.spell().form() == SpellForm.RAIN && chant.spell().element() == Element.WIND) {
						SpellEffects.tornadoOmen(player, chant.progress(), elapsed);
					}
					if (SpellEffects.isExodus(chant.spell())) {
						// Le feu s'enroule déjà dans la main du mage.
						SpellEffects.flameOmen(player, chant.progress());
					}
				}
				return false;
			});
		});
	}

	public static Chant chant(ServerPlayer player) {
		return CHANTS.get(player.getUUID());
	}

	public static void startChant(ServerPlayer player, String id) {
		MagicState.get(player).spell(id).ifPresent(spell -> {
			CHANTS.put(player.getUUID(), new Chant(spell, player.level().getGameTime()));
			Charging.form(player, spell, powerMultiplier(player, MagicState.get(player), spell));
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE,
					SoundSource.PLAYERS, 0.6f, 0.8f + spell.rank().ordinal() * -0.05f);
		});
	}

	/** Un mot de plus a été dit : le cercle grandit d'un cran, et le mana répond. */
	public static void chantProgress(ServerPlayer player, float progress) {
		Chant chant = CHANTS.get(player.getUUID());
		if (chant == null || !(progress > chant.progress)) {
			return;
		}
		chant.progress = Math.min(1f, progress);
		Charging.progress(player, chant.progress);
		if (chant.spell().form() == SpellForm.WALL && chant.spell().element() == Element.EARTH) {
			SpellEffects.wallOmen(player, chant.progress);
		}
		SpellVisuals.word(player, chant.spell(), chant.progress);
	}

	/** La touche est relâchée : l'incantation est rompue, et le sort maintenu s'achève. */
	public static void stopChant(ServerPlayer player) {
		CHANTS.remove(player.getUUID());
		Charging.cancel(player);
		Channel channel = CHANNELS.remove(player.getUUID());
		if (channel != null) {
			channel.held = false;
		}
	}

	public static void cast(ServerPlayer player, String id, boolean silent, boolean spoken) {
		MagicData data = MagicState.get(player);
		Spell spell = data.spell(id).orElse(null);
		if (spell == null || player.isSpectator() || !player.isAlive()) {
			return;
		}
		long now = player.level().getGameTime();
		Chant chant = CHANTS.remove(player.getUUID());
		if (!silent) {
			// L'incantation doit avoir été commencée pour ce sort, et dite jusqu'au bout.
			if (chant == null || !chant.spell().id().equals(id) || now - chant.start() < spell.minChantTicks()) {
				fail(player, "cast.mushoku.chant_broken");
				return;
			}
		}
		Map<String, Long> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), u -> new HashMap<>());
		long ready = Math.max(cooldowns.getOrDefault(id, 0L), cooldowns.getOrDefault("", 0L));
		if (now < ready && !player.isCreative()) {
			fail(player, "cast.mushoku.cooldown", String.format("%.1f", (ready - now) / 20f));
			return;
		}
		float cost = cost(player, data, spell, silent);
		if (!Mana.has(player, cost)) {
			fail(player, "cast.mushoku.no_mana");
			return;
		}
		if (silent) {
			float chance = data.silentChance(spell);
			if (chance <= 0) {
				fail(player, "cast.mushoku.silent_unknown", spell.displayName());
				return;
			}
			if (player.getRandom().nextFloat() > chance && !player.isCreative()) {
				// L'échec coûte la moitié du mana, mais on comprend un peu mieux comment le mana circule.
				Mana.spend(player, cost / 2);
				MagicState.update(player, d -> d.withSilentAptitude(d.silentAptitude() + 1.5f)
						.withMastery(id, d.mastery(id) + 0.5f));
				SpellVisuals.fizzle(player, spell);
				cooldowns.put("", now + GLOBAL_COOLDOWN * 2L);
				fail(player, "cast.mushoku.silent_failed");
				return;
			}
		}
		Mana.spend(player, cost);
		float power = powerMultiplier(player, data, spell);
		// Au centre d'un cercle de scellement vide, le sort y reste enfermé au lieu de partir.
		if (com.ajustor.mushoku.circle.MagicCircles.trySeal(player, spell, power)) {
			Charging.cancel(player);
			cooldowns.put(id, now + spell.cooldown());
			cooldowns.put("", now + GLOBAL_COOLDOWN);
			learnFromCast(player, spell, silent, spoken);
			return;
		}
		Channel previous = CHANNELS.remove(player.getUUID());
		if (previous != null) {
			previous.held = false;
		}
		CHANNELS.put(player.getUUID(), new Channel(cost));
		SpellEffects.cast(player, spell, power);
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "first_spell");
		if (silent) {
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "silent_cast");
			com.ajustor.mushoku.story.StoryQuests.silentCast(player, spell.id());
		}
		if (spell.rank().atLeast(SpellRank.SAINT)) {
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "saint_spell");
		}
		cooldowns.put(id, now + spell.cooldown());
		cooldowns.put("", now + GLOBAL_COOLDOWN);
		learnFromCast(player, spell, silent, spoken);
	}

	/**
	 * Libère un sort sans incantation ni mana, à la puissance donnée (un sort scellé dans un cercle) : il
	 * part une fois, sans se maintenir.
	 */
	public static void release(ServerPlayer player, Spell spell, float power) {
		Charging.cancel(player);
		Channel previous = CHANNELS.remove(player.getUUID());
		if (previous != null) {
			previous.held = false;
		}
		CHANNELS.put(player.getUUID(), new Channel(0));
		SpellEffects.cast(player, spell, power);
	}

	/** Défait le sort que ce joueur forme ou maintient (magie de perturbation). Renvoie true s'il y en avait un. */
	public static boolean interrupt(ServerPlayer player) {
		boolean any = CHANTS.remove(player.getUUID()) != null;
		Channel channel = CHANNELS.remove(player.getUUID());
		if (channel != null && channel.held) {
			channel.held = false;
			any = true;
		}
		Charging.cancel(player);
		if (any) {
			fail(player, "cast.mushoku.disturbed_by");
		}
		return any;
	}

	/** Le coût réel : la forme, le bâton tenu, et le surcoût du muei. */
	public static float cost(ServerPlayer player, MagicData data, Spell spell, boolean silent) {
		float cost = spell.manaCost() * (1 - staff(player).costReduction()) * com.ajustor.mushoku.circle.MagicCircles.costFactor(player);
		if (silent) {
			cost *= Math.max(1f, SILENT_COST - data.silentAptitude() / 400f);
		}
		return cost;
	}

	/** La puissance réelle : la race, le bâton, et la maîtrise du sort. */
	public static float powerMultiplier(ServerPlayer player, MagicData data, Spell spell) {
		float mastery = data.mastery(spell.id()) / MagicData.MAX_MASTERY;
		if (com.ajustor.mushoku.circle.MagicCircles.powerBonus(player) > 1) {
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "circle");
		}
		return (1 + data.race().affinity(spell.element())) * (1 + staff(player).powerBonus()) * (0.8f + mastery * 0.4f)
				* com.ajustor.mushoku.circle.MagicCircles.powerBonus(player);
	}

	private static StaffItem.Tier staff(ServerPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.getItem() instanceof StaffItem staff) {
				return staff.tier();
			}
		}
		return StaffItem.Tier.NONE;
	}

	/**
	 * Chaque lancer réussi fait progresser la maîtrise du sort, de moins en moins vite. Dire
	 * l'incantation de vive voix apprend un peu mieux que la réciter au clavier.
	 */
	private static void learnFromCast(ServerPlayer player, Spell spell, boolean silent, boolean spoken) {
		MagicData data = MagicState.get(player);
		float mastery = data.mastery(spell.id());
		float gain = (mastery < 50 ? 4f : mastery < 80 ? 2f : 1f) * data.race().learning()
				* (1 - spell.rank().ordinal() * 0.1f) * (spoken ? 1.25f : 1f);
		float aptitude = data.silentAptitude() + (silent ? 1f : 0f);
		MagicData updated = data.withMastery(spell.id(), mastery + gain).withSilentAptitude(aptitude);
		MagicState.set(player, updated);
		if (mastery < MagicData.SILENT_THRESHOLD && updated.mastery(spell.id()) >= MagicData.SILENT_THRESHOLD) {
			player.sendSystemMessage(Component.translatable("cast.mushoku.silent_unlocked", spell.displayName())
					.withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		if (mastery < MagicData.MAX_MASTERY && updated.mastery(spell.id()) >= MagicData.MAX_MASTERY) {
			player.sendSystemMessage(Component.translatable("cast.mushoku.mastered", spell.displayName())
					.withStyle(ChatFormatting.GOLD));
			com.ajustor.mushoku.registry.MkAdvancements.award(player, "mastered");
		}
	}

	/** Un sort créé de toutes pièces : le serveur relit l'incantation, et vérifie que le mage en est capable. */
	public static void create(ServerPlayer player, String name, String incantation) {
		MagicData data = MagicState.get(player);
		if (data.customSpells().size() >= MagicData.MAX_CUSTOM_SPELLS) {
			reply(player, false, Component.translatable("create.mushoku.error.too_many", MagicData.MAX_CUSTOM_SPELLS));
			return;
		}
		IncantationParser.Result result = IncantationParser.parse(incantation, name);
		if (result instanceof IncantationParser.Failure failure) {
			reply(player, false, Component.translatable(failure.key(), failure.args()));
			return;
		}
		IncantationParser.Success parsed = (IncantationParser.Success) result;
		// Il faut avoir étudié la théorie : l'introduction, l'école, les formes, la grandeur.
		java.util.Optional<Theory> missing = Theory.missing(player, parsed);
		if (missing.isPresent()) {
			reply(player, false, Component.translatable("create.mushoku.error.theory", missing.get().title()));
			return;
		}
		// Pour inventer un sort, il faut déjà connaître l'école, d'autant mieux que le sort est puissant.
		SpellRank needed = SpellRank.values()[parsed.power() - 1];
		SpellRank known = data.highestRank(parsed.element()).orElse(null);
		if (known == null || !known.atLeast(needed) && !player.isCreative()) {
			reply(player, false, Component.translatable("create.mushoku.error.not_skilled", parsed.element().displayName(),
					needed.displayName()));
			return;
		}
		MagicState.set(player, data.addCustom(name, incantation, parsed));
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP,
				SoundSource.PLAYERS, 0.8f, 1.4f);
		reply(player, true, Component.translatable("create.mushoku.success", parsed.name()));
		com.ajustor.mushoku.registry.MkAdvancements.award(player, "create_spell");
	}

	private static void reply(ServerPlayer player, boolean success, Component message) {
		ServerPlayNetworking.send(player, new MkNetwork.CreateResult(success, message));
	}

	private static void fail(ServerPlayer player, String key, Object... args) {
		Charging.cancel(player);
		player.sendOverlayMessage(Component.translatable(key, args).withStyle(ChatFormatting.RED));
	}
}
