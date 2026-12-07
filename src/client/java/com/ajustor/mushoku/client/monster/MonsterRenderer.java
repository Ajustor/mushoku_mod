package com.ajustor.mushoku.client.monster;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/** Le rendu d'un monstre : son modèle de tools/monsters.py, agrandi à sa taille. */
public class MonsterRenderer extends MobRenderer<BeastEntity, MonsterRenderState, MonsterModel> {
	private final Beast beast;
	private final Identifier texture;

	public MonsterRenderer(EntityRendererProvider.Context context, Beast beast) {
		super(context, new MonsterModel(context.bakeLayer(MonsterModels.layer(beast)), beast), 0.35f * beast.width());
		this.beast = beast;
		this.texture = Mushoku.id("textures/entity/monster/" + beast.id() + ".png");
	}

	@Override
	public MonsterRenderState createRenderState() {
		return new MonsterRenderState();
	}

	@Override
	public void extractRenderState(BeastEntity entity, MonsterRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.heads = entity.heads();
		state.shell = entity.inShell();
		state.spit = Math.min(1, entity.spitTicks() / 4f);
		state.attack = entity.getSwingAnimation(partialTick);
		state.phase = (entity.getId() * 37) % 200;
	}

	@Override
	public Identifier getTextureLocation(MonsterRenderState state) {
		return texture;
	}

	@Override
	protected void scale(MonsterRenderState state, PoseStack poseStack) {
		poseStack.scale(beast.scale(), beast.scale(), beast.scale());
	}
}
