package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Client;
import net.runelite.api.Point;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import static com.revalclan.cosmetics.FxDraw.*;

/** Marks use the movement direction at birth, so turning later cannot rotate old footprints. */
final class TrailRenderer {
	void render(Graphics2D g, Client client, FootstepTrail trail, TrailStyle style,
				EffectTheme theme, RevalClanConfig config, long now) {
		EffectPalette palette = config.fxTrailCustomColor() ? EffectPalette.custom(config.fxTrailColor()) : theme.palette();
		double lifetime = clamp(config.fxTrailLifetime(), 300, 5000) * 1_000_000.0;
		double size = clamp(config.fxTrailSize(), 50, 250) / 100.0;
		double width = clamp(config.fxTrailWidth(), 0, 80) / 2.0;
		double strength = clamp(config.fxTrailOpacity(), 10, 100) / 100.0;
		int detail = clamp(config.fxTrailDetail(), 1, 6);
		FootstepTrail.Mark previous = null;
		for (FootstepTrail.Mark mark : trail.marks) {
			double life = (now - mark.born) / lifetime;
			if (life < 0 || life >= 1) { continue; }
			// Quick appearance, then a long readable hold and a soft final fade.
			double opacity = strength * Math.min(1, .3 + life * 18) * Math.pow(1 - life, 1.3);
			double side = (mark.step % 2 == 0 ? -1 : 1) * width;
			Surface surface = (x, y) -> project(client, mark, side + x * size, y * size, 2);
			Point center = surface.at(0, 0);
			if (center == null || !g.getClipBounds().intersects(center.getX() - 100, center.getY() - 100, 200, 200)) {
				previous = mark;
				continue;
			}
			Point up = project(client, mark, side, 0, 102);
			double scale = up == null ? 1 : Math.max(.35, Math.min(2.5,
				Math.hypot(center.getX() - up.getX(), center.getY() - up.getY()) / 65));
			g.setStroke(new BasicStroke((float) Math.max(1, scale)));
			g.setColor(alpha(palette.main, opacity));
			switch (style) {
				case FOOTPRINTS:
					path(g, surface, new double[][]{{-4,-9},{4,-9},{4,-3},{-4,-3}}, true);
					path(g, surface, new double[][]{{-4,-1},{5,-1},{6,8},{3,12},{-3,12},{-5,7}}, true);
					g.setColor(alpha(palette.dark, opacity * .8));
					line(g, surface.at(-3, 4), surface.at(4, 4));
					line(g, surface.at(-3, 7), surface.at(4, 7));
					break;
				case PAWPRINTS:
					path(g, surface, new double[][]{{-5,-3},{0,-7},{5,-3},{4,3},{-4,3}}, true);
					for (int i = 0; i < 3; i++) {
						double x = (i - 1) * 6, y = i == 1 ? 9 : 6;
						path(g, surface, new double[][]{{x-2,y-2},{x+2,y-2},{x+2,y+2},{x-2,y+3}}, true);
					}
					break;
				case RUNES:
					ring(g, surface, 13, Math.PI / 4, 4);
					g.setColor(alpha(palette.light, opacity));
					rune(g, surface, 7, mark.step);
					break;
				case RIPPLES:
					for (int ripple = 0; ripple < 2; ripple++) {
						g.setColor(alpha(ripple == 0 ? palette.main : palette.light, opacity * (ripple == 0 ? 1 : .55)));
						ring(g, surface, (5 + life * 23) * (ripple == 0 ? 1 : .65), mark.step, 20);
					}
					break;
				case ROOTS:
					path(g, surface, new double[][]{{0,-14},{-3,-5},{3,4},{0,15}}, false);
					for (int i = 0; i < detail + 1; i++) {
						double sign = i % 2 == 0 ? -1 : 1, y = -8 + i * 6;
						path(g, surface, new double[][]{{0,y},{sign*6,y+3},{sign*10,y+9}}, false);
						g.setColor(alpha(palette.light, opacity * .7));
						path(g, surface, new double[][]{{sign*6,y+3},{sign*11,y+3},{sign*10,y+8}}, true);
						g.setColor(alpha(palette.main, opacity));
					}
					break;
				case FRACTURES:
					for (int branch = 0; branch < detail + 2; branch++) {
						double angle = mark.step * 2.39996 + branch * TAU / (detail + 2);
						double dx = Math.cos(angle), dy = Math.sin(angle), spread = 7 + Math.min(1, life * 3) * 15;
						path(g, surface, new double[][]{{0,0},{dx*5-dy*3,dy*5+dx*3},{dx*spread,dy*spread},
							{dx*(spread+3)-dy*4,dy*(spread+3)+dx*4}}, false);
					}
					break;
				case STONES:
					for (int chip = 0; chip < detail + 1; chip++) {
						double angle = mark.step * 2.4 + chip * 3.88;
						double x = Math.cos(angle) * 10, y = Math.sin(angle) * 10;
						path(g, surface, new double[][]{{x-4,y-2},{x-2,y+5},{x+4,y+2},{x+3,y-4}}, true);
						g.setColor(alpha(palette.light, opacity * .8));
						line(g, surface.at(x-2,y+5), surface.at(x+4,y+2));
						g.setColor(alpha(palette.main, opacity));
					}
					break;
				case PUDDLES:
					double[][] edge = new double[9][2];
					for (int i = 0; i < edge.length; i++) {
						double angle = i * TAU / edge.length;
						double radius = (8 + Math.sin(i * 2 + mark.step) * 3) * (1 + life * .4);
						edge[i] = new double[]{Math.cos(angle) * radius, Math.sin(angle) * radius};
					}
					path(g, surface, edge, true);
					g.setColor(alpha(palette.light, opacity * .55));
					ring(g, surface, 3 + fraction(life * 2) * 4, mark.step, 8);
					break;
				case COMET:
					if (previous != null && previous.location.getWorldView() == mark.location.getWorldView()
						&& previous.location.distanceTo(mark.location) <= 160) {
						double w = Math.max(3, width * .35) * size * (1 - life * .7);
						Point p1 = project(client, previous, -w, 0, 3), p2 = project(client, previous, w, 0, 3);
						Point p3 = project(client, mark, w, 0, 3), p4 = project(client, mark, -w, 0, 3);
						if (p1 != null && p2 != null && p3 != null && p4 != null) {
							g.setColor(alpha(palette.main, opacity * .5));
							g.fillPolygon(new int[]{p1.getX(),p2.getX(),p3.getX(),p4.getX()},
								new int[]{p1.getY(),p2.getY(),p3.getY(),p4.getY()}, 4);
							g.setColor(alpha(palette.light, opacity));
							line(g, project(client, previous, 0, 0, 3), project(client, mark, 0, 0, 3));
						}
					}
					glyph(g, project(client, mark, 0, 0, 5 + life * 12), theme.glyph,
						palette, size * scale * 1.8, opacity, mark.step);
					break;
				case EMBERS:
					for (int ember = 0; ember < detail + 1; ember++) {
						double angle = mark.step * 2.4 + ember * 3.88;
						glyph(g, project(client, mark, side + Math.cos(angle) * 9 * size, Math.sin(angle) * 8 * size,
							3 + life * 25), theme.glyph, palette, scale * size * (2.5 - life), opacity, angle + life);
					}
					break;
			}
			previous = mark;
		}
	}

	static Point project(Client client, FootstepTrail.Mark mark, double right, double forward, double height) {
		int x = mark.location.getX() + (int) Math.round(mark.dy * right + mark.dx * forward);
		int y = mark.location.getY() + (int) Math.round(-mark.dx * right + mark.dy * forward);
		return new GearPoint(x, y, mark.ground - (int) height, mark.location.getWorldView()).project(client);
	}
}
