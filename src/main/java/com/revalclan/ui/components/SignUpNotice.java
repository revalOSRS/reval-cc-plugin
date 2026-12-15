package com.revalclan.ui.components;

import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.Colors;
import com.revalclan.util.NumberFmt;
import net.runelite.client.ui.FontManager;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Pop-up shown right after signing up (and from the Pay button): the buy-in
 * still to pay, and/or the message the admin wrote for the event.
 * The Events panel shows it as an overlay inside the side panel, never as a
 * window, so it can't take focus or input away from the game.
 */
public class SignUpNotice extends JPanel {
	/** The only ranks that take buy-ins: Owner (gold key) and Deputy owner (silver key). */
	public static final String[][] PAY_TO = {{"owner", "Owner"}, {"deputy_owner", "Deputy owner"}};

	private final Color accent;

	/**
	 * buyInGp and message may each be null (not both). iconFor fills a label with a rank's
	 * in-game clan icon (ClanRankIconResolver.apply in the client).
	 */
	public SignUpNotice(String eventName, Long buyInGp, String message,
						java.util.function.BiConsumer<String, JLabel> iconFor, Runnable onClose) {
		boolean buyIn = buyInGp != null && buyInGp > 0;
		accent = buyIn ? UIConstants.ACCENT_GOLD : UIConstants.ACCENT_BLUE;
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);
		setBorder(new EmptyBorder(16, 16, 14, 16));

		JLabel done = Labels.small("Signed up for " + eventName, UIConstants.ACCENT_GREEN);
		done.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(done);
		add(Box.createRigidArea(new Dimension(0, 10)));
		if (buyIn) addBuyIn(buyInGp, iconFor);
		if (message != null) {
			JLabel text = Labels.wrapped(message, FontManager.getRunescapeSmallFont(), UIConstants.TEXT_PRIMARY, 165);
			text.setAlignmentX(Component.CENTER_ALIGNMENT);
			add(text);
			add(Box.createRigidArea(new Dimension(0, 14)));
		}

		JButton ok = new AccentButton("Got it", accent);
		if (buyIn) ok.setForeground(new Color(25, 20, 10));
		ok.setAlignmentX(Component.CENTER_ALIGNMENT);
		ok.setMaximumSize(new Dimension(140, 28));
		ok.setPreferredSize(new Dimension(140, 28));
		ok.addActionListener(e -> onClose.run());
		add(ok);
	}

	private void addBuyIn(long buyInGp, java.util.function.BiConsumer<String, JLabel> iconFor) {
		JLabel title = Labels.bold("Now pay the buy-in", UIConstants.TEXT_PRIMARY);
		title.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(title);
		add(Box.createRigidArea(new Dimension(0, 8)));

		JLabel amount = Labels.label(NumberFmt.group(buyInGp) + " gp", FontManager.getRunescapeBoldFont().deriveFont(24f), UIConstants.ACCENT_GOLD);
		amount.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(amount);
		add(Box.createRigidArea(new Dimension(0, 8)));

		JLabel how = Labels.small("Trade it only to these ranks:", UIConstants.TEXT_SECONDARY);
		how.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(how);
		add(Box.createRigidArea(new Dimension(0, 6)));

		JPanel ranks = new JPanel(new GridLayout(2, 1, 0, 4));
		ranks.setOpaque(false);
		ranks.setAlignmentX(Component.CENTER_ALIGNMENT);
		for (String[] rank : PAY_TO) {
			RoundedPanel chip = new RoundedPanel(new FlowLayout(FlowLayout.CENTER, 6, 5), 8);
			chip.setBackground(UIConstants.ROW_BG);
			JLabel icon = new JLabel();
			icon.setPreferredSize(new Dimension(13, 13));
			iconFor.accept(rank[0], icon);
			chip.add(icon);
			chip.add(Labels.bold(rank[1], UIConstants.TEXT_PRIMARY));
			ranks.add(chip);
		}
		ranks.setMaximumSize(new Dimension(Integer.MAX_VALUE, ranks.getPreferredSize().height));
		add(ranks);
		add(Box.createRigidArea(new Dimension(0, 8)));

		JLabel warn = Labels.small("Never give it to anyone else.", UIConstants.ERROR_COLOR);
		warn.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(warn);
		JLabel when = Labels.small("Pay before the event starts.", UIConstants.TEXT_MUTED);
		when.setAlignmentX(Component.CENTER_ALIGNMENT);
		add(when);
		add(Box.createRigidArea(new Dimension(0, 14)));
	}

	@Override
	protected void paintComponent(Graphics g) {
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(UIConstants.CARD_BG);
		g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
		g2.setColor(Colors.withAlpha(accent, 140));
		g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
		g2.setColor(accent);
		g2.fillRoundRect(16, 0, getWidth() - 32, 3, 3, 3);
		g2.dispose();
	}
}
