package com.revalclan.cosmetics;

import net.runelite.api.Actor;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** A one-pixel model silhouette using the same scene-depth test as particles. */
final class OccludedOutline {
	private float[] mask;
	private BufferedImage image;
	void draw(Graphics2D graphics, Actor actor, Color color, SceneDepth scene) {
		SceneDepth actorDepth = new SceneDepth(scene.client, new Rectangle(scene.x, scene.y, scene.width, scene.height), mask);
		actorDepth.actor(actor); mask = actorDepth.inverse;
		if (image == null || image.getWidth() != scene.width || image.getHeight() != scene.height) {
			image = new BufferedImage(scene.width, scene.height, BufferedImage.TYPE_INT_ARGB);
		}
		int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData(); Arrays.fill(pixels, 0);
		for (int y = 1; y < scene.height - 1; y++) {
			for (int x = 1; x < scene.width - 1; x++) {
				int i = y * scene.width + x;
				if (mask[i] != 0) { continue; }
				float depth = Math.max(Math.max(mask[i - 1], mask[i + 1]), Math.max(mask[i - scene.width], mask[i + scene.width]));
				if (depth != 0 && !scene.hidden(x + scene.x, y + scene.y, depth)) { pixels[i] = color.getRGB(); }
			}
		}
		graphics.drawImage(image, scene.x, scene.y, null);
	}
}
