package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Point;
import java.awt.Graphics2D;
import static com.revalclan.cosmetics.FxDraw.*;

/** A lit seam across the whole cape, with independent hem emissions and movement history. */
final class CapeRenderer {
	void render(Graphics2D g, EffectAnchor a, GearAttachments.Frame frame, GearEffectState state,
		RevalClanConfig c, EffectPalette p, long now, double time) {
		double strength = clamp(c.fxCapeIntensity(), 10, 100) / 100.0;
		double size = a.scale * clamp(c.fxCapeParticleSize(), 50, 250) / 100.0;
		int count = 8 + clamp(c.fxCapeDetail(), 2, 10) * 2;
		double glow = clamp(c.fxCapeGlowWidth(), 0, 20) * a.scale;
		CapeStyle style = c.fxCapeStyle();

		wake(g, a, state, c, p, now, strength, size, count / 2);
		for (GearEffectState.Wake burst : state.capeBursts) {
			double age = (now - burst.born) / 1e9;
			double duration = clamp(c.fxCapeParticleLifetime(), 300, 1600) / 1000.0;
			for (int i = 0; i < count; i++) {
				double t = i / (double) (count - 1);
				double stagger = fraction(i * .618 + burst.seed * .31) * .1;
				double life = Math.min(1, (age + stagger) / duration);
				GearPoint origin = GearEffectState.along(burst.hem, t);
				particle(g, a, origin, style, p, strength * Math.pow(1 - life, .85), size,
					life, clamp(c.fxCapeParticleReach(), 6, 50), burst.seed * 13 + i);
			}
		}

		// Light spills a little way up the cloth; both endpoints and every intervening segment glow.
		if (glow > 0) {
			for (int band = 2; band >= 1; band--) {
				double lift = clamp(c.fxCapeGlowWidth(), 0, 20) * band;
				g.setColor(alpha(p.main, strength * (band == 2 ? .1 : .2)));
				for (int i = 1; i < frame.points.length; i++) {
					GearPoint left = frame.points[i - 1], right = frame.points[i];
					GearGlow.polygon(g, left.project(a.client), right.project(a.client),
						right.offset(0, 0, -lift).project(a.client), left.offset(0, 0, -lift).project(a.client));
				}
			}
		}
		double pulse = .88 + .12 * Math.sin(time * 2.2);
		GearGlow.path(g, GearGlow.project(a.client, frame.points), p, strength * pulse, glow, Math.max(1, a.scale * 1.35));
		for (int i = 0; i < count; i++) {
			double t = i / (double) (count - 1);
			GearPoint point = GearEffectState.along(frame.points, t);
			double flicker = .65 + .35 * Math.sin(time * 4 + i * 2.3);
			if (style == CapeStyle.GILDED_STITCH) {
				if (i % 2 == 0) {
					Point[] stitch = {point.project(a.client), GearEffectState.along(frame.points, Math.min(1, t + .025)).project(a.client)};
					GearGlow.path(g, stitch, p, strength, glow * .2, a.scale * 2);
				}
			} else if (style == CapeStyle.FROST_FRAY) {
				shard(g, a, point, p, strength * flicker, size, 3 + flicker * 5, Math.sin(i));
			} else {
				GearGlow.spark(g, point.project(a.client), p, strength * flicker, size * .85);
			}
		}
		if (style == CapeStyle.GILDED_STITCH || style == CapeStyle.SOUL_VEIL) {
			for (int i = 0; i < 3; i++) {
				GearGlow.spark(g, GearEffectState.along(frame.points, fraction(time * .32 + i / 3.0)).project(a.client),
					p, strength * 1.25, size * 1.5);
			}
		}
	}

