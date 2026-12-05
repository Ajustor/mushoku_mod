package com.ajustor.mushoku.client.character;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** L'état de rendu d'un personnage du roman. */
public class CharacterRenderState extends HumanoidRenderState {
	/** De 0 à 1 : à quel point il est en train d'incanter (bras levés). */
	public float casting;
	/** Un décalage propre à chaque entité, pour que deux personnages ne bougent pas en même temps. */
	public float phase;
}
