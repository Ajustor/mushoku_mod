package com.ajustor.mushoku.client;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.client.chant.ChantController;
import com.ajustor.mushoku.client.config.ClientConfig;
import com.ajustor.mushoku.client.hud.CameraShake;
import com.ajustor.mushoku.client.hud.ScreenFlash;
import com.ajustor.mushoku.client.fx.WorldFxRenderer;
import com.ajustor.mushoku.client.hud.ChargeHud;
import com.ajustor.mushoku.client.hud.MagicHud;
import com.ajustor.mushoku.client.screen.GrimoireScreen;
import com.ajustor.mushoku.client.screen.RaceScreen;
import com.ajustor.mushoku.client.screen.SpellCreatorScreen;
import com.ajustor.mushoku.client.voice.VoiceRecognizer;
import com.ajustor.mushoku.item.SpellBookItem;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.registry.MkEntities;
import com.ajustor.mushoku.registry.MkItems;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.client.character.CharacterModels;
import com.ajustor.mushoku.client.character.CharacterRenderer;
import com.ajustor.mushoku.registry.MkCharacters;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Le client : les touches (grimoire, incantation tenue, lancer sans incantation, sort suivant), le
 * HUD, les écrans, et la voix.
 */
public final class MushokuClient implements ClientModInitializer {
	private static KeyMapping grimoire;
	private static KeyMapping spareTerrain;
	private static KeyMapping chant;
	private static KeyMapping silent;
	private static KeyMapping nextSpell;
	private static KeyMapping previousSpell;
	private static KeyMapping wheel;
	private static KeyMapping technique;
	private static KeyMapping earthPillar;
	/** Le serveur a demandé le choix de la race : on l'ouvre dès que le monde est chargé. */
	private static boolean pendingRaceScreen;

	/** Les sorts du joueur abîment-ils le terrain ? On bascule. */
	public static void toggleTerrain(Minecraft mc) {
		if (mc.player != null) {
			ClientPlayNetworking.send(new MkNetwork.SpareTerrain(!spareTerrain(mc)));
		}
	}

	public static boolean spareTerrain(Minecraft mc) {
		return mc.player != null && Boolean.TRUE.equals(mc.player.getAttached(com.ajustor.mushoku.registry.MkAttachments.SPARE_TERRAIN));
	}