	private void wake(Graphics2D g, EffectAnchor a, GearEffectState state, RevalClanConfig c, EffectPalette p,
		long now, double strength, double size, int count) {
		GearEffectState.Wake previous = null;
		for (GearEffectState.Wake mark : state.wake) {
			double age = (now - mark.born) / 1e9, life = age / (clamp(c.fxCapeLifetime(), 200, 1600) / 1000.0);
			double fade = strength * Math.pow(Math.max(0, 1 - life), 1.3);
			if (c.fxCapeStyle() == CapeStyle.SOUL_VEIL && previous != null) {
				double oldAge = (now - previous.born) / 1e9;
				g.setColor(alpha(p.main, fade * .4));
				for (int i = 1; i < mark.hem.length; i++) {
					GearGlow.polygon(g, previous.hem[i - 1].offset(0, 0, -oldAge * 18).project(a.client),
						previous.hem[i].offset(0, 0, -oldAge * 18).project(a.client), mark.hem[i].offset(0, 0, -age * 18).project(a.client),
						mark.hem[i - 1].offset(0, 0, -age * 18).project(a.client));
				}
			}
			for (int i = 0; i < count; i++) {
				GearPoint origin = GearEffectState.along(mark.hem, i / (double) (count - 1));
				particle(g, a, origin, c.fxCapeStyle(), p, fade * .8, size * .9,
					Math.min(1, life), clamp(c.fxCapeParticleReach(), 6, 50) * .7, mark.seed * 7 + i);
			}
			previous = mark;
		}
	}

	private void particle(Graphics2D g, EffectAnchor a, GearPoint origin, CapeStyle style, EffectPalette p,
		double strength, double size, double life, double reach, int seed) {
		if (strength <= .01) { return; }
		double noise = Math.sin(seed * 2.399), drift = noise * life * 9;
		GearPoint point;
		switch (style) {
			case ASH_FALL:
				point = origin.offset(drift, life * 5, life * reach);
				g.setColor(alpha(p.main, strength));
				Point screen = point.project(a.client);
				if (screen != null) {
					int width = Math.max(1, (int) Math.round(size * 1.5));
					g.fillRect(screen.getX(), screen.getY(), width + 1, width);
					g.setColor(alpha(p.light, strength)); g.fillRect(screen.getX(), screen.getY(), width, 1);
				}
				break;
			case FROST_FRAY:
				point = origin.offset(drift, 0, life * life * reach);
				shard(g, a, point, p, strength, size, 2 + (1 - life) * 4, noise); break;
			case GILDED_STITCH:
				point = origin.offset(drift * .3, 0, -life * reach * .65);
				GearGlow.spark(g, point.project(a.client), p, strength * (.6 + .4 * Math.cos(life * 15 + seed)), size * .8); break;
			case SOUL_VEIL:
				point = origin.offset(drift * .5, Math.cos(seed) * life * 5, -life * reach);
				GearPoint tail = point.offset(-drift * .12, 0, 5 * (1 - life));
				GearGlow.path(g, new Point[]{tail.project(a.client), point.project(a.client)}, p, strength * .75, size * 1.7, size); break;
			case FIREFLIES:
				point = origin.offset(Math.sin(life * 7 + seed) * life * 11, noise * life * 10, -life * reach);
				GearGlow.spark(g, point.project(a.client), p, strength * (.55 + .45 * Math.sin(life * 12 + seed)), size); break;
			default:
				point = origin.offset(drift, Math.cos(seed * 1.7) * life * 5, -life * reach);
				GearGlow.spark(g, point.project(a.client), p, strength, size * (1 - life * .5)); break;
		}
	}

	private static void shard(Graphics2D g, EffectAnchor a, GearPoint point, EffectPalette p,
		double strength, double size, double length, double lean) {
		Point tip = point.offset(lean * length * .4, 0, length).project(a.client), base = point.project(a.client);
		if (base == null || tip == null) { return; }
		int width = Math.max(1, (int) Math.round(size));
		g.setColor(alpha(p.main, strength));
		GearGlow.polygon(g, new Point(base.getX() - width, base.getY()), new Point(base.getX() + width, base.getY()), tip);
		g.setColor(alpha(p.light, strength)); line(g, base, tip);
	}
}
