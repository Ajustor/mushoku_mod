package com.ajustor.mushoku.client.character;

import com.ajustor.mushoku.character.NovelCharacter;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Le modèle d'un personnage : le corps humanoïde du jeu (marche, regard, coups) plus des animations
 * procédurales sur les os nommés par convention dans tools/characters.py — tresses et cheveux
 * (braid*, hair*), queue (tail), jupe et robe (skirt*), chapeau (hat_tip, hat_point), cape (cape*), oreilles (ear*),
 * bras en plus (extra_arm*).
 * Les os finissant par _right / _left bougent en miroir.
 */
public class CharacterModel extends HumanoidModel<CharacterRenderState> {
	private static final Set<String> HUMANOID = Set.of("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg");

	private record Extra(ModelPart part, String name, float side) {
	}

	private final List<Extra> extras = new ArrayList<>();

	public CharacterModel(ModelPart root, NovelCharacter character) {
		super(root);
		for (CharacterModels.Bone bone : CharacterModels.bones(character)) {
			if (HUMANOID.contains(bone.name())) {
				continue;
			}
			ModelPart part = root;
			for (String step : bone.path()) {
				part = part.getChild(step);
			}
			float side = bone.name().endsWith("_right") ? -1 : bone.name().endsWith("_left") ? 1 : 0;
			extras.add(new Extra(part, bone.name(), side));
		}
	}

	@Override
	public void setupAnim(CharacterRenderState state) {
		super.setupAnim(state);
		float t = state.ageInTicks + state.phase;
		float walk = Math.min(1, state.walkAnimationSpeed);
		float stride = state.walkAnimationPos * 0.6662f;

		// Respiration : le buste se soulève, les bras s'écartent un peu.
		float breath = Mth.sin(t * 0.08f);
		rightArm.zRot += breath * 0.03f + 0.03f;
		leftArm.zRot -= breath * 0.03f + 0.03f;
		head.xRot += breath * 0.02f;

		// Incantation : les deux bras levés vers l'avant, tendus vers la cible.
		if (state.casting > 0) {
			float c = state.casting;
			float shake = Mth.sin(t * 1.3f) * 0.05f;
			rightArm.xRot = Mth.lerp(c, rightArm.xRot, -2.1f + shake);
			rightArm.yRot = Mth.lerp(c, rightArm.yRot, -0.25f);
			rightArm.zRot = Mth.lerp(c, rightArm.zRot, 0);
			leftArm.xRot = Mth.lerp(c, leftArm.xRot, -1.9f - shake);
			leftArm.yRot = Mth.lerp(c, leftArm.yRot, 0.35f);
			leftArm.zRot = Mth.lerp(c, leftArm.zRot, 0);
		}

		for (Extra e : extras) {
			ModelPart part = e.part;
			String name = e.name;
			if (name.startsWith("extra_arm")) {
				// Les bras en plus (Badigadi) reprennent le balancement des vrais bras, décalé d'une paire à l'autre.
				ModelPart arm = e.side < 0 ? rightArm : leftArm;
				float lag = name.contains("_2_") ? 0.6f : 0.3f;
				part.xRot += arm.xRot * (1 - lag) + Mth.sin(t * 0.07f + lag * 5) * 0.06f;
				part.zRot += e.side * Mth.sin(t * 0.05f + lag * 3) * 0.05f;
			} else if (name.equals("tail")) {
				// La queue ondule toujours, plus vite en courant.
				part.zRot += Mth.sin(t * (0.08f + walk * 0.2f)) * (0.18f + walk * 0.12f);
				part.xRot += Mth.sin(t * 0.05f) * 0.06f - walk * 0.15f;
			} else if (name.endsWith("_bun") || name.equals("hair_top") || name.startsWith("horn")) {
				continue;
			} else if (name.startsWith("braid") || name.startsWith("hair")) {
				// Les tresses traînent derrière à la marche et se balancent doucement.
				part.xRot += walk * 0.35f + Mth.cos(stride) * walk * 0.15f + Mth.sin(t * 0.06f) * 0.04f;
				part.zRot += e.side * (Mth.sin(t * 0.05f + e.side) * 0.05f + walk * 0.08f) + Mth.sin(stride) * walk * 0.06f;
			} else if (name.startsWith("skirt")) {
				// La robe suit les jambes et ondule.
				part.xRot += Mth.cos(stride) * walk * 0.12f + walk * 0.05f;
				part.zRot += Mth.sin(stride) * walk * 0.05f + Mth.sin(t * 0.07f) * 0.015f;
			} else if (name.equals("hat_tip") || name.equals("hat_point")) {
				// La pointe du chapeau rebondit à chaque pas.
				part.xRot += Mth.sin(stride * 2) * walk * 0.12f + Mth.sin(t * 0.09f) * 0.03f;
				part.zRot += Mth.cos(stride) * walk * 0.06f;
			} else if (name.startsWith("cape")) {
				// La cape flotte derrière, plus fort en courant.
				part.xRot += walk * 0.6f + Mth.sin(t * 0.25f) * (0.05f + walk * 0.1f);
			} else if (name.startsWith("ear")) {
				part.zRot += e.side * Mth.sin(t * 0.11f) * 0.04f;
			}
		}
	}
}
