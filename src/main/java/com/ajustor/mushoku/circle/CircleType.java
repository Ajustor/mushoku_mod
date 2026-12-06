package com.ajustor.mushoku.circle;

/**
 * Les cercles magiques qu'on trace à la craie. Comme dans le roman, un cercle fait passer le mana par une
 * figure fixe au lieu de la volonté du mage :
 * <ul>
 * <li>le cercle d'<b>amplification</b> renforce et allège les sorts lancés en son centre ;</li>
 * <li>le cercle de <b>scellement</b> garde un sort lancé en son centre, et le libère quand on le touche,
 * comme les parchemins à cercle de Rudeus ;</li>
 * <li>le cercle de <b>téléportation</b> mène à son jumeau, comme ceux des labyrinthes et des ruines.</li>
 * </ul>
 */
public enum CircleType {
	AMPLIFICATION(0xFFD35C),
	SEAL(0xFF6A7A),
	TELEPORT(0x7FE0FF);

	/** Le rayon du cercle tracé, en blocs, autour du bloc central. */
	public static final double RADIUS = 1.5;

	private final int color;

	CircleType(int color) {
		this.color = color;
	}

	public int color() {
		return color;
	}

	public String id() {
		return name().toLowerCase() + "_circle";
	}
}
