package com.revalclan.cosmetics;

public enum CapeStyle {
	EMBER_HEM("Ember hem"), SOUL_VEIL("Soul veil"), GILDED_STITCH("Gilded stitch"),
	ASH_FALL("Ash fall"), FROST_FRAY("Frost fray"), FIREFLIES("Firefly hem");
	private final String label;
	CapeStyle(String label) { this.label = label; }
	@Override public String toString() { return label; }
}
