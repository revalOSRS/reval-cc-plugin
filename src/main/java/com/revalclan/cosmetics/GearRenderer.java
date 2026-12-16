package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Model;
import net.runelite.api.Point;
import net.runelite.api.kit.KitType;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import static com.revalclan.cosmetics.FxDraw.*;

/** Small hard-edged lights and physical releases, rather than a shared cloud of glyphs. */
final class GearRenderer {
	private final GearAttachments attachments = new GearAttachments();
	private final CapeRenderer capes = new CapeRenderer();
	private final WeaponAuraRenderer weaponAuras = new WeaponAuraRenderer();

	void render(Graphics2D g, EffectAnchor a, CosmeticsManager.Target target, RevalClanConfig c, long now, double time) {
		int cape = c.fxCape() && target.composition != null ? target.composition.getEquipmentId(KitType.CAPE) : -1;
		int weapon = c.fxWeapon() && target.composition != null ? target.composition.getEquipmentId(KitType.WEAPON) : -1;
		int gender = target.composition == null ? 0 : target.composition.getGender();
		GearEffectState state = target.gear;
		state.prepare(a, cape, weapon, gender, c, now);
		if (cape < 0 && weapon < 0) { return; }
		Model posed = a.actor.getModel();
		g.setStroke(new BasicStroke(1));
		if (cape >= 0) {
			GearAttachments.Frame frame = c.fxCapeAttachment() == GearAttachmentMode.MANUAL ? manualCape(a, c)
				: attachments.locate(a.client, a, posed, cape, gender, true, state.capeBinding, now);
			if (frame != null) { frame = adjustHem(frame, c); }
			state.cape(frame, c, now);
			if (frame != null) {
				EffectPalette p = capePalette(c);
				capes.render(g, a, frame, state, c, p, now, time);
			}
			if (c.fxDebug()) { guide(g, a, frame, "cape", 0); }
		}
		WeaponStyle style = c.fxWeaponStyle().resolve(weapon);
		if (style == WeaponStyle.THEME_MOTES) { state.weapon(a, null, style, c, now); }
		if (weapon >= 0 && style != WeaponStyle.THEME_MOTES) {
			GearAttachments.Frame frame = c.fxWeaponAttachment() == GearAttachmentMode.MANUAL ? manualWeapon(a, c)
				: attachments.locate(a.client, a, posed, weapon, gender, false, state.weaponBinding, now);
			state.weapon(a, frame, style, c, now);
			if (frame != null) { drawWeapon(g, a, frame, state, style, c, now, time); }
			if (c.fxDebug()) { guide(g, a, frame, "weapon", 14); }
		}
	}

	static GearAttachments.Frame manualCape(EffectAnchor a, RevalClanConfig c) {
		GearPoint[] points = new GearPoint[7];
		for (int i = 0; i < points.length; i++) {
			points[i] = a.world((i / 6.0 - .5) * clamp(c.fxCapeWidth(), 10, 100),
				-clamp(c.fxCapeBack(), 0, 80), clamp(c.fxCapeHeight(), 0, 180));
		}
		return new GearAttachments.Frame(points, points[3], false);
	}

	static GearAttachments.Frame manualWeapon(EffectAnchor a, RevalClanConfig c) {
		GearPoint[] points = new GearPoint[7];
		for (int i = 0; i < points.length; i++) {
			points[i] = a.world(clamp(c.fxWeaponSide(), -128, 128), clamp(c.fxWeaponForward(), -128, 128),
				clamp(c.fxWeaponHeight(), 0, 300) + clamp(c.fxWeaponLength(), 0, 200) * i / 6.0);
		}
		return new GearAttachments.Frame(points, points[6], false);
	}

	private static GearAttachments.Frame adjustHem(GearAttachments.Frame frame, RevalClanConfig c) {
		GearPoint center = frame.points[frame.points.length / 2];
		GearPoint[] points = new GearPoint[frame.points.length];
		for (int i = 0; i < points.length; i++) {
			points[i] = center.mix(frame.points[i], clamp(c.fxCapeSpread(), 50, 160) / 100.0)
				.offset(0, 0, -clamp(c.fxCapeLift(), -30, 30));
		}
		return new GearAttachments.Frame(resampleHem(points), center, frame.mesh);
	}

	/** Avoid clumps where a coarse cape mesh repeats the same bottom vertex. */
	static GearPoint[] resampleHem(GearPoint[] points) {
		double[] lengths = new double[points.length];
		for (int i = 1; i < points.length; i++) { lengths[i] = lengths[i - 1] + points[i - 1].distance(points[i]); }
		GearPoint[] result = new GearPoint[17]; int segment = 1;
		for (int i = 0; i < result.length; i++) {
			double distance = lengths[points.length - 1] * i / (result.length - 1);
			while (segment < points.length - 1 && lengths[segment] <= distance) { segment++; }
			double length = lengths[segment] - lengths[segment - 1];
			result[i] = length < .0001 ? points[segment] : points[segment - 1].mix(points[segment], (distance - lengths[segment - 1]) / length);
		}
		return result;
	}

