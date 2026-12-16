package com.revalclan.cosmetics;

import net.runelite.api.Client;
import net.runelite.api.Point;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import static com.revalclan.cosmetics.FxDraw.*;

/** Stepped colour bands with crisp cores, keeping the glow compatible with flat game geometry. */
final class GearGlow {
	private GearGlow() {}

	static Point[] project(Client client, GearPoint[] points) {
		Point[] result = new Point[points.length];
		for (int i = 0; i < points.length; i++) { result[i] = points[i].project(client); }
		return result;
	}

	static void path(Graphics2D g, Point[] points, EffectPalette p, double strength, double width, double core) {
		Path2D shape = new Path2D.Double(); boolean pen = false;
		for (Point point : points) {
			if (point == null) { pen = false; continue; }
			if (pen) { shape.lineTo(point.getX(), point.getY()); }
			else { shape.moveTo(point.getX(), point.getY()); pen = true; }
		}
		Stroke original = g.getStroke();
		try {
			if (width > 0) {
				g.setStroke(stroke(core + width * 2)); g.setColor(alpha(p.main, strength * .13)); g.draw(shape);
				g.setStroke(stroke(core + width)); g.setColor(alpha(p.main, strength * .32)); g.draw(shape);
			}
			g.setStroke(stroke(core + 1)); g.setColor(alpha(p.main, strength * .75)); g.draw(shape);
			g.setStroke(stroke(core)); g.setColor(alpha(p.light, strength)); g.draw(shape);
		} finally { g.setStroke(original); }
	}

	private static BasicStroke stroke(double width) {
		return new BasicStroke((float) Math.max(1, width), BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL);
	}

	static void spark(Graphics2D g, Point point, EffectPalette p, double strength, double size) {
		if (point == null || strength <= 0) { return; }
		int core = Math.max(1, (int) Math.round(size)), r = Math.max(2, core * 2);
		g.setColor(alpha(p.main, strength * .18));
		g.fillRect(point.getX() - r, point.getY() - r / 2, r * 2 + 1, r + 1);
		g.fillRect(point.getX() - r / 2, point.getY() - r, r + 1, r * 2 + 1);
		g.setColor(alpha(p.main, strength * .6)); g.fillRect(point.getX() - core, point.getY() - core, core * 2 + 1, core * 2 + 1);
		g.setColor(alpha(p.light, strength)); g.fillRect(point.getX() - core / 2, point.getY() - core / 2, core, core);
	}

	static void polygon(Graphics2D g, Point... points) {
		Polygon polygon = new Polygon();
		for (Point point : points) { if (point == null) { return; } polygon.addPoint(point.getX(), point.getY()); }
		g.fillPolygon(polygon);
	}

	/** Wrap around the weapon's own axis, including slanted staves and attack poses. */
	static GearPoint around(GearPoint[] edge, double t, double phase, double radius) {
		GearPoint start = edge[0], end = edge[edge.length - 1];
		double length = Math.max(.001, start.distance(end));
		double dx = (end.x - start.x) / length, dy = (end.y - start.y) / length, dz = (end.z - start.z) / length;
		double horizontal = Math.hypot(dx, dy);
		double ux = horizontal < .001 ? 1 : dy / horizontal, uy = horizontal < .001 ? 0 : -dx / horizontal;
		double vx = -dz * uy, vy = dz * ux, vz = dx * uy - dy * ux;
		double cos = Math.cos(phase) * radius, sin = Math.sin(phase) * radius;
		return GearEffectState.along(edge, t).offset(ux * cos + vx * sin, uy * cos + vy * sin, vz * sin);
	}
}
