package com.revalclan.cosmetics;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import static com.revalclan.cosmetics.FxDraw.*;

final class WeaponParticles {
	void render(Graphics2D g, EffectAnchor a, EffectTheme theme, double t, int count, double size,
				double side, double forward, double height, double length) {
		for (int i = 0; i < count; i++) {
			double seed = i * 2.39996;
			double life = fraction(t * .9 + i * .6180339887);
			double x = side, y = forward, h = height + fraction(i * .381966) * length;
			double opacity = Math.sin(life * Math.PI) * .9;
			switch (theme.motion) {
				case FALL: x += Math.sin(seed + life) * 8; y += Math.cos(seed) * 5; h += 15 - life * 32; break;
				case SWIRL: x += Math.sin(t + seed) * (4 + life * 10); y += Math.cos(t + seed) * 9; h += life * 15; break;
				case PULSE: x += Math.sin(seed) * 6; y += Math.cos(seed) * 5; opacity *= .6 + .4 * Math.sin(t * 3 + seed); break;
				case FLICKER: x += Math.sin(seed + Math.floor(t * 8)) * 8; opacity = life < .35 ? .9 : .2; break;
				case SHIMMER: x += Math.sin(seed + t * .3) * 10; y += Math.cos(seed) * 7; h += Math.sin(t + seed) * 6; break;
				case WAVE: x += Math.sin(t * 2 + h * .07) * 8; h += Math.cos(seed + t) * 6; break;
				case DUST: x += life * Math.sin(seed) * 18; y += life * Math.cos(seed) * 18; h += Math.sin(life * Math.PI) * 18; break;
				case SPIRAL: x += Math.sin(seed + t * 2) * 9; y += Math.cos(seed + t * 2) * 9; h += life * 22; break;
				default: x += Math.sin(seed + life * 5) * (3 + life * 5); h += life * 30; break;
			}
			glyph(g, a.at(x, y, h), theme.glyph, theme.palette(), a.scale * size * (1.5 + (1 - life) * 1.6), opacity, seed + t);
		}
		if (theme == EffectTheme.STORM) {
			g.setStroke(new BasicStroke((float) Math.max(1, a.scale)));
			g.setColor(alpha(theme.core(), .65));
			for (int i = 0; i < 7; i++) {
				double offset = Math.sin(i * 17 + Math.floor(t * 7)) * 6;
				line(g, a.at(side + offset, forward, height + length * i / 7),
					a.at(side - offset, forward, height + length * (i + 1) / 7));
			}
		}
	}
}