	private void drawWeapon(Graphics2D g, EffectAnchor a, GearAttachments.Frame frame, GearEffectState state,
		WeaponStyle style, RevalClanConfig c, long now, double time) {
		double strength = clamp(c.fxWeaponIntensity(), 10, 100) / 100.0;
		double size = a.scale * clamp(c.fxWeaponSize(), 50, 180) / 100.0;
		EffectPalette p = weaponPalette(c, style);
		for (GearEffectState.Particle drop : state.particles) {
			double age = (now - drop.born) / 1e9, life = age / (clamp(c.fxWeaponLifetime(), 300, 2000) / 1000.0);
			double fade = strength * Math.min(1, (1 - life) * 4);
			GearPoint point = drop.at(age);
			if (style == WeaponStyle.EMBER_EDGE) {
				GearGlow.spark(g, point.project(a.client), p, fade * (1 - life) * 1.2, size * 1.4 * (1 - life * .5));
			} else if (age < drop.landingTime()) {
				Point screen = point.project(a.client);
				if (style == WeaponStyle.BLOOD_DRIP) {
					g.setColor(alpha(p.dark, fade));
					line(g, drop.at(Math.max(0, age - .025)).project(a.client), screen);
					pixel(g, screen, p.main, fade, Math.max(1, (int) Math.round(size * 2)));
					pixel(g, screen == null ? null : new Point(screen.getX(), screen.getY() - 1), p.light, fade * .6, 1);
				} else { bubble(g, screen, p, fade, size * (1.5 + .5 * Math.sin(age * 9))); }
			} else if (c.fxWeaponImpacts()) {
				double impact = age - drop.landingTime();
				if (impact < .22) {
					g.setColor(alpha(p.dark, fade * (1 - impact / .22)));
					double r = 2 + impact * 12;
					polygon(g, point.offset(-r, 0, -1).project(a.client), point.offset(0, -r * .5, -1).project(a.client),
						point.offset(r, 0, -1).project(a.client), point.offset(0, r * .5, -1).project(a.client));
				}
			}
		}
		if (WeaponAuraRenderer.handles(style)) {
			weaponAuras.render(g, a, frame.points, c, p, style, strength, size, time);
			return;
		}
		switch (style) {
			case SUN_ORB: sun(g, a, frame.orb, p, strength, size, time); break;
			case BLOOD_DRIP:
				for (int i = 0; i < 2; i++) {
					double bead = fraction(time * clamp(c.fxWeaponRate(), 1, 12) / 2 + i * .5);
					pixel(g, GearEffectState.along(frame.points, .5 + i * .3).project(a.client), p.main, strength * bead,
						Math.max(1, (int) Math.round(size * (1 + bead))));
				}
				break;
			case FROST_EDGE:
				for (int i = 1; i <= 4; i++) {
					double grow = fraction(time * .35 + i * .19);
					Point point = GearEffectState.along(frame.points, i / 5.0).project(a.client);
					shard(g, point, p.light, strength * Math.sin(grow * Math.PI), size * (2 + grow * 4), i % 2 == 0 ? 1 : -1);
				}
				break;
			case VENOM_BUBBLES:
				for (int i = 0; i < 3; i++) {
					double grow = fraction(time * .7 + i * .3);
					bubble(g, GearEffectState.along(frame.points, .3 + i * .3).project(a.client), p,
						strength * Math.sin(grow * Math.PI), size * (1 + grow * 3));
				}
				break;
			default: break;
		}
	}

	private static EffectPalette capePalette(RevalClanConfig c) {
		if (c.fxCapeCustomColor()) { return EffectPalette.custom(c.fxCapeColor()); }
		switch (c.fxCapeStyle()) {
			case SOUL_VEIL: return new EffectPalette(0x708C87, 0xBED0B1);
			case GILDED_STITCH: return new EffectPalette(0xB7984D, 0xEBDCA0);
			case ASH_FALL: return new EffectPalette(0x766E61, 0xABA497);
			case FROST_FRAY: return new EffectPalette(0x7FA5BC, 0xCADDDC);
			case FIREFLIES: return new EffectPalette(0x8D9C45, 0xDADE91);
			default: return c.fxTheme().palette();
		}
	}

	private static EffectPalette weaponPalette(RevalClanConfig c, WeaponStyle style) {
		if (c.fxWeaponCustomColor()) { return EffectPalette.custom(c.fxWeaponColor()); }
		switch (style) {
			case BLOOD_DRIP: return new EffectPalette(0x982B28, 0xD65C43, 0x4A181C);
			case SUN_ORB: return new EffectPalette(0xD69A28, 0xFFE4A0, 0x895316);
			case VENOM_BUBBLES: return new EffectPalette(0x719D35, 0xB6D06D, 0x354A21);
			case FROST_EDGE: return new EffectPalette(0x8FBCD1, 0xD6E9E4, 0x466E8B);
			default: return c.fxTheme().palette();
		}
	}

