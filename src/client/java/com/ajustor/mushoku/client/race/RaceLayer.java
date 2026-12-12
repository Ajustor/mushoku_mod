package com.ajustor.mushoku.client.race;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.client.character.CharacterModels;
import com.ajustor.mushoku.race.Race;
import com.ajustor.mushoku.registry.MkAttachments;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.EnumMap;
import java.util.Map;

/**
 * L'apparence de la race, par-dessus le skin du joueur : oreilles d'elfe, barbe de nain, oreilles et queue
 * d'homme-bête, tresses bleues de Migurd, joyau de Superd (modèles de tools/races.py). Les os du modèle sont ceux
 * du corps du joueur : les traits suivent ses mouvements. L'humain n'a rien en plus.
 */
public class RaceLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private final Map<Race, HumanoidModel<AvatarRenderState>> models = new EnumMap<>(Race.class);

	public RaceLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, EntityModelSet modelSet) {
		super(parent);
		for (Race race : Race.values()) {
			if (race != Race.HUMAN) {
				models.put(race, new HumanoidModel<>(modelSet.bakeLayer(layer(race))));
			}
		}
	}

	public static ModelLayerLocation layer(Race race) {
		return new ModelLayerLocation(Mushoku.id("race_" + race.getSerializedName()), "main");
	}

	public static LayerDefinition create(Race race) {
		return CharacterModels.create(CharacterModels.read("/assets/mushoku/race_models/" + race.getSerializedName() + ".json"));
	}

	private static Identifier texture(Race race) {
		return Mushoku.id("textures/entity/race/" + race.getSerializedName() + ".png");
	}

	/** La race d'un joueur rendu (null s'il n'en a pas encore choisi). */
	public static Race race(AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			return null;
		}
		Entity entity = mc.level.getEntity(state.id);
		return entity instanceof Player player ? player.getAttached(MkAttachments.RACE) : null;
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		// Avec Hearthborn, ce sont ses parties du corps qui portent les traits de la race.
		if (state.isInvisible || com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.loaded()) {
			return;
		}
		Race race = race(state);
		HumanoidModel<AvatarRenderState> model = race == null ? null : models.get(race);
		if (model == null) {
			return;
		}
		// Les oreilles d'elfe prennent la peau du joueur : elles sont peintes avec son skin.
		Identifier texture = race == Race.ELF ? state.skin.body().texturePath() : texture(race);
		collector.submitModel(model, state, poseStack, RenderTypes.entityCutout(texture), light,
				LivingEntityRenderer.getOverlayCoords(state, 0), state.outlineColor);
	}
}
