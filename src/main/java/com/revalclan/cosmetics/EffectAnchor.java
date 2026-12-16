package com.revalclan.cosmetics;

import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;

/** One coordinate convention for every attachment: right, forward, height above feet. */
final class EffectAnchor {
	final Client client;
	final Actor actor;
	final LocalPoint location;
	final int height;
	final int ground;
	final double scale;
	private final double sin;
	private final double cos;

	EffectAnchor(Client client, Actor actor) {
		this.client = client;
		this.actor = actor;
		location = actor.getLocalLocation();
		ground = Perspective.getFootprintTileHeight(client, location, actor.getWorldLocation().getPlane(),
			actor.getFootprintSize()) - actor.getAnimationHeightOffset();
		height = FxDraw.clamp(actor.getLogicalHeight(), 40, 300);
		double angle = actor.getCurrentOrientation() * Math.PI / 1024;
		sin = Math.sin(angle);
		cos = Math.cos(angle);
		Point bottom = at(0, 0, 0);
		Point top = at(0, 0, 100);
		scale = bottom == null || top == null ? 1 : Math.max(0.35, Math.min(2.5,
			Math.hypot(bottom.getX() - top.getX(), bottom.getY() - top.getY()) / 65));
	}

	Point at(double right, double forward, double altitude) {
		return world(right, forward, altitude).project(client);
	}

	GearPoint world(double right, double forward, double altitude) {
		return new GearPoint(location.getX() - right * cos - forward * sin,
			location.getY() + right * sin - forward * cos, ground - altitude, location.getWorldView());
	}

	GearPoint model(double x, double y, double z) { return world(-x, -z, -y); }

	double radius(int configured, boolean pet) {
		// Footprint is a distance in local units, not a tile count. Player radius
		// is explicit; only followers adapt to their footprint, with a hard bound.
		double factor = pet ? Math.max(0.65, Math.min(1.6, actor.getFootprintSize() / 128.0)) : 1;
		return FxDraw.clamp(configured, 20, 120) * factor;
	}
}