	@Override
	public void onInitializeClient() {
		ClientConfig.load();
		com.ajustor.mushoku.client.config.ModLanguage.load();
		com.ajustor.mushoku.client.particle.MagicParticle.register();
		KeyMapping.Category category = KeyMapping.Category.register(Mushoku.id("magic"));
		grimoire = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.grimoire", InputConstants.KEY_K, category));
		chant = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.chant", InputConstants.KEY_V, category));
		silent = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.silent", InputConstants.KEY_G, category));
		nextSpell = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.next_spell", InputConstants.KEY_RBRACKET,
				category));
		previousSpell = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.previous_spell",
				InputConstants.KEY_LBRACKET, category));
		wheel = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.wheel", InputConstants.KEY_Z, category));
		technique = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.technique", InputConstants.KEY_R, category));
		earthPillar = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.earth_pillar", InputConstants.KEY_H, category));
		// Épargner le terrain ou non : sans touche par défaut (le grimoire a aussi son bouton).
		spareTerrain = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mushoku.spare_terrain", InputConstants.UNKNOWN.getValue(), category));

		EntityRendererRegistry.register(MkEntities.SPELL_PROJECTILE, NoopRenderer::new);
		EntityRendererRegistry.register(MkEntities.DUNGEON_PORTAL, NoopRenderer::new);
		com.ajustor.mushoku.client.portal.PortalRenderer.register();
		ClientPlayNetworking.registerGlobalReceiver(com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity.View.TYPE,
				(payload, context) -> com.ajustor.mushoku.client.portal.PortalViews.receive(payload.entity(), payload.snapshot()));
		ClientPlayNetworking.registerGlobalReceiver(com.ajustor.mushoku.dungeon.portal.RemoteChunks.Chunk.TYPE,
				(payload, context) -> com.ajustor.mushoku.client.portal.RemoteLevels.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity.Crossing.TYPE,
				(payload, context) -> com.ajustor.mushoku.client.portal.PortalTransition.announce(payload.color()));
		for (NovelCharacter c : NovelCharacter.values()) {
			ModelLayerRegistry.registerModelLayer(CharacterModels.layer(c), () -> CharacterModels.create(c));
			EntityRendererRegistry.register(MkCharacters.type(c), context -> new CharacterRenderer(context, c));
		}
		if (com.ajustor.mushoku.compat.create.CreateCompat.loaded()) {
			com.ajustor.mushoku.client.compat.create.CreateClient.register();
		}
		if (com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.loaded()) {
			com.ajustor.mushoku.client.compat.HearthbornClientCompat.register(() -> pendingRaceScreen);
		}
		// L'apparence de la race, ajoutée au rendu des joueurs.
		for (com.ajustor.mushoku.race.Race race : com.ajustor.mushoku.race.Race.values()) {
			if (race != com.ajustor.mushoku.race.Race.HUMAN) {
				ModelLayerRegistry.registerModelLayer(com.ajustor.mushoku.client.race.RaceLayer.layer(race),
						() -> com.ajustor.mushoku.client.race.RaceLayer.create(race));
			}
		}
		net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback.EVENT.register(
				(entityType, renderer, helper, context) -> {
					if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
						helper.register(new com.ajustor.mushoku.client.race.RaceLayer(avatar, context.getModelSet()));
					}
				});
		for (com.ajustor.mushoku.monster.Beast b : com.ajustor.mushoku.monster.Beast.values()) {
			ModelLayerRegistry.registerModelLayer(com.ajustor.mushoku.client.monster.MonsterModels.layer(b),
					() -> com.ajustor.mushoku.client.monster.MonsterModels.create(b));
			EntityRendererRegistry.register(com.ajustor.mushoku.registry.MkBeasts.type(b),
					context -> new com.ajustor.mushoku.client.monster.MonsterRenderer(context, b));
		}
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Mushoku.id("magic"), MagicHud::extract);
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Mushoku.id("flash"), ScreenFlash::extract);
		HudElementRegistry.addLast(Mushoku.id("portal_transition"), com.ajustor.mushoku.client.portal.PortalTransition::extract);
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Mushoku.id("charge"), ChargeHud::extract);

		ClientTickEvents.END_CLIENT_TICK.register(MushokuClient::tick);
		ClientTickEvents.END_CLIENT_TICK.register(com.ajustor.mushoku.client.portal.PortalTransition::tick);
		// Le modèle vocal se charge dès l'entrée dans le monde, en arrière-plan : plus de gel au premier sort.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			if (ClientConfig.get().voice) {
				com.ajustor.mushoku.client.voice.VoiceRecognizer.preload(ChantController.voiceLang());
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			com.ajustor.mushoku.client.portal.PortalViews.clear();
			com.ajustor.mushoku.client.portal.RemoteLevels.clear();
			ChantController.end();
			ChantController.checkRelease(false, false);
			VoiceRecognizer.stop();
		});

		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.OpenRaceScreen.TYPE,
				(payload, context) -> pendingRaceScreen = true);
		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.SpellImpact.TYPE,
				(payload, context) -> {
					CameraShake.add(payload.strength());
					ScreenFlash.add(payload.color(), payload.flash());
					ScreenFlash.dim(payload.dim());
				});
		WorldFxRenderer.register();
		com.ajustor.mushoku.client.fx.CircleRenderer.register();
		// Les traités de magie s'ouvrent dans le lecteur de livres du jeu.
		com.ajustor.mushoku.item.TheoryBookItem.opener = theory -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(
				new net.minecraft.client.gui.screens.inventory.BookViewScreen(
						new net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess(theory.pages())));
		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.OpenGuild.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof com.ajustor.mushoku.client.screen.GuildScreen screen) {
				screen.update(payload.offers());
			} else {
				context.client().gui.setScreen(new com.ajustor.mushoku.client.screen.GuildScreen(payload.offers()));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.WorldFx.TYPE,
				(payload, context) -> WorldFxRenderer.receive(payload));
		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.ChargeStatus.TYPE,
				(payload, context) -> ChargeHud.update(payload.formed(), payload.charge(), payload.color()));
		ClientPlayNetworking.registerGlobalReceiver(MkNetwork.CreateResult.TYPE, (payload, context) -> {
			if (context.client().gui.screen() instanceof SpellCreatorScreen screen) {
				screen.result(payload.success(), payload.message());
			} else if (context.client().player != null) {
				context.client().player.sendSystemMessage(payload.message());
			}
		});

		// Le sort d'un parchemin, et s'il est à la portée du lecteur.
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!stack.is(MkItems.SPELL_SCROLL) && !stack.is(MkItems.SPELL_TOME)) {
				return;
			}
			String author = stack.get(com.ajustor.mushoku.registry.MkComponents.SCROLL_AUTHOR);
			if (author != null) {
				lines.add(1, Component.translatable("scroll.mushoku.author", author).withStyle(ChatFormatting.DARK_GRAY,
						ChatFormatting.ITALIC));
			}
			com.ajustor.mushoku.magic.CustomSpell custom = stack.get(com.ajustor.mushoku.registry.MkComponents.SCROLL_CUSTOM);
			if (custom != null) {
				var spell = custom.toSpell();
				lines.add(1, spell.displayName().copy().withColor(spell.element().color()));
				lines.add(2, Component.translatable("grimoire.mushoku.school", spell.element().displayName(),
						spell.rank().displayName()).withStyle(ChatFormatting.GRAY));
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					MagicData data = MagicState.get(mc.player);
					if (data.knowsCustom(custom)) {
						lines.add(3, Component.translatable("learn.mushoku.known").withStyle(ChatFormatting.DARK_GREEN));
					} else {
						SpellBookItem.missingPrerequisite(data, spell).ifPresent(missing ->
								lines.add(3, missing.copy().withStyle(ChatFormatting.RED)));
					}
				}
				return;
			}
			if (stack.is(MkItems.SPELL_TOME)) {
				lines.add(1, Component.translatable("academy.mushoku.tome_tooltip").withStyle(ChatFormatting.DARK_GRAY,
						ChatFormatting.ITALIC));
			}
			SpellBookItem.scrollSpell(stack).ifPresent(spell -> {
				lines.add(1, spell.displayName().copy().withColor(spell.element().color()));
				lines.add(2, Component.translatable("grimoire.mushoku.school", spell.element().displayName(),
						spell.rank().displayName()).withStyle(ChatFormatting.GRAY));
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					MagicData data = MagicState.get(mc.player);
					if (data.learned().contains(spell.id())) {
						lines.add(3, Component.translatable("learn.mushoku.known").withStyle(ChatFormatting.DARK_GREEN));
					} else {
						SpellBookItem.missingPrerequisite(data, spell).ifPresent(missing ->
								lines.add(3, missing.copy().withStyle(ChatFormatting.RED)));
					}
				}
			});
		});
	}

	private static void tick(Minecraft mc) {
		CameraShake.tick();
		ScreenFlash.tick();
		if (mc.player == null) {
			return;
		}
		if (pendingRaceScreen && mc.gui.screen() == null) {
			pendingRaceScreen = false;
			mc.gui.setScreen(new RaceScreen());
		}
		while (grimoire.consumeClick()) {
			mc.gui.setScreen(new GrimoireScreen());
		}
		while (silent.consumeClick()) {
			ChantController.castSilently();
		}
		while (nextSpell.consumeClick()) {
			cycle(mc, 1);
		}
		while (previousSpell.consumeClick()) {
			cycle(mc, -1);
		}
		// La roue de choix rapide : pas pendant une incantation.
		while (wheel.consumeClick()) {
			if (mc.gui.screen() == null && !ChantController.active() && !ChantController.holding()) {
				mc.gui.setScreen(new com.ajustor.mushoku.client.wheel.SpellWheelScreen(wheel));
			}
		}
		while (technique.consumeClick()) {
			if (mc.gui.screen() == null) {
				ClientPlayNetworking.send(new MkNetwork.UseTechnique());
			}
		}
		while (spareTerrain.consumeClick()) {
			toggleTerrain(mc);
		}
		while (earthPillar.consumeClick()) {
			if (mc.gui.screen() == null) {
				ClientPlayNetworking.send(new MkNetwork.RaisePillar());
			}
		}
		// L'incantation se dit tant que la touche est tenue, et seulement en jeu (pas dans un écran).
		boolean held = chant.isDown() && mc.gui.screen() == null;
		// Un sort lancé se maintient tant que sa touche reste tenue.
		ChantController.checkRelease(held, silent.isDown() && mc.gui.screen() == null);
		if (held && !ChantController.active() && !ChantController.holding()) {
			ChantController.begin();
		} else if (!held && ChantController.active()) {
			ChantController.end();
		}
		ChantController.tick();
	}

	private static void cycle(Minecraft mc, int direction) {
		MagicData data = MagicState.get(mc.player);
		List<Spell> spells = data.knownSpells();
		if (spells.isEmpty()) {
			return;
		}
		int index = 0;
		for (int i = 0; i < spells.size(); i++) {
			if (spells.get(i).id().equals(data.selected())) {
				index = i;
			}
		}
		Spell next = spells.get(Math.floorMod(index + direction, spells.size()));
		ClientPlayNetworking.send(new MkNetwork.SelectSpell(next.id()));
		mc.player.sendOverlayMessage(next.displayName().copy().withColor(next.element().color()));
	}
}
