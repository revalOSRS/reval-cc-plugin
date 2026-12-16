package com.revalclan.cosmetics;

public enum WeaponStyle {
	AUTOMATIC("Automatic for weapon"), BLOOD_DRIP("Blood drip"), SUN_ORB("Tumeken's sun orb"),
	EDGE_GLINT("Travelling edge glint"), EMBER_EDGE("Smouldering edge"), FROST_EDGE("Frost fracture"),
	VENOM_BUBBLES("Venom beads"), SOUL_TETHER("Soul tether"), LIGHTNING_COIL("Lightning coil"),
	THEME_MOTES("Classic theme motes");
	private final String label;
	WeaponStyle(String label) { this.label = label; }
	@Override public String toString() { return label; }

	static boolean shadow(int item) { return item == 27275 || item == 27277 || item == 28547 || item == 28549; }
	WeaponStyle resolve(int item) {
		return this != AUTOMATIC ? this : shadow(item) ? SUN_ORB : item == 30955 ? BLOOD_DRIP : EDGE_GLINT;
	}
}
