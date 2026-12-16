package com.revalclan.cosmetics;

import net.runelite.api.Point;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;

/** Tiny, two-tone silhouettes and projected ground marks, without bloom or blurred halos. */
final class FxDraw {
	static final double TAU = Math.PI * 2;
	private FxDraw() {}
	interface Surface { Point at(double x, double y); }

	static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
	static double fraction(double value) { return value - Math.floor(value); }
	static Color alpha(Color color, double opacity) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), clamp((int) (opacity * 255), 0, 255));
	}
	static void line(Graphics2D g, Point a, Point b) {
		if (a != null && b != null) { g.drawLine(a.getX(), a.getY(), b.getX(), b.getY()); }
	}
	static void path(Graphics2D g, Surface surface, double[][] coordinates, boolean fill) {
		Path2D path = new Path2D.Double();
		for (int i = 0; i < coordinates.length; i++) {
			Point point = surface.at(coordinates[i][0], coordinates[i][1]);
			if (point == null) { return; }
			if (i == 0) { path.moveTo(point.getX(), point.getY()); }
			else { path.lineTo(point.getX(), point.getY()); }
		}
		if (fill) { path.closePath(); g.fill(path); } else { g.draw(path); }
	}
	static void ring(Graphics2D g, Surface surface, double radius, double phase, int segments) {
		for (int i = 0; i < segments; i++) {
			double a = phase + TAU * i / segments;
			double b = phase + TAU * (i + 1) / segments;
			line(g, surface.at(Math.cos(a) * radius, Math.sin(a) * radius),
				surface.at(Math.cos(b) * radius, Math.sin(b) * radius));
		}
	}

	static void rune(Graphics2D g, Surface s, double size, int symbol) {
		// Six angular sigils; no fonts or antialiased text pasted onto the floor.
		double u = size;
		switch (Math.floorMod(symbol, 6)) {
			case 0: path(g, s, new double[][]{{-u, u}, {0, -u}, {u, u}, {-u, u}, {0, 0}}, false); break;
			case 1: path(g, s, new double[][]{{0, u}, {0, -u}, {u, 0}, {-u, 0}}, false); break;
			case 2: path(g, s, new double[][]{{-u, -u}, {u, -u}, {-u, u}, {u, u}}, false); break;
			case 3: path(g, s, new double[][]{{0, -u}, {u, 0}, {0, u}, {-u, 0}, {0, -u}, {0, u}}, false); break;
			case 4: path(g, s, new double[][]{{-u, u}, {-u, -u}, {u, 0}, {-u, 0}}, false); break;
			default: path(g, s, new double[][]{{-u, -u}, {-u, u}, {u, u}, {u, -u}, {0, 0}}, false); break;
		}
	}

	static void glyph(Graphics2D g, Point p, EffectTheme.Glyph shape, EffectPalette palette,
					  double size, double opacity, double phase) {
		if (p == null || opacity < 0.015) { return; }
		int r = clamp((int) Math.round(size), 1, 10);
		int x = p.getX(), y = p.getY();
		g.setStroke(new BasicStroke(1));
		Surface s = (a, b) -> new Point(x + (int) Math.round(a * r), y + (int) Math.round(b * r));
		g.setColor(alpha(palette.main, opacity));
		switch (shape) {
			case FLAME:
				path(g, s, new double[][]{{-1, .6}, {-.7, -.5}, {0, -2}, {.35, -.5}, {1, -.8}, {.8, .8}, {0, 1.2}}, true);
				g.setColor(alpha(palette.light, opacity));
				path(g, s, new double[][]{{-.4, .6}, {0, -.6}, {.5, .6}}, true);
				break;
			case SHARD:
				path(g, s, new double[][]{{0, -1.8}, {1, 0}, {0, 1.5}, {-1, 0}}, true);
				g.setColor(alpha(palette.light, opacity));
				path(g, s, new double[][]{{0, -1.8}, {0, 1.5}, {-1, 0}}, true);
				break;
			case BOLT:
				path(g, s, new double[][]{{.5, -2}, {-1, .3}, {0, .2}, {-.5, 2}, {1, -.5}, {0, -.4}}, true);
				break;
			case SMOKE:
				path(g, s, new double[][]{{-1, -.4}, {-.4, -1}, {.5, -.9}, {1, .1}, {.5, .8}, {-.7, .6}}, true);
				g.setColor(alpha(palette.dark, opacity * .7));
				line(g, s.at(-.7, .6), s.at(.5, .8));
				break;
			case STAR:
				path(g, s, new double[][]{{0, -1.5}, {.35, -.35}, {1.4, 0}, {.35, .35}, {0, 1.5}, {-.35, .35}, {-1.4, 0}, {-.35, -.35}}, true);
				g.setColor(alpha(palette.light, opacity)); g.fillRect(x, y, 1, 1);
				break;
			case DROP:
				path(g, s, new double[][]{{0, -1.6}, {.8, .2}, {.6, 1}, {-.6, 1}, {-.8, .2}}, true);
				g.setColor(alpha(palette.light, opacity)); g.fillRect(x - r / 2, y, 1, Math.max(1, r / 2));
				break;
			case SLASH:
				path(g, s, new double[][]{{-1.5, 1}, {.8, -1.4}, {1.3, -.8}, {-.8, 1.2}}, true);
				break;
			case RUNE:
				g.setColor(alpha(palette.light, opacity)); rune(g, s, 1, (int) phase); break;
			case LEAF:
				double lean = Math.sin(phase) * .6;
				path(g, s, new double[][]{{-1, .5}, {lean, -1}, {1, -.5}, {lean, 1}}, true);
				g.setColor(alpha(palette.light, opacity * .8)); line(g, s.at(-1, .5), s.at(1, -.5));
				break;
			case SAND:
				g.fillRect(x, y, Math.max(1, r / 2), Math.max(1, r / 2));
				g.setColor(alpha(palette.light, opacity)); g.fillRect(x + r, y - r, 1, 1); break;
			case SKULL:
				path(g, s, new double[][]{{-.9, -.8}, {-.5, -1.2}, {.5, -1.2}, {.9, -.8}, {.9, .4}, {.5, .5}, {.5, 1}, {-.5, 1}, {-.5, .5}, {-.9, .4}}, true);
				g.setColor(alpha(palette.dark, opacity));
				g.fillRect(x - r / 2 - 1, y - r / 3, Math.max(1, r / 2), Math.max(1, r / 2));
				g.fillRect(x + 1, y - r / 3, Math.max(1, r / 2), Math.max(1, r / 2)); break;
			case CHIP:
				path(g, s, new double[][]{{-.9, -.3}, {-.3, -1}, {.8, -.5}, {1, .4}, {-.4, .8}}, true);
				g.setColor(alpha(palette.light, opacity)); line(g, s.at(-.3, -1), s.at(.8, -.5)); break;
		}
	}
}
