package com.revalclan.cosmetics;

import net.runelite.api.Point;
import java.awt.Shape;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.List;

/** Carries projection depth into Java2D draw operations, including billboard pixels around an anchor. */
final class EffectDepth implements AutoCloseable {
	private static final ThreadLocal<EffectDepth> CURRENT = new ThreadLocal<>();
	final SceneDepth scene;
	private final EffectDepth previous;
	private final List<Sample> pending = new ArrayList<>();
	private List<Sample> active = new ArrayList<>();
	private Surface surface = new Surface(new Sample[0], false);

	EffectDepth(SceneDepth scene) { this.scene = scene; previous = CURRENT.get(); CURRENT.set(this); }
	static void projected(GearPoint world, Point screen) {
		EffectDepth current = CURRENT.get();
		if (current == null || screen == null) { return; }
		double inverse = current.scene.camera.inverse(world);
		if (inverse > 0) {
			if (current.pending.size() >= 128) { current.pending.remove(0); }
			current.pending.add(new Sample(screen.getX(), screen.getY(), inverse));
		}
	}

	void reset() { pending.clear(); active.clear(); surface = new Surface(new Sample[0], false); }

	void prepare(Shape shape, boolean fill) {
		if (!pending.isEmpty()) { active = new ArrayList<>(pending); pending.clear(); }
		if (active.isEmpty()) { surface = new Surface(new Sample[0], false); return; }
		List<Sample> vertices = new ArrayList<>(); int matched = 0;
		if (shape != null) {
			PathIterator iterator = shape.getPathIterator(null, .5); double[] coords = new double[6]; Sample first = null;
			while (!iterator.isDone()) {
				int type = iterator.currentSegment(coords);
				if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO) {
					Sample sample = matching(coords[0], coords[1]);
					if (sample != null) { vertices.add(sample); matched++; }
					else { vertices.add(new Sample(coords[0], coords[1], active.get(active.size() - 1).inverse)); }
					if (type == PathIterator.SEG_MOVETO) { first = vertices.get(vertices.size() - 1); }
				} else if (type == PathIterator.SEG_CLOSE && first != null) { vertices.add(first); }
				iterator.next();
			}
		}
		// World-space polygons/paths have matching projected vertices. Pixel glyphs inherit their emitter depth.
		if (matched < 2) { surface = new Surface(new Sample[]{active.get(active.size() - 1)}, false); }
		else if (matched < vertices.size() - 1) { surface = new Surface(active.toArray(new Sample[0]), false); }
		else { surface = new Surface(vertices.toArray(new Sample[0]), fill && matched >= 3); }
	}

	private Sample matching(double x, double y) {
		for (int i = active.size() - 1; i >= 0; i--) {
			Sample sample = active.get(i);
			if (Math.abs(sample.x - x) < .1 && Math.abs(sample.y - y) < .1) { return sample; }
		}
		return null;
	}

	boolean hidden(int x, int y) { return scene.hidden(x, y, surface.at(x + .5, y + .5)); }
	@Override public void close() { if (previous == null) { CURRENT.remove(); } else { CURRENT.set(previous); } }

	private static final class Sample {
		final double x, y, inverse;
		Sample(double x, double y, double inverse) { this.x = x; this.y = y; this.inverse = inverse; }
	}

	private static final class Surface {
		final Sample[] points;
		final boolean filled;
		Surface(Sample[] points, boolean filled) { this.points = points; this.filled = filled; }
		double at(double x, double y) {
			if (points.length == 0) { return 0; }
			if (points.length == 1) { return points[0].inverse; }
			if (filled) {
				Sample a = points[0];
				for (int i = 2; i < points.length; i++) {
					Sample b = points[i - 1], c = points[i];
					double determinant = (b.y - c.y) * (a.x - c.x) + (c.x - b.x) * (a.y - c.y);
					if (Math.abs(determinant) < .001) { continue; }
					double wa = ((b.y - c.y) * (x - c.x) + (c.x - b.x) * (y - c.y)) / determinant;
					double wb = ((c.y - a.y) * (x - c.x) + (a.x - c.x) * (y - c.y)) / determinant;
					if (wa >= -.02 && wb >= -.02 && wa + wb <= 1.02) { return wa * a.inverse + wb * b.inverse + (1 - wa - wb) * c.inverse; }
				}
			}
			double closest = Double.POSITIVE_INFINITY, depth = points[points.length - 1].inverse;
			for (int i = 1; i < points.length; i++) {
				Sample a = points[i - 1], b = points[i]; double dx = b.x - a.x, dy = b.y - a.y;
				double length = dx * dx + dy * dy;
				double t = length < .001 ? 0 : Math.max(0, Math.min(1, ((x - a.x) * dx + (y - a.y) * dy) / length));
				double distance = Math.pow(x - a.x - dx * t, 2) + Math.pow(y - a.y - dy * t, 2);
				if (distance < closest) { closest = distance; depth = a.inverse + (b.inverse - a.inverse) * t; }
			}
			return depth;
		}
	}
}
