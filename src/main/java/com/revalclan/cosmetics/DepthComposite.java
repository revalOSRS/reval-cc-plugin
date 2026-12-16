package com.revalclan.cosmetics;

import java.awt.Composite;
import java.awt.CompositeContext;
import java.awt.RenderingHints;
import java.awt.image.ColorModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;

/** Source-over compositing into our own ARGB layer, rejecting only pixels behind scene geometry. */
final class DepthComposite implements Composite {
	private final EffectDepth depth;
	DepthComposite(EffectDepth depth) { this.depth = depth; }
	@Override public CompositeContext createContext(ColorModel source, ColorModel destination, RenderingHints hints) {
		return new CompositeContext() {
			@Override public void dispose() {}
			@Override public void compose(Raster src, Raster dst, WritableRaster out) {
				Object sourcePixel = null, destinationPixel = null, result = null;
				int offsetX = dst.getMinX() - dst.getSampleModelTranslateX() + depth.scene.x;
				int offsetY = dst.getMinY() - dst.getSampleModelTranslateY() + depth.scene.y;
				for (int y = 0; y < out.getHeight(); y++) {
					for (int x = 0; x < out.getWidth(); x++) {
						sourcePixel = src.getDataElements(src.getMinX() + x, src.getMinY() + y, sourcePixel);
						destinationPixel = dst.getDataElements(dst.getMinX() + x, dst.getMinY() + y, destinationPixel);
						int s = source.getRGB(sourcePixel), d = destination.getRGB(destinationPixel), sa = s >>> 24;
						int color = d;
						if (sa != 0 && !depth.hidden(x + offsetX, y + offsetY)) {
							int da = d >>> 24, remainder = da * (255 - sa), alpha = sa + (remainder + 127) / 255;
							int red = (((s >> 16) & 255) * sa + (((d >> 16) & 255) * remainder + 127) / 255) / alpha;
							int green = (((s >> 8) & 255) * sa + (((d >> 8) & 255) * remainder + 127) / 255) / alpha;
							int blue = ((s & 255) * sa + ((d & 255) * remainder + 127) / 255) / alpha;
							color = alpha << 24 | Math.min(255, red) << 16 | Math.min(255, green) << 8 | Math.min(255, blue);
						}
						result = destination.getDataElements(color, result);
						out.setDataElements(out.getMinX() + x, out.getMinY() + y, result);
					}
				}
			}
		};
	}
}
