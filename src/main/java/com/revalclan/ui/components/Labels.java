package com.revalclan.ui.components;

import com.revalclan.ui.constants.UIConstants;
import com.revalclan.util.TextWrap;
import net.runelite.client.ui.FontManager;

import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.util.List;

/** Small Swing builders shared by the side panel views. */
public final class Labels {
	private Labels() {
	}

	public static JLabel label(String text, Font font, Color color) {
		JLabel l = new JLabel(text);
		l.setFont(font);
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	public static JLabel small(String text, Color color) {
		return label(text, FontManager.getRunescapeSmallFont(), color);
	}

	public static JLabel bold(String text, Color color) {
		return label(text, FontManager.getRunescapeBoldFont(), color);
	}

	public static JLabel sectionTitle(String text) {
		return bold(text, UIConstants.TEXT_PRIMARY);
	}

	/** HTML-wrapped label; the text is escaped. */
	public static JLabel wrapped(String text, Font font, Color color, int width) {
		// Break lines with the label's real font: Swing's HTML 'width' does not
		// measure the RuneScape fonts the way FontMetrics does, so long words
		// would run past the card edge.
		List<String> lines = TextWrap.wrap(text, new JLabel().getFontMetrics(font), width);
		StringBuilder html = new StringBuilder("<html>");
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) html.append("<br>");
			html.append(escapeHtml(lines.get(i)));
		}
		JLabel l = new JLabel(html.append("</html>").toString());
		l.setFont(font);
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	/** HTML-wrapped label from trusted markup (spans for colour). */
	public static JLabel wrappedHtml(String html, Font font, Color color, int width) {
		JLabel l = new JLabel("<html><div style='width:" + width + "px'>" + html + "</div></html>");
		l.setFont(font);
		l.setForeground(color);
		l.setAlignmentX(Component.LEFT_ALIGNMENT);
		return l;
	}

	public static String escapeHtml(String text) {
		return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Cuts text to fit maxWidth pixels in the given font, adding an ellipsis. */
	public static String ellipsize(String text, Font font, int maxWidth) {
		if (text == null) return "";
		FontMetrics fm = new JLabel().getFontMetrics(font);
		if (fm.stringWidth(text) <= maxWidth) return text;
		int end = text.length();
		while (end > 1 && fm.stringWidth(text.substring(0, end).trim() + "...") > maxWidth) end--;
		return text.substring(0, end).trim() + "...";
	}

	/** Transparent panel stacking its children vertically. */
	public static JPanel column() {
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		p.setOpaque(false);
		return p;
	}

	/** Left/right pair on one line. */
	public static JPanel row() {
		JPanel p = new JPanel(new BorderLayout(6, 0));
		p.setOpaque(false);
		p.setAlignmentX(Component.LEFT_ALIGNMENT);
		return p;
	}

	/** Left-aligned flow of small pieces (name, badges). */
	public static JPanel flow() {
		JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
		p.setOpaque(false);
		return p;
	}

	/** Read-only word-wrapping small-font text that blends into its card. */
	public static JTextArea textArea(String text, Color color) {
		JTextArea area = new JTextArea(text);
		area.setFont(FontManager.getRunescapeSmallFont());
		area.setForeground(color);
		area.setEditable(false);
		area.setFocusable(false);
		area.setLineWrap(true);
		area.setWrapStyleWord(true);
		area.setOpaque(false);
		area.setBorder(null);
		area.setMargin(new Insets(0, 0, 0, 0));
		area.setAlignmentX(Component.LEFT_ALIGNMENT);
		return area;
	}

	public static JComponent centered(JComponent inner) {
		JPanel wrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 12));
		wrap.setOpaque(false);
		wrap.setAlignmentX(Component.LEFT_ALIGNMENT);
		wrap.add(inner);
		return wrap;
	}
}
