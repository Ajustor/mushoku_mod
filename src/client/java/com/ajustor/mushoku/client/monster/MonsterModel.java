package com.ajustor.mushoku.client.monster;

import com.ajustor.mushoku.client.character.CharacterModels;
import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * Le modèle d'un monstre, animé par le nom de ses os (voir tools/monsters.py) : la tête suit le regard, les pattes
 * marchent en diagonale, la queue balance, la mâchoire s'ouvre pour mordre ou cracher, les cous de l'hydre ondulent
 * et disparaissent quand on les tranche, la tortue rentre tête et pattes dans sa carapace.
 */
public class MonsterModel extends EntityModel<MonsterRenderState> {
	/** L'ordre où l'hydre perd ses têtes : d'abord les bords, la tête du milieu en dernier. */
	private static final int[] HEAD_ORDER = {4, 3, 5, 2, 6, 1, 7, 0, 8};

	private final Map<String, ModelPart> parts = new HashMap<>();
	private final Beast beast;

	public MonsterModel(ModelPart root, Beast beast) {
		super(root);
		this.beast = beast;
		for (CharacterModels.Bone bone : MonsterModels.bones(beast)) {
			ModelPart part = root;
			for (String step : bone.path()) {
				part = part.getChild(step);
			}
			parts.put(bone.name(), part);
		}
	}

	private ModelPart part(String name) {
		return parts.get(name);
	}

	@Override
	public void setupAnim(MonsterRenderState state) {
		super.setupAnim(state);
		float t = state.ageInTicks + state.phase;
		float walk = Math.min(1, state.walkAnimationSpeed);
		float stride = state.walkAnimationPos * 0.6662f;

		ModelPart head = part("head");
		if (head != null) {
			head.yRot += state.yRot * Mth.DEG_TO_RAD;
			head.xRot += state.xRot * Mth.DEG_TO_RAD - state.attack * 0.4f;
		}
		ModelPart jaw = part("jaw");
		if (jaw != null) {
			jaw.xRot += Math.max(state.spit, Mth.sin(state.attack * Mth.PI)) * 0.7f + Mth.sin(t * 0.1f) * 0.03f;
		}
		for (String end : new String[] {"front", "back"}) {
			for (String side : new String[] {"right", "left"}) {
				ModelPart leg = part("leg_" + end + "_" + side);
				if (leg == null) {
					continue;
				}
				boolean diagonal = end.equals("front") == side.equals("right");
				leg.xRot += Mth.cos(stride + (diagonal ? 0 : Mth.PI)) * 1.2f * walk;
				leg.visible = !state.shell;
			}
		}
		// Les bipèdes (gobelins, tréant, ogre) : jambes et bras alternent ; le bras droit, qui porte l'arme,
		// frappe de haut en bas ; l'archer tend son arc et le chaman lève son bâton quand ils attaquent.
		ModelPart legRight = part("leg_right"), legLeft = part("leg_left");
		if (legRight != null && legLeft != null) {
			float swing = beast == Beast.TREANT ? 0.6f : 1.2f;
			legRight.xRot += Mth.cos(stride) * swing * walk;
			legLeft.xRot += Mth.cos(stride + Mth.PI) * swing * walk;
		}
		ModelPart armRight = part("arm_right"), armLeft = part("arm_left");
		if (armRight != null && armLeft != null) {
			float sway = Mth.sin(t * 0.067f) * 0.05f;
			armRight.xRot += Mth.cos(stride + Mth.PI) * 0.8f * walk + sway;
			armLeft.xRot += Mth.cos(stride) * 0.8f * walk - sway;
			armRight.zRot += 0.06f;
			armLeft.zRot -= 0.06f;
			float strike = Mth.sin(state.attack * Mth.PI);
			armRight.xRot -= strike * 1.9f;
			if (beast == Beast.TREANT) {
				armLeft.xRot -= strike * 1.9f;
			}
			if (state.spit > 0) {
				float aim = Math.min(1, state.spit / 6f);
				if (beast == Beast.GOBLIN_ARCHER) {
					armRight.xRot = Mth.lerp(aim, armRight.xRot, -Mth.HALF_PI + state.xRot * Mth.DEG_TO_RAD);
					armRight.yRot = Mth.lerp(aim, armRight.yRot, -0.1f);
					armLeft.xRot = Mth.lerp(aim, armLeft.xRot, -Mth.HALF_PI + state.xRot * Mth.DEG_TO_RAD);
					armLeft.yRot = Mth.lerp(aim, armLeft.yRot, 0.6f);
				} else {
					armRight.xRot = Mth.lerp(aim, armRight.xRot, -2.6f);
				}
			}
		}
		ModelPart tail = part("tail");
		if (tail != null) {
			tail.yRot += Mth.sin(t * (0.1f + walk * 0.3f)) * (0.15f + walk * 0.2f);
			tail.xRot += Mth.sin(t * 0.06f) * 0.05f;
			tail.visible = !state.shell;
		}
		ModelPart tip = part("tail_tip");
		if (tip != null) {
			tip.yRot += Mth.sin(t * 0.1f - 0.8f) * 0.25f;
		}
		for (String ear : new String[] {"ear_right", "ear_left"}) {
			ModelPart p = part(ear);
			if (p != null) {
				p.xRot += Mth.sin(t * 0.13f + ear.length()) * 0.05f;
			}
		}
		if (beast == Beast.ROCK_TURTLE && state.shell) {
			// Tête et pattes rentrées : la carapace se pose au sol.
			head.visible = false;
			part("shell").y += 6;
			part("belly").y += 6;
		} else if (head != null) {
			head.visible = true;
		}
		if (beast == Beast.MANATITE_HYDRA) {
			for (int k = 0; k < BeastEntity.HYDRA_HEADS; k++) {
				int i = HEAD_ORDER[k];
				ModelPart neck = part("neck_" + i);
				neck.visible = k < state.heads;
				neck.zRot += Mth.sin(t * 0.05f + i * 1.3f) * 0.07f;
				neck.xRot += Mth.sin(t * 0.07f + i * 0.7f) * 0.06f + state.attack * 0.5f;
				ModelPart h = part("head_" + i);
				h.xRot += Mth.sin(t * 0.09f + i) * 0.08f - state.attack * 0.3f;
				h.yRot += state.yRot * Mth.DEG_TO_RAD * 0.5f;
			}
		}
	}
}
