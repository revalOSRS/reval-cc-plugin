package com.revalclan.ui.leaguesbingo;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** Shrinks small pixel-art sprites without the broken look of a one-pass downscale. */
final class IconScaler {
	private IconScaler() {
	}

	/**
	 * The sprite cropped to its visible pixels and fitted into a {@code box}
	 * (logical px) square at {@code screenScale}; never enlarged past 1:1 on
	 * screen. Null while the image has no visible pixels (not loaded yet).
	 */
	static BufferedImage fit(Image image, int box, double screenScale) {
		BufferedImage src = crop(toBuffered(image));
		if (src == null) return null;
		int target = (int) Math.round(box * screenScale);
		double scale = Math.min(1d, Math.min((double) target / src.getWidth(), (double) target / src.getHeight()));
		int tw = Math.max(1, (int) Math.round(src.getWidth() * scale));
		int th = Math.max(1, (int) Math.round(src.getHeight() * scale));
		BufferedImage out = src;
		while (out.getWidth() != tw || out.getHeight() != th) {
			int nw = Math.max(tw, out.getWidth() / 2);
			int nh = Math.max(th, out.getHeight() / 2);
			out = draw(out, nw, nh);
		}
		return out;
	}

	private static BufferedImage toBuffered(Image image) {
		int w = image.getWidth(null);
		int h = image.getHeight(null);
		if (w <= 0 || h <= 0) return null;
		return image instanceof BufferedImage ? (BufferedImage) image : draw(image, w, h);
	}

	private static BufferedImage crop(BufferedImage img) {
		if (img == null) return null;
		int minX = img.getWidth(), minY = img.getHeight(), maxX = -1, maxY = -1;
		for (int y = 0; y < img.getHeight(); y++) {
			for (int x = 0; x < img.getWidth(); x++) {
				if ((img.getRGB(x, y) >>> 24) > 16) {
					minX = Math.min(minX, x);
					minY = Math.min(minY, y);
					maxX = Math.max(maxX, x);
					maxY = Math.max(maxY, y);
				}
			}
		}
		return maxX < 0 ? null : img.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
	}

	private static BufferedImage draw(Image src, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}
}
