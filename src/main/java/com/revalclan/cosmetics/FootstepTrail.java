package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import java.util.ArrayDeque;
import java.util.Deque;

/** Samples travelled segments, not frames: spacing is the same at walk/run and different FPS. */
final class FootstepTrail {
	static final int MAX_MARKS = 96;
	final Deque<Mark> marks = new ArrayDeque<>();
	private LocalPoint previous;
	private int previousPlane = -1;
	private long previousTime;
	private double carriedDistance;
	private int step;

	void sample(Client client, Actor actor, long now, RevalClanConfig config) {
		long lifetime = FxDraw.clamp(config.fxTrailLifetime(), 300, 5000) * 1_000_000L;
		while (!marks.isEmpty() && now - marks.peekFirst().born >= lifetime) { marks.removeFirst(); }
		LocalPoint current = actor.getLocalLocation();
		int plane = actor.getWorldLocation().getPlane();
		if (previous == null || current.getWorldView() != previous.getWorldView() || plane != previousPlane
			|| current.distanceTo(previous) > 384 || now - previousTime > 500_000_000L) {
			clear();
			baseline(current, plane, now);
			return;
		}
		boolean running = actor.getRunAnimation() >= 0 && actor.getPoseAnimation() == actor.getRunAnimation();
		if ((config.fxTrailMovement() == TrailMovement.RUN_ONLY && !running)
			|| (config.fxTrailMovement() == TrailMovement.WALK_ONLY && running)) {
			carriedDistance = 0;
			baseline(current, plane, now);
			return;
		}
		double dx = current.getX() - previous.getX(), dy = current.getY() - previous.getY();
		double distance = Math.hypot(dx, dy);
		if (distance > 0 && now > previousTime) {
			int spacing = FxDraw.clamp(config.fxTrailSpacing(), 12, 128);
			carriedDistance = Math.min(carriedDistance, spacing - 0.001);
			double cursor = spacing - carriedDistance;
			while (cursor <= distance) {
				double fraction = cursor / distance;
				LocalPoint point = new LocalPoint(previous.getX() + (int) Math.round(dx * fraction),
					previous.getY() + (int) Math.round(dy * fraction), current.getWorldView());
				long born = previousTime + (long) ((now - previousTime) * fraction);
				marks.addLast(new Mark(point, Perspective.getTileHeight(client, point, plane),
					dx / distance, dy / distance, born, step++));
				while (marks.size() > MAX_MARKS) { marks.removeFirst(); }
				cursor += spacing;
			}
			carriedDistance = (carriedDistance + distance) % spacing;
		}
		baseline(current, plane, now);
	}

	private void baseline(LocalPoint point, int plane, long now) {
		previous = point;
		previousPlane = plane;
		previousTime = now;
	}

	void clear() {
		marks.clear(); previous = null; previousPlane = -1; carriedDistance = 0; step = 0;
	}

	static final class Mark {
		final LocalPoint location;
		final int ground;
		final double dx;
		final double dy;
		final long born;
		final int step;

		Mark(LocalPoint location, int ground, double dx, double dy, long born, int step) {
			this.location = location; this.ground = ground; this.dx = dx; this.dy = dy;
			this.born = born; this.step = step;
		}
	}
}
