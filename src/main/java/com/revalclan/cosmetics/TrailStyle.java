package com.revalclan.cosmetics;

public enum TrailStyle {
	FOOTPRINTS("Boot prints"), PAWPRINTS("Paw prints"), EMBERS("Scattered embers"),
	RUNES("Rune stamps"), RIPPLES("Water ripples"), ROOTS("Roots and leaves"),
	FRACTURES("Branching cracks"), STONES("Stone / crystal chips"),
	COMET("Comet wake"), PUDDLES("Alchemical puddles");

	private final String label;
	TrailStyle(String label) { this.label = label; }
	@Override
	public String toString() { return label; }
}
