package com.revalclan.ui.components;

import com.revalclan.util.Colors;
import net.runelite.client.ui.FontManager;

import javax.swing.JButton;
import java.awt.*;

/** Secondary action: tinted fill and a 1px outline in the accent colour (Withdraw, Remove, Edit). */
public class OutlineButton extends JButton {
	private final Color color;

	public OutlineButton(String text, Color color) {
		super(text);
		this.color = color;
		setFont(FontManager.getRunescapeSmallFont());
		setForeground(color);
		setBorderPainted(false);
		setContentAreaFilled(false);
		setFocusPainted(false);
		setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		int alpha = getModel().isPressed() ? 70 : getModel().isRollover() ? 50 : 22;
		g2.setColor(Colors.withAlpha(color, alpha));
		g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
		g2.setColor(Colors.withAlpha(color, 170));
		g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
		g2.dispose();
		super.paintComponent(g);
	}
}
