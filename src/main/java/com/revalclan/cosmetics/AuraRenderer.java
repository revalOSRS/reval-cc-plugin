package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import static com.revalclan.cosmetics.FxDraw.*;

/** Distinct silhouettes: a circle, a seal, a crown and a helix must not read as the same effect. */
final class AuraRenderer {
	void render(Graphics2D g, EffectAnchor a, AuraStyle style, EffectTheme theme, RevalClanConfig config,
				double seconds, boolean pet) {
		if (style == AuraStyle.OFF) { return; }
		double r = a.radius(config.fxAuraRadius(), pet);
		double lift = clamp(config.fxAuraHeight(), -80, 100);
		double t = seconds * clamp(config.fxAuraSpeed(), 0, 200) / 100.0;
		double opacity = clamp(config.fxAuraOpacity(), 10, 100) / 100.0;
		int count = clamp(config.fxAuraDensity(), 4, 32);
		EffectPalette palette = theme.palette();
		Surface floor = (x, y) -> a.at(x, y, 3 + lift);
		g.setStroke(new BasicStroke((float) Math.max(1, a.scale)));
		g.setColor(alpha(palette.main, opacity));
		switch (style) {
			case RUNE_RING:
				ring(g, floor, r, t * .2, 32);
				for (int i = 0; i < 6; i++) {
					double angle = TAU * i / 6 + t * .2;
					double x = Math.cos(angle) * r, y = Math.sin(angle) * r;
					g.setColor(alpha(palette.light, opacity));
					rune(g, (u, v) -> floor.at(x + u, y + v), 6, i);
				}
				break;
			case RUNIC_SEAL:
				for (int i = 0; i < 6; i++) {
					double angle = TAU * i / 6 + t * .08;
					line(g, floor.at(Math.cos(angle) * r, Math.sin(angle) * r),
						floor.at(Math.cos(angle + TAU / 3) * r, Math.sin(angle + TAU / 3) * r));
				}
				g.setColor(alpha(palette.light, opacity * .7));
				ring(g, floor, r * .7, -t * .08, 12);
				rune(g, floor, r * .22, 3);
				break;
			case HALO:
				Surface halo = (x, y) -> a.at(x, y, a.height + 16 + lift);
				ring(g, halo, r * .48, 0, 24);
				for (int i = 0; i < 5; i++) {
					double angle = i * TAU / 5 + t * .45;
					glyph(g, halo.at(Math.cos(angle) * r * .48, Math.sin(angle) * r * .48),
						EffectTheme.Glyph.STAR, palette, a.scale * 2, opacity, i);
				}
				break;
			case ORBIT:
			case SPIRIT_GUARD:
				for (int orb = 0; orb < 3; orb++) {
					for (int tail = Math.max(3, count / 3); tail >= 0; tail--) {
						double angle = orb * TAU / 3 + t * .9 - tail * .10;
						double height = a.height * (.5 + .18 * Math.sin(angle * 2)) + lift;
						glyph(g, a.at(Math.cos(angle) * r, Math.sin(angle) * r, height),
							style == AuraStyle.SPIRIT_GUARD && tail == 0 ? EffectTheme.Glyph.SKULL : theme.glyph,
							palette, a.scale * (tail == 0 ? 4 : 1.5), opacity / (1 + tail * .5), angle);
					}
				}
				break;
			case CRYSTAL_CROWN:
				for (int i = 0; i < 7; i++) {
					double angle = TAU * i / 7 + t * .25;
					double h = a.height * .72 + 8 * Math.sin(t * 1.3 + i) + lift;
					glyph(g, a.at(Math.cos(angle) * r * .8, Math.sin(angle) * r * .8, h),
						EffectTheme.Glyph.SHARD, palette, a.scale * (i % 2 == 0 ? 5 : 3), opacity, i);
				}
				break;
			case TIDAL_RINGS:
				for (int i = 0; i < 3; i++) {
					double life = fraction(t * .4 + i / 3.0);
					g.setColor(alpha(i == 0 ? palette.light : palette.main, opacity * (1 - life)));
					ring(g, floor, r * (.15 + life * .85), t * .1, 24);
				}
				break;
			case STORM_ARCS:
				for (int arc = 0; arc < 3; arc++) {
					double rot = arc * TAU / 3 + t * .25;
					g.setColor(alpha(arc == 0 ? palette.light : palette.main, opacity * .75));
					for (int i = 0; i < 9; i++) {
						double u = i / 9.0, v = (i + 1) / 9.0;
						double jag = i % 2 == 0 ? 5 : -5;
						line(g, a.at(Math.cos(rot) * (r + jag), Math.sin(rot) * (r + jag), 5 + u * a.height + lift),
							a.at(Math.cos(rot + .18) * (r - jag), Math.sin(rot + .18) * (r - jag), 5 + v * a.height + lift));
					}
				}
				break;
			case ECLIPSE:
				for (int band = 0; band < 2; band++) {
					g.setColor(alpha(band == 0 ? palette.main : palette.light, opacity * (band == 0 ? .8 : .4)));
					for (int i = 0; i < 25; i++) {
						double angle = -.6 + i * Math.PI * 1.5 / 25 + Math.sin(t * .4) * .2;
						double next = angle + Math.PI * 1.5 / 25;
						line(g, a.at(Math.sin(angle) * (r + band * 4), -r * .65, a.height * (.5 + .48 * Math.cos(angle)) + lift),
							a.at(Math.sin(next) * (r + band * 4), -r * .65, a.height * (.5 + .48 * Math.cos(next)) + lift));
					}
				}
				break;
			default:
				int particles = style == AuraStyle.DUST_DEVIL ? count * 3 : count;
				for (int i = 0; i < particles; i++) {
					double life = fraction(t * .36 + i * .6180339887);
					double angle = i * 2.39996 + t;
					double radius = r, h = life * a.height;
					EffectTheme.Glyph shape = theme.glyph;
					if (style == AuraStyle.TWIN_SPIRAL) {
						life = (i % Math.max(2, count / 2)) / (double) Math.max(2, count / 2);
						angle = life * TAU * 1.3 + t + (i >= count / 2 ? Math.PI : 0);
						h = life * a.height;
					} else if (style == AuraStyle.LEAF_VORTEX) {
						shape = EffectTheme.Glyph.LEAF; radius = r * (.4 + life * .6); angle += life * 5;
					} else if (style == AuraStyle.DUST_DEVIL) {
						shape = EffectTheme.Glyph.SAND; radius = r * (.2 + life * .8); angle += life * 12; h *= .7;
					} else if (style == AuraStyle.MIASMA_CLOUD) {
						shape = EffectTheme.Glyph.SMOKE; radius = r * (.2 + life * .8); h = 12 + life * 25;
					}
					glyph(g, a.at(Math.cos(angle) * radius, Math.sin(angle) * radius, h + lift), shape,
						palette, a.scale * (style == AuraStyle.MIASMA_CLOUD ? 5 : 2.5),
						opacity * (.25 + .75 * Math.sin(life * Math.PI)), angle);
				}
				break;
		}
	}
}
