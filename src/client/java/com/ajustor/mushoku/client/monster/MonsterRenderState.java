package com.ajustor.mushoku.client.monster;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** L'état de rendu d'un monstre de l'œuvre. */
public class MonsterRenderState extends LivingEntityRenderState {
	/** Les têtes encore debout (l'hydre). */
	public int heads;
	/** Rentrée dans sa carapace (la tortue). */
	public boolean shell;
	/** De 0 à 1 : la gueule ouverte pour cracher. */
	public float spit;
	/** L'élan du coup en cours, de 0 à 1. */
	public float attack;
	/** Un décalage propre à chaque bête, pour que deux bêtes ne bougent pas en même temps. */
	public float phase;
}
