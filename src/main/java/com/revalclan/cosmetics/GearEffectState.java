package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import java.util.ArrayDeque;
import java.util.Deque;

/** Bounded histories owned by one selected actor; reset on equipment and scene changes. */
final class GearEffectState {
	static final int MAX_WAKE = 28, MAX_PARTICLES = 48, MAX_CAPE_BURSTS = 12;
	final GearAttachments.Binding capeBinding = new GearAttachments.Binding();
	final GearAttachments.Binding weaponBinding = new GearAttachments.Binding();
	final Deque<Wake> wake = new ArrayDeque<>();
	final Deque<Wake> capeBursts = new ArrayDeque<>();
	final Deque<Particle> particles = new ArrayDeque<>();
	private int capeId = -1, weaponId = -1, plane = -1, gender = -1;
	private Object capeStyle, weaponStyle, capeMode, weaponMode;
	private LocalPoint lastLocation;
	private long lastFrame, lastWake, lastCapeBurst;
	private double emission, travel;
	private int serial, capeSerial;
	boolean moving;

	void prepare(EffectAnchor a, int cape, int weapon, int body, RevalClanConfig config, long now) {
		boolean discontinuity = lastLocation != null && (lastLocation.getWorldView() != a.location.getWorldView()
			|| a.actor.getWorldLocation().getPlane() != plane || a.location.distanceTo(lastLocation) > 384
			|| now - lastFrame > 500_000_000L || now < lastFrame);
		if (discontinuity || gender != body) { clear(); }
		if (capeId != cape || capeStyle != config.fxCapeStyle() || capeMode != config.fxCapeAttachment()) {
			wake.clear(); capeBursts.clear(); capeBinding.clear(); travel = 0; lastWake = 0; lastCapeBurst = 0;
		}
		if (weaponId != weapon || weaponStyle != config.fxWeaponStyle() || weaponMode != config.fxWeaponAttachment()) {
			particles.clear(); weaponBinding.clear(); emission = 0;
		}
		capeId = cape; weaponId = weapon; gender = body;
		capeStyle = config.fxCapeStyle(); weaponStyle = config.fxWeaponStyle();
		capeMode = config.fxCapeAttachment(); weaponMode = config.fxWeaponAttachment();
		double distance = lastLocation == null ? 0 : a.location.distanceTo(lastLocation);
		moving = distance > 0;
		if (moving) { travel += distance; }
		if (weapon >= 0 && lastFrame != 0) {
			double rate = FxDraw.clamp(config.fxWeaponRate(), 1, 12);
			if (config.fxWeaponStyle().resolve(weapon) == WeaponStyle.EMBER_EDGE) { rate *= 2; }
			emission += Math.min(.1, (now - lastFrame) / 1e9) * rate;
		}
		lastLocation = a.location; plane = a.actor.getWorldLocation().getPlane(); lastFrame = now;
		capeBursts.removeIf(w -> now - w.born > FxDraw.clamp(config.fxCapeParticleLifetime(), 300, 1600) * 1_000_000L);
		wake.removeIf(w -> now - w.born > FxDraw.clamp(config.fxCapeLifetime(), 200, 1600) * 1_000_000L);
		particles.removeIf(p -> now - p.born > FxDraw.clamp(config.fxWeaponLifetime(), 300, 2000) * 1_000_000L);
		if (!config.fxCapeWake() || cape < 0) { wake.clear(); travel = 0; }
		if (cape < 0) { capeBursts.clear(); lastCapeBurst = 0; }
		if (weapon < 0) { particles.clear(); emission = 0; }
	}

	void cape(GearAttachments.Frame frame, RevalClanConfig config, long now) {
		if (frame == null) { wake.clear(); capeBursts.clear(); travel = 0; lastCapeBurst = 0; return; }
		if (lastCapeBurst == 0 || now - lastCapeBurst >= 1_000_000_000L / FxDraw.clamp(config.fxCapeParticleRate(), 1, 12)) {
			capeBursts.addLast(new Wake(frame.points.clone(), now, capeSerial++));
			while (capeBursts.size() > MAX_CAPE_BURSTS) { capeBursts.removeFirst(); }
			lastCapeBurst = now;
		}
		if (config.fxCapeWake() && moving && travel >= 7 && now - lastWake >= 30_000_000L) {
			wake.addLast(new Wake(frame.points.clone(), now, serial++));
			while (wake.size() > MAX_WAKE) { wake.removeFirst(); }
			travel %= 7; lastWake = now;
		}
	}

	void weapon(EffectAnchor anchor, GearAttachments.Frame frame, WeaponStyle style, RevalClanConfig config, long now) {
		if (frame == null) { particles.clear(); emission = 0; return; }
		boolean releases = style == WeaponStyle.BLOOD_DRIP || style == WeaponStyle.VENOM_BUBBLES || style == WeaponStyle.EMBER_EDGE;
		if (!releases) { particles.clear(); emission = 0; return; }
		int count = Math.min(3, (int) emission); emission -= count;
		for (int i = 0; i < count; i++) {
			int seed = serial++;
			GearPoint position = along(frame.points, .25 + FxDraw.fraction(seed * .61803398875) * .75);
			LocalPoint local = new LocalPoint((int) position.x, (int) position.y, position.world);
			int floor = Perspective.getTileHeight(anchor.client, local, anchor.actor.getWorldLocation().getPlane());
			particles.addLast(new Particle(position, floor, now, seed, style));
			while (particles.size() > MAX_PARTICLES) { particles.removeFirst(); }
		}
	}

	static GearPoint along(GearPoint[] points, double t) {
		double at = Math.max(0, Math.min(.999999, t)) * (points.length - 1);
		int i = (int) at;
		return points[i].mix(points[i + 1], at - i);
	}

	void clear() {
		wake.clear(); capeBursts.clear(); particles.clear(); capeBinding.clear(); weaponBinding.clear();
		lastLocation = null; lastFrame = 0; lastWake = 0; lastCapeBurst = 0; emission = 0; travel = 0; moving = false;
		capeId = -1; weaponId = -1; gender = -1;
	}

	static final class Wake {
		final GearPoint[] hem;
		final long born;
		final int seed;
		Wake(GearPoint[] hem, long born, int seed) { this.hem = hem; this.born = born; this.seed = seed; }
	}

	static final class Particle {
		final GearPoint origin;
		final double floor;
		final long born;
		final int seed;
		final WeaponStyle style;
		Particle(GearPoint origin, double floor, long born, int seed, WeaponStyle style) {
			this.origin = origin; this.floor = Math.max(origin.z, floor); this.born = born; this.seed = seed; this.style = style;
		}
		double landingTime() { return Math.sqrt((floor - origin.z) / 150.0); }
		GearPoint at(double age) {
			if (style == WeaponStyle.EMBER_EDGE) {
				return origin.offset(Math.sin(seed * 2.4) * age * 8, Math.cos(seed * 1.7) * age * 8, -age * 22);
			}
			return origin.offset(0, 0, Math.min(floor - origin.z, 150 * age * age));
		}
	}
}
