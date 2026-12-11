package com.revalclan.ui.leaguesbingo;

import com.revalclan.api.leaguesbingo.LeaguesBingoResponse.Tile;
import com.revalclan.ui.components.Labels;
import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.Colors;
import net.runelite.client.ui.FontManager;

import javax.swing.JComponent;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

/**
 * One square of a Leagues Bingo board. Paints the same states the homepage
 * uses: completed (green), in progress (amber bar), untouched, filler for an
 * empty position, and a lock while tiles are still hidden.
 */
public class TileCell extends JComponent {
	public enum State { COMPLETED, IN_PROGRESS, NOT_STARTED, FILLER, HIDDEN }

	/** The shared success green (76, 175, 80); not themed. */
	public static final Color COMPLETED = UIConstants.SUCCESS_COLOR;
	public static final Color IN_PROGRESS = new Color(245, 158, 11);
	/** Teammates' "working on it" badge and name dots. */
	public static final Color CLAIM_TEAMMATE = new Color(226, 226, 220);

	private final Tile tile;
	private final State state;
	private final int percent;
	private final Color accent;
	private final int size;

	private Image icon;
	/** The icon cropped and scaled for the current tile size and screen scale. */
	private BufferedImage scaledIcon;
	private double scaledFor;
	private boolean hovered;
	private boolean selected;
	private boolean dimmed;
	/** Teammates marked as working on this tile (own team only); 0 = no badge. */
	private int claimCount;
	private boolean claimedByMe;

	public TileCell(Tile tile, State state, int percent, Color accent, int size) {
		this.tile = tile;
		this.state = state;
		this.percent = percent;
		this.accent = accent;
		this.size = size;
		Dimension d = new Dimension(size, size);
		setPreferredSize(d);
		setMinimumSize(d);
		setMaximumSize(d);
		setOpaque(false);
		if (tile != null) {
			setToolTipText(tile.getTask());
		}
	}

	public Tile getTile() {
		return tile;
	}

	public void setIcon(Image icon) {
		this.icon = icon;
		scaledIcon = null;
		repaint();
	}

	public void setHovered(boolean hovered) {
		this.hovered = hovered;
		repaint();
	}

	public void setSelected(boolean selected) {
		this.selected = selected;
		repaint();
	}

	/**
	 * "Working on it" badge: how many teammates claimed this tile, gold when
	 * one of them is the viewer. Tooltip lists the names.
	 */
	public void setClaims(int count, boolean mine, String names) {
		this.claimCount = count;
		this.claimedByMe = mine;
		if (tile != null) {
			setToolTipText(count > 0 ? "<html>" + Labels.escapeHtml(tile.getTask()) + "<br>Working on it: " + Labels.escapeHtml(names) + "</html>" : tile.getTask());
		}
		repaint();
	}

	public void setDimmed(boolean dimmed) {
		this.dimmed = dimmed;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		if (dimmed) {
			g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
		}

		int w = getWidth();
		int h = getHeight();
		int arc = Math.max(6, size / 6);
		RoundRectangle2D shape = new RoundRectangle2D.Float(0.5f, 0.5f, w - 1, h - 1, arc, arc);

		Color fill;
		Color border;
		switch (state) {
			case COMPLETED:
				fill = Colors.withAlpha(COMPLETED, hovered ? 70 : 45);
				border = Colors.withAlpha(COMPLETED, 150);
				break;
			case IN_PROGRESS:
				fill = Colors.withAlpha(IN_PROGRESS, hovered ? 55 : 30);
				border = Colors.withAlpha(IN_PROGRESS, 130);
				break;
			case FILLER:
				fill = UIConstants.ROW_BG;
				border = Colors.withAlpha(UIConstants.BORDER_COLOR, 90);
				break;
			case HIDDEN:
				fill = UIConstants.ROW_BG;
				border = UIConstants.BORDER_COLOR;
				break;
			default:
				fill = hovered ? UIConstants.CARD_HOVER : UIConstants.CARD_BG;
				border = UIConstants.BORDER_COLOR;
		}

		g2.setColor(fill);
		g2.fill(shape);

		if (state == State.FILLER) {
			paintWeave(g2, w, h, arc);
		} else if (state == State.HIDDEN) {
			paintLock(g2, w, h);
		} else if (icon != null) {
			paintIcon(g2, w, h);
		} else if (tile != null) {
			paintPosition(g2, w, h);
		}

		if (state == State.IN_PROGRESS) {
			int barH = Math.max(3, size / 14);
			int barW = (int) Math.round((w - 6) * Math.max(percent, BoardStats.MIN_VISIBLE_PERCENT) / 100d);
			g2.setColor(Colors.withAlpha(IN_PROGRESS, 60));
			g2.fillRoundRect(3, h - barH - 3, w - 6, barH, barH, barH);
			g2.setColor(IN_PROGRESS);
			g2.fillRoundRect(3, h - barH - 3, barW, barH, barH, barH);
		}

		g2.setStroke(new BasicStroke(selected ? 2f : 1f));
		g2.setColor(selected ? accent : border);
		g2.draw(shape);

		// Completed tiles read through their green fill and border; only open
		// tiles carry a corner badge, the "working on it" one.
		if (state != State.COMPLETED && claimCount > 0) {
			paintClaimBadge(g2);
		}

		g2.dispose();
	}

