package com.revalclan.cosmetics;

import java.awt.Color;

/** Small, flat palettes keep the effects legible beside OSRS models. */
final class EffectPalette {
	final Color main;
	final Color light;
	final Color dark;

	EffectPalette(int main, int light) {
		this(new Color(main), new Color(light));
	}

	EffectPalette(int main, int light, int dark) {
		this.main = new Color(main); this.light = new Color(light); this.dark = new Color(dark);
	}

	EffectPalette(Color main, Color light) {
		this.main = new Color(main.getRGB());
		this.light = new Color(light.getRGB());
		this.dark = new Color(main.getRed() / 3, main.getGreen() / 3, main.getBlue() / 3);
	}

	static EffectPalette custom(Color color) {
		return new EffectPalette(color, new Color((color.getRed() + 255) / 2,
			(color.getGreen() + 255) / 2, (color.getBlue() + 255) / 2));
	}
}