	private static void sun(Graphics2D g, EffectAnchor a, GearPoint orb, EffectPalette p, double strength, double size, double time) {
		Point center = orb.project(a.client);
		if (center == null) { return; }
		double radius = Math.max(3, 7 * size), pulse = .5 + .5 * Math.sin(time * 2);
		// Flat octagonal bands preserve the small model's faceted silhouette.
		for (int band = 2; band >= 0; band--) {
			g.setColor(alpha(p.main, strength * (.035 + pulse * .025)));
			g.fillPolygon(octagon(center, radius + size * (2 + band * 2 + pulse)));
		}
		g.setColor(alpha(p.light, strength * (.2 + pulse * .18)));
		g.drawPolygon(octagon(center, radius * .88));
		for (int i = 0; i < 5; i++) {
			double phase = fraction(time * .55 + i / 5.0), angle = i * Math.PI * 2 / 5 + .25;
			double inner = radius + 2 * size + phase * 5 * size, outer = inner + (1 - phase) * 3 * size;
			g.setColor(alpha(p.light, strength * Math.sin(phase * Math.PI) * .5));
			g.drawLine(center.getX() + (int) (Math.cos(angle) * inner), center.getY() + (int) (Math.sin(angle) * inner),
				center.getX() + (int) (Math.cos(angle) * outer), center.getY() + (int) (Math.sin(angle) * outer));
		}
		pixel(g, new Point(center.getX() - (int) (radius * .3), center.getY() - (int) (radius * .4)), p.light, strength * pulse, 1);
	}

	private static Polygon octagon(Point center, double radius) {
		Polygon polygon = new Polygon();
		for (int i = 0; i < 8; i++) { double t = (i + .5) * Math.PI / 4; polygon.addPoint(center.getX() + (int) Math.round(Math.cos(t) * radius), center.getY() + (int) Math.round(Math.sin(t) * radius)); }
		return polygon;
	}

	private static void bubble(Graphics2D g, Point point, EffectPalette p, double fade, double size) {
		if (point == null) { return; }
		g.setColor(alpha(p.main, fade * .7)); g.drawPolygon(octagon(point, Math.max(1, size)));
		pixel(g, new Point(point.getX() - 1, point.getY() - 1), p.light, fade, 1);
	}

	private static void shard(Graphics2D g, Point point, Color color, double fade, double size, double lean) {
		if (point == null) { return; }
		g.setColor(alpha(color, fade));
		polygon(g, new Point(point.getX() - 1, point.getY()), new Point(point.getX() + 1, point.getY()),
			new Point(point.getX() + (int) Math.round(lean * size), point.getY() + (int) Math.round(size)));
	}

	private static void light(Graphics2D g, Point point, EffectPalette p, double fade, double size) {
		if (point == null || fade <= 0) { return; }
		int r = Math.max(1, (int) Math.round(size));
		g.setColor(alpha(p.main, fade * .18)); g.fillRect(point.getX() - r, point.getY() - r, r * 2 + 1, r * 2 + 1);
		pixel(g, point, p.light, fade, Math.max(1, r));
	}

	private static void pixel(Graphics2D g, Point point, Color color, double fade, int size) {
		if (point == null || fade <= 0) { return; }
		g.setColor(alpha(color, fade)); g.fillRect(point.getX() - size / 2, point.getY() - size / 2, size, size);
	}

	private static void polygon(Graphics2D g, Point... points) {
		Polygon polygon = new Polygon();
		for (Point point : points) { if (point == null) { return; } polygon.addPoint(point.getX(), point.getY()); }
		g.fillPolygon(polygon);
	}

	private static void guide(Graphics2D g, EffectAnchor a, GearAttachments.Frame frame, String name, int offset) {
		if (frame != null) {
			g.setColor(new Color(0x77CC77));
			Point previous = null;
			for (GearPoint point : frame.points) { Point current = point.project(a.client); line(g, previous, current); previous = current; }
			Point orb = frame.orb.project(a.client);
			if (orb != null) { g.drawRect(orb.getX() - 3, orb.getY() - 3, 6, 6); }
		}
		Point label = a.at(0, 0, a.height + 20);
		if (label != null) {
			g.setColor(frame == null ? new Color(0xE0A262) : new Color(0x77CC77));
			g.drawString(name + ": " + (frame == null ? "mesh unavailable; try manual" : frame.mesh ? "mesh attached" : "manual"), label.getX() + 12, label.getY() + offset);
		}
	}
}