	private void paintIcon(Graphics2D g2, int w, int h) {
		// Item sprites are 36x32 pixel art; a 7x7 board's tiles are smaller
		// than that. Crop the transparent margin, then shrink in halving steps
		// to the screen's real pixels: one bilinear pass from 36 to ~18 px
		// drops whole rows and looks broken.
		double screenScale = g2.getTransform().getScaleX();
		if (scaledIcon == null || scaledFor != screenScale) {
			scaledIcon = IconScaler.fit(icon, (int) Math.round(Math.min(w, h) * 0.8), screenScale);
			scaledFor = screenScale;
		}
		if (scaledIcon == null) return;
		int iw = (int) Math.round(scaledIcon.getWidth() / screenScale);
		int ih = (int) Math.round(scaledIcon.getHeight() / screenScale);
		int x = (w - iw) / 2;
		int y = (h - ih) / 2 - (state == State.IN_PROGRESS ? 2 : 0);
		g2.drawImage(scaledIcon, x, y, iw, ih, null);
	}

	private void paintPosition(Graphics2D g2, int w, int h) {
		g2.setFont(FontManager.getRunescapeSmallFont());
		g2.setColor(UIConstants.TEXT_MUTED);
		FontMetrics fm = g2.getFontMetrics();
		String text = tile.getPosition() != null ? tile.getPosition() : "";
		g2.drawString(text, (w - fm.stringWidth(text)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2);
	}

	private void paintWeave(Graphics2D g2, int w, int h, int arc) {
		g2.setClip(new RoundRectangle2D.Float(1, 1, w - 2, h - 2, arc, arc));
		g2.setColor(Colors.withAlpha(accent, 22));
		g2.setStroke(new BasicStroke(1f));
		for (int i = -h; i < w + h; i += 6) {
			g2.drawLine(i, h, i + h, 0);
		}
		g2.setClip(null);
	}

	private void paintLock(Graphics2D g2, int w, int h) {
		int bw = Math.max(8, size / 4);
		int bh = Math.max(6, size / 5);
		int x = (w - bw) / 2;
		int y = (h - bh) / 2 + bh / 4;
		g2.setColor(UIConstants.TEXT_MUTED);
		g2.fillRoundRect(x, y, bw, bh, 3, 3);
		g2.setStroke(new BasicStroke(2f));
		int r = bw / 2 - 1;
		g2.drawArc(x + 1, y - r, bw - 2, r * 2, 0, 180);
	}

	/**
	 * Disc in the top-left corner: a person for one claimer, the count for
	 * more. Gold when the viewer is one of them, near-white otherwise, so it
	 * reads the same on every team colour. The glyphs are pixel art drawn on
	 * whole pixels, so they stay sharp at the small sizes the panel allows.
	 */
	private void paintClaimBadge(Graphics2D g2) {
		String[][] glyphs = claimCount == 1
			? new String[][] { PixelGlyphs.PERSON }
			: claimCount > 9 ? new String[][] { PixelGlyphs.digit(9), PixelGlyphs.PLUS } : new String[][] { PixelGlyphs.digit(claimCount) };
		int inkW = -1;
		int inkH = 0;
		for (String[] glyph : glyphs) {
			inkW += glyph[0].length() + 1;
			inkH = Math.max(inkH, glyph.length);
		}
		int bh = 11;
		int bw = Math.max(bh, inkW + 4);
		int x = 2;
		int y = 2;
		g2.setComposite(AlphaComposite.SrcOver);
		g2.setColor(Colors.withAlpha(Color.BLACK, 150));
		g2.fillRoundRect(x - 1, y - 1, bw + 2, bh + 2, bh + 2, bh + 2);
		g2.setColor(claimedByMe ? UIConstants.ACCENT_GOLD : CLAIM_TEAMMATE);
		g2.fillRoundRect(x, y, bw, bh, bh, bh);

		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
		g2.setColor(UIConstants.BACKGROUND);
		int gx = x + (bw - inkW) / 2;
		int gy = y + (bh - inkH) / 2;
		for (String[] glyph : glyphs) {
			PixelGlyphs.paint(g2, glyph, gx, gy);
			gx += glyph[0].length() + 1;
		}
	}

	/** Hand-drawn glyphs for the claim badge: rows of '#' (ink) and '.' (clear). */
	static final class PixelGlyphs {
		static final String[] PERSON = {
			"..###..",
			"..###..",
			"..###..",
			".......",
			".#####.",
			"#######",
			"#######",
		};
		static final String[] PLUS = {
			"...",
			"...",
			".#.",
			"###",
			".#.",
			"...",
			"...",
		};
		private static final String[][] DIGITS = {
			{ ".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###." },
			{ "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###." },
			{ ".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####" },
			{ ".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###." },
			{ "...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#." },
			{ "#####", "#....", "####.", "....#", "....#", "#...#", ".###." },
			{ "..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###." },
			{ "#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..." },
			{ ".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###." },
			{ ".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.." },
		};

		private PixelGlyphs() {
		}

		static String[] digit(int n) {
			return DIGITS[n];
		}

		static void paint(Graphics2D g2, String[] glyph, int x, int y) {
			for (int row = 0; row < glyph.length; row++) {
				for (int col = 0; col < glyph[row].length(); col++) {
					if (glyph[row].charAt(col) == '#') g2.fillRect(x + col, y + row, 1, 1);
				}
			}
		}
	}
}
