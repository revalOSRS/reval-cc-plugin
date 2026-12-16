package com.revalclan.cosmetics;

import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;

/** Immutable scene position. Released particles never retain a moving actor or model. */
final class GearPoint {
	final double x, y, z;
	final int world;

	GearPoint(double x, double y, double z, int world) {
		this.x = x; this.y = y; this.z = z; this.world = world;
	}

	GearPoint offset(double dx, double dy, double dz) { return new GearPoint(x + dx, y + dy, z + dz, world); }
	GearPoint mix(GearPoint other, double t) { return offset((other.x - x) * t, (other.y - y) * t, (other.z - z) * t); }
	double distance(GearPoint other) { return Math.sqrt(Math.pow(x - other.x, 2) + Math.pow(y - other.y, 2) + Math.pow(z - other.z, 2)); }
	Point project(Client client) {
		Point point = Perspective.localToCanvas(client, world, (int) Math.round(x), (int) Math.round(y), (int) Math.round(z));
		EffectDepth.projected(this, point);
		return point;
	}
}
