package com.revalclan.ui.components;

import com.revalclan.ui.constants.UIConstants;

import javax.swing.JButton;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

/** Navigation button with a rounded, outlined background during a season. */
public class SeasonalTabButton extends JButton {
	private boolean dot;

	public SeasonalTabButton(String text) {
		super(text);
		if (UIConstants.isSeasonal()) {
			setContentAreaFilled(false);
			setOpaque(false);
			setRolloverEnabled(true);
			setMargin(new Insets(0, 2, 0, 2));
		}
	}

	/** A small gold dot in the corner: something here needs the player. */
	public void setDot(boolean value) {
		if (dot == value) return;
		dot = value;
		repaint();
	}

	@Override
	protected void paintComponent(Graphics g) {
		if (UIConstants.isSeasonal()) {
			Graphics2D background = (Graphics2D) g.create();
			background.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			background.setColor(getModel().isRollover() && !isSelected()
				? UIConstants.CARD_HOVER : getBackground());
			background.fillRoundRect(0, 0, getWidth(), getHeight(), 6, 6);
			if (isSelected()) {
				background.setColor(UIConstants.NAV_TAB_BORDER);
				background.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
			}
			background.dispose();
		}
		super.paintComponent(g);
		SeasonalDecoration.paintTab(g, getWidth(), isSelected(), getText());
		if (dot) {
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(UIConstants.ACCENT_GOLD);
			g2.fillOval(getWidth() - 10, 4, 6, 6);
			g2.dispose();
		}
	}
}
