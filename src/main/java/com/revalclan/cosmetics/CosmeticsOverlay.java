package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.kit.KitType;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import javax.inject.Inject;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import static com.revalclan.cosmetics.FxDraw.*;

/** Camera-projected cosmetics beneath widgets. Native 3D effects are managed separately. */
public class CosmeticsOverlay extends Overlay {
	private final Client client;
	private final RevalClanConfig config;
	private final CosmeticsManager manager;
	private final ModelOutlineRenderer outlines;
	private final AuraRenderer auras = new AuraRenderer();
	private final WeaponParticles particles = new WeaponParticles();
	private final TrailRenderer trails = new TrailRenderer();
	private final GearRenderer gear = new GearRenderer();
	private final OccludedOutline occludedOutline = new OccludedOutline();
	private BufferedImage layer;
	private float[] sceneDepth;
	private final long started = System.nanoTime();

	@Inject
	public CosmeticsOverlay(Client client, RevalClanConfig config, CosmeticsManager manager, ModelOutlineRenderer outlines) {
		this.client = client; this.config = config; this.manager = manager; this.outlines = outlines;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.UNDER_WIDGETS);
	}

	@Override
	public Dimension render(Graphics2D graphics) {
		long now = System.nanoTime();
		renderFrame(graphics, now, (now - started) / 1_000_000_000.0);
		return null;
	}

	/** Explicit frame time allows deterministic visual regression checks. */
	void renderFrame(Graphics2D graphics, long now, double seconds) {
		if (!manager.isActive()) { return; }
		Rectangle viewport = new Rectangle(client.getViewportXOffset(), client.getViewportYOffset(), client.getViewportWidth(), client.getViewportHeight());
		if (viewport.isEmpty()) { return; }
		Rectangle region = effectRegion(viewport);
		if (region.isEmpty()) { return; }
		SceneDepth scene = new SceneDepth(client, region, sceneDepth);
		scene.build(manager.targets()); sceneDepth = scene.inverse;
		if (!scene.populated()) {
			Graphics2D g = (Graphics2D) graphics.create();
			try { g.clip(viewport); drawEffects(g, g, null, now, seconds); } finally { g.dispose(); }
			return;
		}
		if (layer == null || layer.getWidth() != viewport.width || layer.getHeight() != viewport.height) {
			layer = new BufferedImage(viewport.width, viewport.height, BufferedImage.TYPE_INT_ARGB);
		}
		Arrays.fill(((DataBufferInt) layer.getRaster().getDataBuffer()).getData(), 0);
		Graphics2D raw = layer.createGraphics(); raw.translate(-viewport.x, -viewport.y); raw.setClip(viewport);
		try (EffectDepth depth = new EffectDepth(scene)) {
			Graphics2D g = new DepthGraphics((Graphics2D) raw.create(), depth);
			try { drawEffects(g, raw, depth, now, seconds); } finally { g.dispose(); }
		} finally { raw.dispose(); }
		graphics.drawImage(layer, viewport.x, viewport.y, null);
	}

	private Rectangle effectRegion(Rectangle viewport) {
		Rectangle region = null;
		for (CosmeticsManager.Target target : manager.targets()) {
			if (!manager.eligible(target.actor)) { continue; }
			EffectAnchor a = new EffectAnchor(client, target.actor);
			Point center = a.at(0, 0, a.height / 2.0);
			if (center != null) {
				int radius = (int) Math.ceil(360 * a.scale + 100);
				Rectangle bounds = new Rectangle(center.getX() - radius, center.getY() - radius, radius * 2, radius * 2);
				region = region == null ? bounds : region.union(bounds);
			}
			if (config.fxTrail()) {
				for (FootstepTrail.Mark mark : target.trail.marks) {
					Point point = TrailRenderer.project(client, mark, 0, 0, 2);
					if (point != null) {
						Rectangle bounds = new Rectangle(point.getX() - 180, point.getY() - 180, 360, 360);
						region = region == null ? bounds : region.union(bounds);
					}
				}
			}
		}
		return region == null ? new Rectangle() : region.intersection(viewport);
	}

	private void drawEffects(Graphics2D g, Graphics2D raw, EffectDepth depth, long now, double seconds) {
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		int density = clamp(config.fxDensity(), 4, 40);
		double size = clamp(config.fxParticleSize(), 50, 200) / 100.0;
		EffectTheme theme = config.fxTheme();
		for (CosmeticsManager.Target target : manager.targets()) {
			if (!manager.eligible(target.actor)) { continue; }
			if (depth != null) { depth.reset(); }
			if (config.fxTrail() && (!target.pet || config.fxPetTrail())) {
				trails.render(g, client, target.trail, target.pet ? config.fxPetTrailStyle() : config.fxTrailStyle(), theme, config, now);
			}
			EffectAnchor a = new EffectAnchor(client, target.actor);
			Point center = a.at(0, 0, a.height / 2.0);
			if (center == null || !g.getClipBounds().intersects(center.getX() - 120, center.getY() - 120, 240, 240)) { continue; }
			auras.render(g, a, target.pet ? config.fxPetAura() : config.fxAura(), theme, config, seconds, target.pet);
			if (target.pet) {
				particles.render(g, a, theme, seconds + 1, Math.max(4, density / 3), size * .7, 0, 0, a.height * .5, 12);
			} else {
				if (config.fxGearGlow()) {
					if (depth == null) { outlines.drawOutline(target.actor, 1, alpha(theme.color(), .55), 1); }
					else { occludedOutline.draw(raw, target.actor, alpha(theme.color(), .55), depth.scene); depth.reset(); }
				}
				gear.render(g, a, target, config, now, seconds);
				if (config.fxWeapon() && config.fxWeaponStyle() == WeaponStyle.THEME_MOTES && target.composition != null && target.composition.getEquipmentId(KitType.WEAPON) >= 0) {
					int side = clamp(config.fxWeaponSide(), -128, 128), forward = clamp(config.fxWeaponForward(), -128, 128);
					int height = clamp(config.fxWeaponHeight(), 0, 300), length = clamp(config.fxWeaponLength(), 0, 200);
					particles.render(g, a, theme, seconds, density, size, side, forward, height, length);
					if (config.fxDebug()) {
						g.setColor(Color.GREEN); g.setStroke(new BasicStroke(1));
						line(g, a.at(side, forward, height), a.at(side, forward, height + length));
					}
				}
			}
			if (config.fxDebug()) {
				g.setColor(Color.GREEN); g.setStroke(new BasicStroke(1));
				line(g, a.at(-8, 0, 0), a.at(8, 0, 0));
				line(g, a.at(0, -8, 0), a.at(0, 8, 0));
				g.setColor(alpha(Color.GREEN, .35));
				ring(g, (x, y) -> a.at(x, y, 1), a.radius(config.fxAuraRadius(), target.pet), 0, 24);
			}
		}
	}
}
