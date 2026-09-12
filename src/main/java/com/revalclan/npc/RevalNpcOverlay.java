package com.revalclan.npc;

import com.revalclan.RevalClanConfig;
import com.revalclan.util.TextWrap;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

import javax.inject.Inject;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.util.List;

/**
 * Draws what a {@link net.runelite.api.RuneLiteObject} cannot: the fake NPC's
 * name on hover and its spoken line above its head. Real NPCs get both from the
 * engine; a client-side object is only a model, so we paint them ourselves.
 */
public class RevalNpcOverlay extends Overlay {
	private static final Color NAME = new Color(255, 255, 0);
	private static final Color SPEECH = Color.WHITE;
	private static final Color DEBUG_BOX = new Color(0, 255, 255, 120);

	/** Clearance above the model, and the widest a spoken line gets before wrapping. */
	private static final int HEAD_GAP = 20;
	private static final int SPEECH_WIDTH = 240;

	private final Client client;
	private final RevalClanConfig config;
	private final RevalNpcManager manager;

	@Inject
	public RevalNpcOverlay(Client client, RevalClanConfig config, RevalNpcManager manager) {
		this.client = client;
		this.config = config;
		this.manager = manager;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	@Override
	public Dimension render(Graphics2D g) {
		if (!config.npcEnabled()) {
			return null;
		}
		RevalNpc npc = manager.getNpc();
		LocalPoint lp = npc.getLocalPoint();
		if (lp == null) {
			return null;
		}

		if (config.npcDebug()) {
			Shape clickbox = npc.getClickbox();
			if (clickbox != null) {
				OverlayUtil.renderPolygon(g, clickbox, DEBUG_BOX, DEBUG_BOX, new BasicStroke(1));
			}
		}

		g.setFont(FontManager.getRunescapeFont());
		FontMetrics fm = g.getFontMetrics();
		int top = npc.getModelHeight() + HEAD_GAP;

		if (manager.isHovered()) {
			drawCentered(g, lp, RevalNpcScript.NAME, top, NAME);
			// Speech sits above the name so the two never overlap
			top += fm.getHeight();
		}

		String speech = manager.getSpeech();
		if (speech != null) {
			List<String> lines = TextWrap.wrap(speech, fm, SPEECH_WIDTH);
			// Bottom-up: the last line sits closest to the head
			for (int i = 0; i < lines.size(); i++) {
				String line = lines.get(lines.size() - 1 - i);
				drawCentered(g, lp, line, top, SPEECH, i * fm.getHeight());
			}
		}
		return null;
	}

	private void drawCentered(Graphics2D g, LocalPoint lp, String text, int zOffset, Color color) {
		drawCentered(g, lp, text, zOffset, color, 0);
	}

	/** {@code lift} raises the line by screen pixels, for stacking wrapped text. */
	private void drawCentered(Graphics2D g, LocalPoint lp, String text, int zOffset, Color color, int lift) {
		Point at = Perspective.getCanvasTextLocation(client, g, lp, text, zOffset);
		if (at == null) {
			return;
		}
		OverlayUtil.renderTextLocation(g, new Point(at.getX(), at.getY() - lift), text, color);
	}
}
