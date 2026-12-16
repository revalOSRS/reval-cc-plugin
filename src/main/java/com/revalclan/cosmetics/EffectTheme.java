package com.revalclan.cosmetics;

import java.awt.Color;

/** Each theme couples a palette, particle silhouette, motion and a suggested aura/trail. */
public enum EffectTheme {
	INFERNO("Inferno", 0xe86b25, 0xffce6b, 5, Glyph.FLAME, Motion.RISE, AuraStyle.EMBERS, TrailStyle.EMBERS),
	FROST("Frost", 0x78bfcf, 0xe4f2ec, 33, Glyph.SHARD, Motion.FALL, AuraStyle.CRYSTAL_CROWN, TrailStyle.FRACTURES),
	STORM("Storm", 0x9585bc, 0xe7dfcb, 44, Glyph.BOLT, Motion.FLICKER, AuraStyle.STORM_ARCS, TrailStyle.FRACTURES),
	SHADOW("Shadow", 0x735784, 0xba95ba, 51, Glyph.SMOKE, Motion.SWIRL, AuraStyle.ECLIPSE, TrailStyle.COMET),
	CELESTIAL("Celestial", 0xc7a24e, 0xffedb0, 10, Glyph.STAR, Motion.PULSE, AuraStyle.HALO, TrailStyle.RUNES),
	MIASMA("Miasma", 0x829c3e, 0xd2de7c, 18, Glyph.DROP, Motion.FALL, AuraStyle.MIASMA_CLOUD, TrailStyle.PUDDLES),
	BLOOD("Blood rite", 0xa33230, 0xe89069, 1, Glyph.SLASH, Motion.PULSE, AuraStyle.RUNIC_SEAL, TrailStyle.FOOTPRINTS),
	ANCIENT("Ancient rites", 0x659c96, 0xd6c48b, 29, Glyph.RUNE, Motion.PULSE, AuraStyle.RUNE_RING, TrailStyle.RUNES),
	CRYSTAL("Prifddinas crystal", 0x87b7ae, 0xdfbad9, 30, Glyph.SHARD, Motion.SHIMMER, AuraStyle.CRYSTAL_CROWN, TrailStyle.STONES),
	DRUID("Druid grove", 0x73854e, 0xb9c17c, 19, Glyph.LEAF, Motion.SWIRL, AuraStyle.LEAF_VORTEX, TrailStyle.ROOTS),
	TIDAL("Tidal", 0x497e9e, 0xa4d3c9, 35, Glyph.DROP, Motion.WAVE, AuraStyle.TIDAL_RINGS, TrailStyle.RIPPLES),
	DESERT("Desert dust", 0xb49164, 0xe8ce96, 9, Glyph.SAND, Motion.DUST, AuraStyle.DUST_DEVIL, TrailStyle.FOOTPRINTS),
	BARROWS("Barrows wight", 0x708471, 0xc0d2ae, 23, Glyph.SKULL, Motion.RISE, AuraStyle.SPIRIT_GUARD, TrailStyle.PAWPRINTS),
	COSMIC("Astral wanderer", 0x797fad, 0xdfcb8b, 40, Glyph.STAR, Motion.SPIRAL, AuraStyle.TWIN_SPIRAL, TrailStyle.COMET),
	VOLCANIC("Volcanic ash", 0x86766a, 0xe88942, 5, Glyph.CHIP, Motion.DUST, AuraStyle.EMBERS, TrailStyle.STONES);

	enum Glyph { FLAME, SHARD, BOLT, SMOKE, STAR, DROP, SLASH, RUNE, LEAF, SAND, SKULL, CHIP }
	enum Motion { RISE, FALL, SWIRL, PULSE, FLICKER, SHIMMER, WAVE, DUST, SPIRAL }

	private final String label;
	private final EffectPalette palette;
	private final int hue;
	final Glyph glyph;
	final Motion motion;
	final AuraStyle aura;
	final TrailStyle trail;

	EffectTheme(String label, int color, int core, int hue, Glyph glyph, Motion motion, AuraStyle aura, TrailStyle trail) {
		this.label = label;
		this.palette = new EffectPalette(color, core);
		this.hue = hue;
		this.glyph = glyph;
		this.motion = motion;
		this.aura = aura;
		this.trail = trail;
	}

	EffectPalette palette() { return palette; }
	public Color color() { return palette.main; }
	public Color core() { return palette.light; }
	public int hue() { return hue; }

	@Override
	public String toString() { return label; }
}
