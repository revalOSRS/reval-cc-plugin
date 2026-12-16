package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Point;
import java.awt.Graphics2D;
import static com.revalclan.cosmetics.FxDraw.*;

/** The four energetic blade styles have their own envelope; liquid drips retain their original rendering. */
final class WeaponAuraRenderer {
	static boolean handles(WeaponStyle style) {
		return style == WeaponStyle.EMBER_EDGE || style == WeaponStyle.EDGE_GLINT
			|| style == WeaponStyle.SOUL_TETHER || style == WeaponStyle.LIGHTNING_COIL;
	}

	void render(Graphics2D g, EffectAnchor a, GearPoint[] edge, RevalClanConfig c, EffectPalette p,
		WeaponStyle style, double strength, double size, double time) {
		double width = clamp(c.fxWeaponAuraWidth(), 0, 24) * size;
		strength *= 1.2;
		switch (style) {
			case EMBER_EDGE: embers(g, a, edge, p, strength, size, width, time); break;
			case EDGE_GLINT: glint(g, a, edge, p, strength, size, width, time); break;
			case SOUL_TETHER: souls(g, a, edge, p, strength, size, width, time); break;
			case LIGHTNING_COIL: lightning(g, a, edge, p, strength, size, width, time); break;
			default: break;
		}
	}

	private void embers(Graphics2D g, EffectAnchor a, GearPoint[] edge, EffectPalette p,
		double strength, double size, double width, double time) {
		GearGlow.path(g, GearGlow.project(a.client, edge), p, strength * (.8 + .2 * Math.sin(time * 7)), width, size * 1.5);
		for (int i = 0; i < 14; i++) {
			double t = i / 13.0, phase = fraction(time * 1.3 + i * .618);
			GearPoint root = GearEffectState.along(edge, t);
			GearPoint tip = root.offset(Math.sin(i * 2.4 + time * 3) * phase * 7, Math.cos(i) * phase * 4, -4 - phase * 23);
			Point bottom = root.project(a.client), top = tip.project(a.client);
			if (bottom == null || top == null) { continue; }
			int flameWidth = Math.max(2, (int) Math.round(size * (2.5 - phase)));
			double fade = strength * (1 - phase * .65);
			g.setColor(alpha(p.main, fade * .65));
			GearGlow.polygon(g, new Point(bottom.getX() - flameWidth, bottom.getY()), new Point(bottom.getX() + flameWidth, bottom.getY()), top);
			g.setColor(alpha(p.light, fade * .8));
			GearGlow.polygon(g, new Point(bottom.getX() - 1, bottom.getY()), new Point(bottom.getX() + 1, bottom.getY()),
				new Point((bottom.getX() + top.getX()) / 2, (bottom.getY() + top.getY()) / 2));
			if (i % 3 == 0) { GearGlow.spark(g, top, p, fade, size * .8); }
		}
	}

	private void glint(Graphics2D g, EffectAnchor a, GearPoint[] edge, EffectPalette p,
		double strength, double size, double width, double time) {
		GearGlow.path(g, GearGlow.project(a.client, edge), p, strength * .32, width * .55, size);
		double t = fraction(time * .6), pulse = .45 + .55 * Math.sin(t * Math.PI);
		GearPoint[] sweep = new GearPoint[9];
		for (int i = 0; i < sweep.length; i++) {
			sweep[i] = GearEffectState.along(edge, Math.max(0, t - .28 + i * .035));
		}
		GearGlow.path(g, GearGlow.project(a.client, sweep), p, strength * pulse, width, size * 1.7);
		Point center = GearEffectState.along(edge, t).project(a.client);
		GearGlow.spark(g, center, p, strength * pulse * 1.35, size * 2);
		if (center != null) {
			int ray = Math.max(3, (int) Math.round(size * 5));
			g.setColor(alpha(p.light, strength * pulse));
			g.drawLine(center.getX() - ray, center.getY(), center.getX() + ray, center.getY());
			g.drawLine(center.getX(), center.getY() - ray / 2, center.getX(), center.getY() + ray / 2);
		}
	}

	private void souls(Graphics2D g, EffectAnchor a, GearPoint[] edge, EffectPalette p,
		double strength, double size, double width, double time) {
		GearGlow.path(g, GearGlow.project(a.client, edge), p, strength * .25, width * .7, size);
		for (int strand = 0; strand < 2; strand++) {
			GearPoint[] ribbon = new GearPoint[25];
			for (int i = 0; i < ribbon.length; i++) {
				double t = i / 24.0;
				ribbon[i] = soulPoint(edge, t, time, strand);
			}
			GearGlow.path(g, GearGlow.project(a.client, ribbon), p, strength * (strand == 0 ? .95 : .65), width * .6, size * 1.5);
			for (int i = 0; i < 3; i++) {
				double t = fraction(time * .45 + i / 3.0 + strand * .16);
				GearGlow.spark(g, soulPoint(edge, t, time, strand).project(a.client), p,
					strength * (.65 + .35 * Math.sin(t * Math.PI)), size * 1.5);
			}
		}
		GearGlow.spark(g, edge[edge.length - 1].project(a.client), p, strength, size * 2);
	}

	private GearPoint soulPoint(GearPoint[] edge, double t, double time, int strand) {
		return GearGlow.around(edge, t, t * Math.PI * 2.5 - time * 2.4 + strand * Math.PI,
			Math.sin(t * Math.PI) * 14);
	}

	private void lightning(Graphics2D g, EffectAnchor a, GearPoint[] edge, EffectPalette p,
		double strength, double size, double width, double time) {
		GearPoint[] coil = new GearPoint[25];
		for (int i = 0; i < coil.length; i++) {
			double t = i / 24.0;
			coil[i] = GearGlow.around(edge, t, t * Math.PI * 5 - time * 4, Math.sin(t * Math.PI) * 7);
		}
		GearGlow.path(g, GearGlow.project(a.client, coil), p, strength * .4, width * .6, size);
		double seed = Math.floor(time * 12), power = .72 + .28 * Math.abs(Math.sin(seed * 2.7));
		GearPoint[] bolt = new GearPoint[17];
		for (int i = 0; i < bolt.length; i++) {
			double t = i / 16.0;
			bolt[i] = GearGlow.around(edge, t, seed * 1.9 + i * 2.4,
				Math.sin(t * Math.PI) * (5 + fraction(Math.sin(seed + i * 8.1) * 73) * 9));
		}
		GearGlow.path(g, GearGlow.project(a.client, bolt), p, strength * power, width, size * 1.35);
		for (int i = 4; i <= 12; i += 4) {
			double t = i / 16.0;
			GearPoint fork = GearGlow.around(edge, Math.min(1, t + .08), seed + i, 19);
			GearPoint[] branch = {bolt[i], bolt[i].mix(fork, .6).offset(0, 0, -4), fork};
			GearGlow.path(g, GearGlow.project(a.client, branch), p, strength * power * .65, width * .4, size);
			GearGlow.spark(g, fork.project(a.client), p, strength * power, size);
		}
	}
}
