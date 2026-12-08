package com.ajustor.mushoku.story;

import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.registry.MkItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Les quêtes que racontent les personnages, tirées du roman. Chacune est donnée par un personnage, suit
 * quelques étapes, puis se rend à celui qui l'a donnée. Les répliques sont dans les fichiers de langue :
 * story.mushoku.&lt;id&gt;.start, .step.&lt;n&gt; (ce que dit la personne à qui l'on parle) et .done.
 */
public enum StoryQuest {
	/** Paul est chevalier de Buena, un village de Fittoa : il en chasse les monstres. */
	PAUL_BUENA(NovelCharacter.PAUL, List.of(Step.hunt("minecraft:zombie", 8)),
			new Reward(12, 30, () -> new ItemStack(Items.IRON_SWORD)), p -> true),
	/**
	 * Après l'incident de téléportation, Zenith est prisonnière d'un cristal au fond du labyrinthe de
	 * téléportation, que garde une hydre de manatite. Paul part la délivrer.
	 */
	PAUL_ZENITH(NovelCharacter.PAUL, List.of(Step.hunt("mushoku:manatite_hydra", 1)),
			new Reward(48, 200, () -> new ItemStack(Items.DIAMOND, 6)), p -> StoryQuests.done(p, "paul_buena")),
	/** Ghislaine ne savait ni lire ni compter : chez les Boreas, on lui apprend en échange de leçons d'épée. */
	GHISLAINE_READING(NovelCharacter.GHISLAINE, List.of(Step.bring("minecraft:book", 3)),
			new Reward(8, 40, () -> new ItemStack(Items.DIAMOND_SWORD)), p -> true),
	/** Eris veut être aventurière : avec Ruijerd, le groupe Dead End chasse sur le continent démon. */
	ERIS_DEAD_END(NovelCharacter.ERIS, List.of(Step.hunt("mushoku:pax_coyote", 6), Step.hunt("mushoku:acid_wolf", 3)),
			new Reward(20, 80, () -> new ItemStack(MkItems.MAGIC_CRYSTAL, 4)), p -> true),
	/** Ruijerd veut rendre leur honneur aux Superd : protéger les gens, et que les Migurd le sachent. */
	RUIJERD_SUPERD(NovelCharacter.RUIJERD, List.of(Step.hunt("mushoku:demon_brute", 5), Step.talk(NovelCharacter.MIGURD)),
			new Reward(20, 80, () -> new ItemStack(Items.TRIDENT)), p -> true),
	/** Roxy a quitté son village migurd sans prévenir ; ses parents attendent des nouvelles. */
	ROXY_HOME(NovelCharacter.ROXY, List.of(Step.talk(NovelCharacter.MIGURD)),
			new Reward(10, 60, () -> new ItemStack(MkItems.MAGIC_CRYSTAL, 6)),
			p -> MagicState.get(p).spell("water_ball").isPresent()),
	/** Sylphie a appris à soigner sans incantation. */
	SYLPHIE_SILENT(NovelCharacter.SYLPHIE, List.of(Step.silent("healing", 3)),
			new Reward(10, 60, () -> new ItemStack(MkItems.MAGIC_CRYSTAL, 4)),
			p -> MagicState.get(p).spell("healing").isPresent());

	/** Ce qu'il faut faire à une étape. */
	public enum Kind {
		/** Abattre des créatures (target : le type d'entité). */
		HUNT,
		/** Rapporter des objets à celui qui a donné la quête (target : l'objet). */
		BRING,
		/** Parler à un personnage (target : son id). */
		TALK,
		/** Lancer un sort sans incantation (target : l'id du sort). */
		SILENT_CAST
	}

	public record Step(Kind kind, String target, int count) {
		static Step hunt(String entity, int count) {
			return new Step(Kind.HUNT, entity, count);
		}

		static Step bring(String item, int count) {
			return new Step(Kind.BRING, item, count);
		}

		static Step talk(NovelCharacter who) {
			return new Step(Kind.TALK, who.id(), 1);
		}

		static Step silent(String spell, int count) {
			return new Step(Kind.SILENT_CAST, spell, count);
		}
	}

	/** Émeraudes, points d'expérience, et un objet. */
	public record Reward(int emeralds, int xp, Supplier<ItemStack> item) {
	}

	private final NovelCharacter giver;
	private final List<Step> steps;
	private final Reward reward;
	private final Predicate<ServerPlayer> ready;

	StoryQuest(NovelCharacter giver, List<Step> steps, Reward reward, Predicate<ServerPlayer> ready) {
		this.giver = giver;
		this.steps = steps;
		this.reward = reward;
		this.ready = ready;
	}

	public String id() {
		return name().toLowerCase();
	}

	public NovelCharacter giver() {
		return giver;
	}

	public List<Step> steps() {
		return steps;
	}

	public Reward reward() {
		return reward;
	}

	/** Le joueur peut-il se voir proposer la quête (en plus de ne l'avoir ni en cours ni finie) ? */
	public boolean ready(ServerPlayer player) {
		return ready.test(player);
	}

	public String key(String suffix) {
		return "story.mushoku." + id() + "." + suffix;
	}

	public static StoryQuest byId(String id) {
		for (StoryQuest q : values()) {
			if (q.id().equals(id)) {
				return q;
			}
		}
		return null;
	}
}
