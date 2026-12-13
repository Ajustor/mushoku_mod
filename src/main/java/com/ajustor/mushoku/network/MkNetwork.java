package com.ajustor.mushoku.network;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.IncantationParser;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.race.Race;
import com.ajustor.mushoku.race.RaceEffects;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Les paquets du mod. Le client demande, le serveur décide. */
public final class MkNetwork {
	private MkNetwork() {
	}

	// ---- Client → serveur ---------------------------------------------------------------------

	/** Le joueur choisit sa race (une fois, à sa première venue). */
	public record ChooseRace(Race race) implements CustomPacketPayload {
		public static final Type<ChooseRace> TYPE = new Type<>(Mushoku.id("choose_race"));
		public static final StreamCodec<FriendlyByteBuf, ChooseRace> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(i -> Race.values()[i], Race::ordinal), ChooseRace::race, ChooseRace::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur prépare ce sort. */
	public record SelectSpell(String spell) implements CustomPacketPayload {
		public static final Type<SelectSpell> TYPE = new Type<>(Mushoku.id("select_spell"));
		public static final StreamCodec<FriendlyByteBuf, SelectSpell> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), SelectSpell::spell, SelectSpell::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur choisit la technique d'épée prête. */
	public record SelectTechnique(String technique) implements CustomPacketPayload {
		public static final Type<SelectTechnique> TYPE = new Type<>(Mushoku.id("select_technique"));
		public static final StreamCodec<FriendlyByteBuf, SelectTechnique> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), SelectTechnique::technique, SelectTechnique::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur déclenche la technique d'épée prête. */
	public record UseTechnique() implements CustomPacketPayload {
		public static final Type<UseTechnique> TYPE = new Type<>(Mushoku.id("use_technique"));
		public static final StreamCodec<FriendlyByteBuf, UseTechnique> CODEC = StreamCodec.unit(new UseTechnique());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur choisit si ses sorts abîment le terrain ({@code spare} : ils l'épargnent). */
	public record SpareTerrain(boolean spare) implements CustomPacketPayload {
		public static final Type<SpareTerrain> TYPE = new Type<>(Mushoku.id("spare_terrain"));
		public static final StreamCodec<FriendlyByteBuf, SpareTerrain> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, SpareTerrain::spare,
				SpareTerrain::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur dresse un pilier de terre sous ses pieds (il faut maîtriser la terre). */
	public record RaisePillar() implements CustomPacketPayload {
		public static final Type<RaisePillar> TYPE = new Type<>(Mushoku.id("raise_pillar"));
		public static final StreamCodec<FriendlyByteBuf, RaisePillar> CODEC = StreamCodec.unit(new RaisePillar());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Les cases de la roue de choix rapide, telles que le joueur les a rangées. */
	public record SetWheel(java.util.List<String> slots) implements CustomPacketPayload {
		/** Les cases d'une roue ; on en range plusieurs à la suite, jusqu'à {@link #WHEELS}. */
		public static final int SLOTS = 8;
		public static final int WHEELS = 8;
		public static final int MAX = SLOTS * WHEELS;
		public static final Type<SetWheel> TYPE = new Type<>(Mushoku.id("set_wheel"));
		public static final StreamCodec<FriendlyByteBuf, SetWheel> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(72).apply(ByteBufCodecs.list(MAX)), SetWheel::slots, SetWheel::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur commence à réciter l'incantation de ce sort. */
	public record ChantStart(String spell) implements CustomPacketPayload {
		public static final Type<ChantStart> TYPE = new Type<>(Mushoku.id("chant_start"));
		public static final StreamCodec<FriendlyByteBuf, ChantStart> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), ChantStart::spell, ChantStart::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** L'incantation avance : la part des mots dits jusqu'ici (0 à 1). */
	public record ChantProgress(float progress) implements CustomPacketPayload {
		public static final Type<ChantProgress> TYPE = new Type<>(Mushoku.id("chant_progress"));
		public static final StreamCodec<FriendlyByteBuf, ChantProgress> CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, ChantProgress::progress, ChantProgress::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur s'est interrompu. */
	public record ChantStop() implements CustomPacketPayload {
		public static final Type<ChantStop> TYPE = new Type<>(Mushoku.id("chant_stop"));
		public static final StreamCodec<FriendlyByteBuf, ChantStop> CODEC = StreamCodec.unit(new ChantStop());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Le joueur lance ce sort : au bout de son incantation, ou sans incantation ({@code silent}).
	 *
	 * @param spoken l'incantation a-t-elle été dite au micro (et pas seulement récitée au clavier) ?
	 */
	public record Cast(String spell, boolean silent, boolean spoken) implements CustomPacketPayload {
		public static final Type<Cast> TYPE = new Type<>(Mushoku.id("cast"));
		public static final StreamCodec<FriendlyByteBuf, Cast> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), Cast::spell, ByteBufCodecs.BOOL, Cast::silent, ByteBufCodecs.BOOL,
				Cast::spoken, Cast::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur crée un sort de toutes pièces. */
	public record CreateSpell(String name, String incantation) implements CustomPacketPayload {
		public static final Type<CreateSpell> TYPE = new Type<>(Mushoku.id("create_spell"));
		public static final StreamCodec<FriendlyByteBuf, CreateSpell> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(IncantationParser.MAX_NAME_LENGTH * 4), CreateSpell::name,
				ByteBufCodecs.stringUtf8(2048), CreateSpell::incantation, CreateSpell::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur oublie un de ses sorts créés. */
	public record ForgetSpell(String spell) implements CustomPacketPayload {
		public static final Type<ForgetSpell> TYPE = new Type<>(Mushoku.id("forget_spell"));
		public static final StreamCodec<FriendlyByteBuf, ForgetSpell> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), ForgetSpell::spell, ForgetSpell::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur transcrit un sort sur un parchemin vierge, pour le partager. */
	public record TranscribeSpell(String spell) implements CustomPacketPayload {
		public static final Type<TranscribeSpell> TYPE = new Type<>(Mushoku.id("transcribe_spell"));
		public static final StreamCodec<FriendlyByteBuf, TranscribeSpell> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(64), TranscribeSpell::spell, TranscribeSpell::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le joueur agit au tableau de la guilde. */
	public record GuildAction(Action action, String quest) implements CustomPacketPayload {
		public enum Action {
			REGISTER, ACCEPT, TURN_IN, ABANDON
		}

		public static final Type<GuildAction> TYPE = new Type<>(Mushoku.id("guild_action"));
		public static final StreamCodec<FriendlyByteBuf, GuildAction> CODEC = StreamCodec.composite(
				ByteBufCodecs.idMapper(i -> Action.values()[i], Action::ordinal), GuildAction::action,
				ByteBufCodecs.stringUtf8(64), GuildAction::quest, GuildAction::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- Serveur → client ---------------------------------------------------------------------

	/** Le tableau de la guilde s'ouvre (ou se met à jour) avec les quêtes du jour. */
	public record OpenGuild(java.util.List<com.ajustor.mushoku.guild.Quest> offers) implements CustomPacketPayload {
		public static final Type<OpenGuild> TYPE = new Type<>(Mushoku.id("open_guild"));
		public static final StreamCodec<FriendlyByteBuf, OpenGuild> CODEC = StreamCodec.composite(
				com.ajustor.mushoku.guild.Quest.STREAM_CODEC.apply(ByteBufCodecs.list(16)), OpenGuild::offers, OpenGuild::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le serveur demande au joueur de choisir sa race. */
	public record OpenRaceScreen() implements CustomPacketPayload {
		public static final Type<OpenRaceScreen> TYPE = new Type<>(Mushoku.id("open_race_screen"));
		public static final StreamCodec<FriendlyByteBuf, OpenRaceScreen> CODEC = StreamCodec.unit(new OpenRaceScreen());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Un sort vient d'être lancé près du joueur : le client en joue l'ampleur (tremblement, éclat).
	 *
	 * @param strength le tremblement, de 0 à 1, selon le rang du sort et la distance
	 * @param color la couleur de l'éclat qui envahit l'écran
	 * @param flash l'intensité de cet éclat, de 0 (aucun) à 1 (aveuglant)
	 * @param dim l'assombrissement du ciel pendant une grande incantation, de 0 à 1
	 */
	/**
	 * Où en est le projectile que le mage forme ou charge : {@code formed} de 0 à 1 pendant l'incantation,
	 * puis {@code charge} (1 = puissance normale, sans limite). {@code formed < 0} : plus rien à afficher.
	 */
	public record ChargeStatus(float formed, float charge, int color) implements CustomPacketPayload {
		public static final Type<ChargeStatus> TYPE = new Type<>(Mushoku.id("charge_status"));
		public static final StreamCodec<FriendlyByteBuf, ChargeStatus> CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, ChargeStatus::formed, ByteBufCodecs.FLOAT, ChargeStatus::charge, ByteBufCodecs.INT,
				ChargeStatus::color, ChargeStatus::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/**
	 * Un grand effet dessiné par le client (voir {@code Fx}) : sa sorte, un identifiant (le même pour
	 * rafraîchir un effet qui dure), sa position, une direction, deux tailles, sa couleur, sa durée en
	 * ticks, et l'entité qu'il suit ({@code -1} : aucune).
	 */
	public record WorldFx(int kind, long id, double x, double y, double z, float dx, float dy, float dz, float radius, float length,
			int color, int life, int entity) implements CustomPacketPayload {
		public static final Type<WorldFx> TYPE = new Type<>(Mushoku.id("world_fx"));
		public static final StreamCodec<FriendlyByteBuf, WorldFx> CODEC = StreamCodec.of((buf, v) -> {
			buf.writeVarInt(v.kind());
			buf.writeLong(v.id());
			buf.writeDouble(v.x());
			buf.writeDouble(v.y());
			buf.writeDouble(v.z());
			buf.writeFloat(v.dx());
			buf.writeFloat(v.dy());
			buf.writeFloat(v.dz());
			buf.writeFloat(v.radius());
			buf.writeFloat(v.length());
			buf.writeInt(v.color());
			buf.writeVarInt(v.life());
			buf.writeVarInt(v.entity());
		}, buf -> new WorldFx(buf.readVarInt(), buf.readLong(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
				buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record SpellImpact(float strength, int color, float flash, float dim) implements CustomPacketPayload {
		public static final Type<SpellImpact> TYPE = new Type<>(Mushoku.id("spell_impact"));
		public static final StreamCodec<FriendlyByteBuf, SpellImpact> CODEC = StreamCodec.composite(
				ByteBufCodecs.FLOAT, SpellImpact::strength, ByteBufCodecs.INT, SpellImpact::color, ByteBufCodecs.FLOAT,
				SpellImpact::flash, ByteBufCodecs.FLOAT, SpellImpact::dim, SpellImpact::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Le résultat d'une création de sort, pour l'écran de création. */
	public record CreateResult(boolean success, Component message) implements CustomPacketPayload {
		public static final Type<CreateResult> TYPE = new Type<>(Mushoku.id("create_result"));
		public static final StreamCodec<RegistryFriendlyByteBuf, CreateResult> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, CreateResult::success, net.minecraft.network.chat.ComponentSerialization.STREAM_CODEC,
				CreateResult::message, CreateResult::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(ChooseRace.TYPE, ChooseRace.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SelectSpell.TYPE, SelectSpell.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ChantStart.TYPE, ChantStart.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ChantStop.TYPE, ChantStop.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ChantProgress.TYPE, ChantProgress.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Cast.TYPE, Cast.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CreateSpell.TYPE, CreateSpell.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ForgetSpell.TYPE, ForgetSpell.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(TranscribeSpell.TYPE, TranscribeSpell.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SelectTechnique.TYPE, SelectTechnique.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(UseTechnique.TYPE, UseTechnique.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SetWheel.TYPE, SetWheel.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RaisePillar.TYPE, RaisePillar.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RaisePillar.TYPE,
				(payload, context) -> com.ajustor.mushoku.magic.ElementalMovement.raisePillar(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SelectTechnique.TYPE,
				(payload, context) -> com.ajustor.mushoku.sword.SwordArts.select(context.player(), payload.technique()));
		ServerPlayNetworking.registerGlobalReceiver(UseTechnique.TYPE,
				(payload, context) -> com.ajustor.mushoku.sword.SwordArts.use(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SetWheel.TYPE, (payload, context) -> {
			// On ne garde que ce que le joueur connaît vraiment.
			ServerPlayer player = context.player();
			MagicData data = MagicState.get(player);
			com.ajustor.mushoku.sword.SwordData sword = com.ajustor.mushoku.sword.SwordArts.get(player);
			java.util.List<String> slots = new java.util.ArrayList<>();
			// Des roues entières ; les roues vides du bout ne sont pas gardées (il en reste au moins une).
			int size = Math.clamp((payload.slots().size() + SetWheel.SLOTS - 1) / SetWheel.SLOTS * SetWheel.SLOTS, SetWheel.SLOTS, SetWheel.MAX);
			for (int i = 0; i < size; i++) {
				String id = i < payload.slots().size() ? payload.slots().get(i) : "";
				boolean known = id.startsWith(com.ajustor.mushoku.sword.Technique.WHEEL_PREFIX)
						? com.ajustor.mushoku.sword.Technique.byId(id.substring(com.ajustor.mushoku.sword.Technique.WHEEL_PREFIX.length()))
								.filter(sword::knows).isPresent()
						: data.spell(id).isPresent();
				slots.add(known ? id : "");
			}
			while (slots.size() > SetWheel.SLOTS && slots.subList(slots.size() - SetWheel.SLOTS, slots.size()).stream().allMatch(String::isEmpty)) {
				slots.subList(slots.size() - SetWheel.SLOTS, slots.size()).clear();
			}
			player.setAttached(com.ajustor.mushoku.registry.MkAttachments.WHEEL, java.util.List.copyOf(slots));
		});
		PayloadTypeRegistry.clientboundPlay().register(OpenRaceScreen.TYPE, OpenRaceScreen.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenGuild.TYPE, OpenGuild.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SpareTerrain.TYPE, SpareTerrain.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SpareTerrain.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			player.setAttached(com.ajustor.mushoku.registry.MkAttachments.SPARE_TERRAIN, payload.spare());
			player.sendOverlayMessage(Component.translatable(payload.spare() ? "terrain.mushoku.spared" : "terrain.mushoku.damaged")
					.withStyle(payload.spare() ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GOLD));
		});
		PayloadTypeRegistry.serverboundPlay().register(GuildAction.TYPE, GuildAction.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(GuildAction.TYPE,
				(payload, context) -> com.ajustor.mushoku.guild.Guild.act(context.player(), payload.action(), payload.quest()));
		PayloadTypeRegistry.clientboundPlay().register(SpellImpact.TYPE, SpellImpact.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ChargeStatus.TYPE, ChargeStatus.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WorldFx.TYPE, WorldFx.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CreateResult.TYPE, CreateResult.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(ChooseRace.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			// On ne choisit qu'une fois ; ensuite, seule la commande change la race.
			if (!MagicState.get(player).raceChosen()) {
				MagicState.update(player, data -> data.withRace(payload.race()).withMana(Float.MAX_VALUE));
				RaceEffects.apply(player);
				com.ajustor.mushoku.registry.MkAdvancements.award(player, "choose_race");
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(SelectSpell.TYPE, (payload, context) -> {
			MagicData data = MagicState.get(context.player());
			if (data.spell(payload.spell()).isPresent()) {
				MagicState.set(context.player(), data.select(payload.spell()));
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(ChantStart.TYPE,
				(payload, context) -> Casting.startChant(context.player(), payload.spell()));
		ServerPlayNetworking.registerGlobalReceiver(ChantProgress.TYPE,
				(payload, context) -> Casting.chantProgress(context.player(), payload.progress()));
		ServerPlayNetworking.registerGlobalReceiver(ChantStop.TYPE,
				(payload, context) -> Casting.stopChant(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(Cast.TYPE,
				(payload, context) -> Casting.cast(context.player(), payload.spell(), payload.silent(), payload.spoken()));
		ServerPlayNetworking.registerGlobalReceiver(CreateSpell.TYPE,
				(payload, context) -> Casting.create(context.player(), payload.name(), payload.incantation()));
		ServerPlayNetworking.registerGlobalReceiver(TranscribeSpell.TYPE,
				(payload, context) -> com.ajustor.mushoku.magic.Transcription.transcribe(context.player(), payload.spell()));
		ServerPlayNetworking.registerGlobalReceiver(ForgetSpell.TYPE, (payload, context) -> {
			if (payload.spell().startsWith("custom_")) {
				MagicState.update(context.player(), data -> data.forget(payload.spell()));
				// Un sort oublié quitte aussi la roue.
				java.util.List<String> wheel = context.player().getAttachedOrElse(com.ajustor.mushoku.registry.MkAttachments.WHEEL, java.util.List.of());
				if (wheel.contains(payload.spell())) {
					context.player().setAttached(com.ajustor.mushoku.registry.MkAttachments.WHEEL,
							wheel.stream().map(s -> s.equals(payload.spell()) ? "" : s).toList());
				}
			}
		});
	}
}
