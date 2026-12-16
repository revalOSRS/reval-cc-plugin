package com.revalclan.cosmetics;

import java.awt.*;
import java.awt.font.GlyphVector;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.text.AttributedCharacterIterator;

/** Keeps existing effect drawing code while supplying a depth surface for every primitive. */
final class DepthGraphics extends Graphics2D {
	private final Graphics2D delegate;
	private final EffectDepth depth;
	DepthGraphics(Graphics2D delegate, EffectDepth depth) {
		this.delegate = delegate; this.depth = depth; delegate.setComposite(new DepthComposite(depth));
	}
	@Override public void draw(Shape shape) { depth.prepare(shape, false); delegate.draw(shape); }
	@Override public void fill(Shape shape) { depth.prepare(shape, true); delegate.fill(shape); }
	@Override public void drawLine(int x1, int y1, int x2, int y2) { depth.prepare(new Line2D.Double(x1, y1, x2, y2), false); delegate.drawLine(x1, y1, x2, y2); }
	@Override public void fillRect(int x, int y, int width, int height) { depth.prepare(new Rectangle(x, y, width, height), true); delegate.fillRect(x, y, width, height); }
	@Override public void clearRect(int x, int y, int width, int height) { delegate.clearRect(x, y, width, height); }
	@Override public void drawPolygon(int[] x, int[] y, int count) { draw(new Polygon(x, y, count)); }
	@Override public void fillPolygon(int[] x, int[] y, int count) { fill(new Polygon(x, y, count)); }
	@Override public void drawPolyline(int[] x, int[] y, int count) {
		Path2D path = new Path2D.Double();
		for (int i = 0; i < count; i++) { if (i == 0) { path.moveTo(x[i], y[i]); } else { path.lineTo(x[i], y[i]); } }
		draw(path);
	}
	@Override public void drawString(String text, int x, int y) { depth.prepare(null, false); delegate.drawString(text, x, y); }
	@Override public void drawString(String text, float x, float y) { depth.prepare(null, false); delegate.drawString(text, x, y); }
	@Override public void drawString(AttributedCharacterIterator text, int x, int y) { depth.prepare(null, false); delegate.drawString(text, x, y); }
	@Override public void drawString(AttributedCharacterIterator text, float x, float y) { depth.prepare(null, false); delegate.drawString(text, x, y); }
	@Override public void drawGlyphVector(GlyphVector glyphs, float x, float y) { depth.prepare(null, false); delegate.drawGlyphVector(glyphs, x, y); }
	@Override public Graphics create() { return new DepthGraphics((Graphics2D) delegate.create(), depth); }
	@Override public void dispose() { delegate.dispose(); }
	@Override public void translate(int p0, int p1) { delegate.translate(p0, p1); }
	@Override public void translate(double p0, double p1) { delegate.translate(p0, p1); }
	@Override public java.awt.Paint getPaint() { return delegate.getPaint(); }
	@Override public void setPaint(java.awt.Paint p0) { delegate.setPaint(p0); }
	@Override public boolean drawImage(java.awt.Image p0, java.awt.geom.AffineTransform p1, java.awt.image.ImageObserver p2) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2); }
	@Override public void drawImage(java.awt.image.BufferedImage p0, java.awt.image.BufferedImageOp p1, int p2, int p3) { depth.prepare(null, false); delegate.drawImage(p0, p1, p2, p3); }
	@Override public void drawRenderedImage(java.awt.image.RenderedImage p0, java.awt.geom.AffineTransform p1) { depth.prepare(null, false); delegate.drawRenderedImage(p0, p1); }
	@Override public void drawRenderableImage(java.awt.image.renderable.RenderableImage p0, java.awt.geom.AffineTransform p1) { depth.prepare(null, false); delegate.drawRenderableImage(p0, p1); }
	@Override public java.awt.GraphicsConfiguration getDeviceConfiguration() { return delegate.getDeviceConfiguration(); }
	@Override public void setComposite(java.awt.Composite p0) { delegate.setComposite(p0); }
	@Override public void setStroke(java.awt.Stroke p0) { delegate.setStroke(p0); }
	@Override public void setRenderingHint(java.awt.RenderingHints.Key p0, java.lang.Object p1) { delegate.setRenderingHint(p0, p1); }
	@Override public java.lang.Object getRenderingHint(java.awt.RenderingHints.Key p0) { return delegate.getRenderingHint(p0); }
	@Override public void setRenderingHints(java.util.Map<?, ?> p0) { delegate.setRenderingHints(p0); }
	@Override public void addRenderingHints(java.util.Map<?, ?> p0) { delegate.addRenderingHints(p0); }
	@Override public java.awt.RenderingHints getRenderingHints() { return delegate.getRenderingHints(); }
	@Override public void shear(double p0, double p1) { delegate.shear(p0, p1); }
	@Override public void setTransform(java.awt.geom.AffineTransform p0) { delegate.setTransform(p0); }
	@Override public java.awt.geom.AffineTransform getTransform() { return delegate.getTransform(); }
	@Override public java.awt.Composite getComposite() { return delegate.getComposite(); }
	@Override public void setBackground(java.awt.Color p0) { delegate.setBackground(p0); }
	@Override public java.awt.Color getBackground() { return delegate.getBackground(); }
	@Override public java.awt.Stroke getStroke() { return delegate.getStroke(); }
	@Override public void clip(java.awt.Shape p0) { delegate.clip(p0); }
	@Override public java.awt.font.FontRenderContext getFontRenderContext() { return delegate.getFontRenderContext(); }
	@Override public void scale(double p0, double p1) { delegate.scale(p0, p1); }
	@Override public void transform(java.awt.geom.AffineTransform p0) { delegate.transform(p0); }
	@Override public void rotate(double p0, double p1, double p2) { delegate.rotate(p0, p1, p2); }
	@Override public void rotate(double p0) { delegate.rotate(p0); }
	@Override public boolean hit(java.awt.Rectangle p0, java.awt.Shape p1, boolean p2) { return delegate.hit(p0, p1, p2); }
	@Override public java.awt.Color getColor() { return delegate.getColor(); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, int p3, int p4, java.awt.Color p5, java.awt.image.ImageObserver p6) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3, p4, p5, p6); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, java.awt.Color p3, java.awt.image.ImageObserver p4) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3, p4); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, int p3, int p4, java.awt.image.ImageObserver p5) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3, p4, p5); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, java.awt.image.ImageObserver p9) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3, p4, p5, p6, p7, p8, p9); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, int p3, int p4, int p5, int p6, int p7, int p8, java.awt.Color p9, java.awt.image.ImageObserver p10) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3, p4, p5, p6, p7, p8, p9, p10); }
	@Override public boolean drawImage(java.awt.Image p0, int p1, int p2, java.awt.image.ImageObserver p3) { depth.prepare(null, false); return delegate.drawImage(p0, p1, p2, p3); }
	@Override public void clipRect(int p0, int p1, int p2, int p3) { delegate.clipRect(p0, p1, p2, p3); }
	@Override public java.awt.Font getFont() { return delegate.getFont(); }
	@Override public java.awt.FontMetrics getFontMetrics(java.awt.Font p0) { return delegate.getFontMetrics(p0); }
	@Override public java.awt.Rectangle getClipBounds() { return delegate.getClipBounds(); }
	@Override public void setPaintMode() { delegate.setPaintMode(); }
	@Override public void setXORMode(java.awt.Color p0) { delegate.setXORMode(p0); }
	@Override public void setFont(java.awt.Font p0) { delegate.setFont(p0); }
	@Override public void setClip(int p0, int p1, int p2, int p3) { delegate.setClip(p0, p1, p2, p3); }
	@Override public void setClip(java.awt.Shape p0) { delegate.setClip(p0); }
	@Override public java.awt.Shape getClip() { return delegate.getClip(); }
	@Override public void copyArea(int p0, int p1, int p2, int p3, int p4, int p5) { delegate.copyArea(p0, p1, p2, p3, p4, p5); }
	@Override public void drawRoundRect(int p0, int p1, int p2, int p3, int p4, int p5) { depth.prepare(null, false); delegate.drawRoundRect(p0, p1, p2, p3, p4, p5); }
	@Override public void fillRoundRect(int p0, int p1, int p2, int p3, int p4, int p5) { depth.prepare(null, false); delegate.fillRoundRect(p0, p1, p2, p3, p4, p5); }
	@Override public void drawOval(int p0, int p1, int p2, int p3) { depth.prepare(null, false); delegate.drawOval(p0, p1, p2, p3); }
	@Override public void fillOval(int p0, int p1, int p2, int p3) { depth.prepare(null, false); delegate.fillOval(p0, p1, p2, p3); }
	@Override public void drawArc(int p0, int p1, int p2, int p3, int p4, int p5) { depth.prepare(null, false); delegate.drawArc(p0, p1, p2, p3, p4, p5); }
	@Override public void fillArc(int p0, int p1, int p2, int p3, int p4, int p5) { depth.prepare(null, false); delegate.fillArc(p0, p1, p2, p3, p4, p5); }
	@Override public void setColor(java.awt.Color p0) { delegate.setColor(p0); }
}
