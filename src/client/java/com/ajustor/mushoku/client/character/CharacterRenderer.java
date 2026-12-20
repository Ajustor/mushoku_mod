package com.ajustor.mushoku.client.character;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

/** Le rendu d'un personnage du roman, avec son modèle, sa texture et sa taille. */
public class CharacterRenderer extends HumanoidMobRenderer<CharacterEntity, CharacterRenderState, CharacterModel> {
	private final NovelCharacter character;
	private final Identifier texture;

	public CharacterRenderer(EntityRendererProvider.Context context, NovelCharacter character) {
		super(context, new CharacterModel(context.bakeLayer(CharacterModels.layer(character)), character), 0.5f * character.scale());
		this.character = character;
		this.texture = Mushoku.id("textures/entity/character/" + character.id() + ".png");
		if (com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.loaded()) {
			// Avec Hearthborn : le ventre d'une compagne qui attend un enfant, peint avec sa texture.
			var size = CharacterModels.read(character).getAsJsonArray("texture");
			addLayer(com.ajustor.mushoku.client.compat.HearthbornClientCompat.bellyLayer(this, size.get(0).getAsInt(),
					size.get(1).getAsInt()));
		}
	}

	@Override
	public CharacterRenderState createRenderState() {
		return new CharacterRenderState();
	}

	@Override
	public void extractRenderState(CharacterEntity entity, CharacterRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		int ticks = entity.castingTicks();
		state.casting = ticks <= 0 ? 0 : Math.min(1, (ticks - partialTick + 1) / 4f);
		state.phase = (entity.getId() * 37) % 200;
		if (com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.loaded()) {
			com.ajustor.mushoku.client.compat.HearthbornClientCompat.extractBelly(entity, state);
		}
	}

	@Override
	public Identifier getTextureLocation(CharacterRenderState state) {
		return texture;
	}

	@Override
	protected void scale(CharacterRenderState state, PoseStack poseStack) {
		poseStack.scale(character.scale(), character.scale(), character.scale());
	}
}
