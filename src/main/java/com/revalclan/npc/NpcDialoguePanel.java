package com.revalclan.npc;

import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.FontTypeFace;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetModelType;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetTextAlignment;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.game.chatbox.ChatboxInput;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.MouseListener;

import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * One page of NPC dialogue, drawn as the game draws it: chathead on the left,
 * speaker's name, the line, and "Click here to continue".
 *
 * <p>The real dialogue interface is opened by the server, so this builds the
 * same thing out of widgets in the chatbox message layer -
 * {@link ChatboxPanelManager} owns the layer, exactly as it does for RuneLite's
 * own text panels. Clicking the chatbox or pressing space/enter continues;
 * escape ends the conversation.
 */
class NpcDialoguePanel extends ChatboxInput implements KeyListener, MouseListener {
	/** Dialogue colours: maroon speaker name, black speech, blue prompt. */
	private static final int NAME_COLOR = 0x800000;
	private static final int TEXT_COLOR = 0x000000;
	private static final int CONTINUE_COLOR = 0x0000BF;

	private static final int LINE_HEIGHT = 16;
	private static final int MAX_LINES = 4;

	private final Client client;
	private final ChatboxPanelManager panelManager;
	private final RevalNpcChathead head;
	private final String speaker;
	private final String text;
	private final Runnable onContinue;
	private final Runnable onAbort;

	/** Guards against a click and a keypress both advancing the same page. */
	private boolean consumed;

	NpcDialoguePanel(Client client, ChatboxPanelManager panelManager, RevalNpcChathead head,
					 String speaker, String text, Runnable onContinue, Runnable onAbort) {
		this.client = client;
		this.panelManager = panelManager;
		this.head = head;
		this.speaker = speaker;
		this.text = text;
		this.onContinue = onContinue;
		this.onAbort = onAbort;
	}

	@Override
	protected void open() {
		Widget container = panelManager.getContainerWidget();
		if (container == null) {
			return;
		}

		Widget model = container.createChild(-1, WidgetType.MODEL);
		model.setModelType(head.getModelType());
		model.setModelId(head.getModelId());
		model.setAnimationId(-1);
		model.setModelZoom(head.getZoom());
		model.setRotationX(head.getRotationX());
		model.setRotationY(head.getRotationY());
		model.setOriginalX(head.getX());
		model.setOriginalY(head.getY());
		model.setOriginalWidth(head.getWidth());
		model.setOriginalHeight(head.getHeight());
		model.revalidate();

		int textLeft = head.getX() + head.getWidth() + 12;

		Widget name = text(container, speaker, NAME_COLOR, FontID.BOLD_12);
		name.setOriginalX(textLeft);
		name.setOriginalY(10);
		name.setOriginalHeight(LINE_HEIGHT);
		name.setWidthMode(WidgetSizeMode.MINUS);
		name.setXTextAlignment(WidgetTextAlignment.CENTER);
		name.revalidate();

		// The widget has to exist before its font can measure anything
		int available = Math.max(120, container.getWidth() - textLeft * 2);
		List<String> lines = wrap(name.getFont(), text, available);

		int y = 10 + LINE_HEIGHT + 6;
		for (String line : lines) {
			Widget row = text(container, line, TEXT_COLOR, FontID.QUILL_8);
			row.setOriginalX(textLeft);
			row.setOriginalY(y);
			row.setOriginalHeight(LINE_HEIGHT);
			row.setWidthMode(WidgetSizeMode.MINUS);
			row.setXTextAlignment(WidgetTextAlignment.CENTER);
			row.revalidate();
			y += LINE_HEIGHT;
		}

		Widget prompt = text(container, "Click here to continue", CONTINUE_COLOR, FontID.QUILL_8);
		prompt.setXPositionMode(WidgetPositionMode.ABSOLUTE_CENTER);
		prompt.setOriginalX(0);
		prompt.setYPositionMode(WidgetPositionMode.ABSOLUTE_BOTTOM);
		prompt.setOriginalY(6);
		prompt.setOriginalHeight(LINE_HEIGHT);
		prompt.setWidthMode(WidgetSizeMode.MINUS);
		prompt.setXTextAlignment(WidgetTextAlignment.CENTER);
		prompt.revalidate();
	}

	private Widget text(Widget container, String value, int color, int fontId) {
		Widget widget = container.createChild(-1, WidgetType.TEXT);
		widget.setText(value);
		widget.setTextColor(color);
		widget.setFontId(fontId);
		widget.setYTextAlignment(WidgetTextAlignment.CENTER);
		widget.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
		widget.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
		return widget;
	}

	/** Greedy wrap measured with the game font the line will be drawn in. */
	private static List<String> wrap(FontTypeFace font, String value, int width) {
		List<String> lines = new ArrayList<>();
		if (value == null || value.trim().isEmpty()) {
			return lines;
		}
		if (font == null) {
			lines.add(value);
			return lines;
		}
		StringBuilder line = new StringBuilder();
		for (String word : value.trim().split("\\s+")) {
			String candidate = line.length() == 0 ? word : line + " " + word;
			if (font.getTextWidth(candidate) <= width || line.length() == 0) {
				line.setLength(0);
				line.append(candidate);
			} else {
				lines.add(line.toString());
				line.setLength(0);
				line.append(word);
				if (lines.size() == MAX_LINES - 1) {
					break;
				}
			}
		}
		if (line.length() > 0 && lines.size() < MAX_LINES) {
			lines.add(line.toString());
		}
		return lines;
	}

	private void advance() {
		if (consumed) {
			return;
		}
		consumed = true;
		onContinue.run();
	}

	private void abort() {
		if (consumed) {
			return;
		}
		consumed = true;
		panelManager.close();
		onAbort.run();
	}

	// ── Input ──────────────────────────────────────────────────────────

	@Override
	public void keyPressed(KeyEvent e) {
		switch (e.getKeyCode()) {
			case KeyEvent.VK_SPACE:
			case KeyEvent.VK_ENTER:
				e.consume();
				advance();
				break;
			case KeyEvent.VK_ESCAPE:
				e.consume();
				abort();
				break;
			default:
				break;
		}
	}

	@Override
	public MouseEvent mousePressed(MouseEvent e) {
		if (e.getButton() != MouseEvent.BUTTON1 || !overChatbox(e)) {
			return e;
		}
		e.consume();
		advance();
		return e;
	}

	/** Only clicks on the dialogue itself continue; the world stays clickable. */
	private boolean overChatbox(MouseEvent e) {
		Widget container = panelManager.getContainerWidget();
		if (container == null) {
			return false;
		}
		Rectangle bounds = container.getBounds();
		return bounds != null && bounds.contains(e.getX(), e.getY());
	}

	@Override
	public void keyTyped(KeyEvent e) {
	}

	@Override
	public void keyReleased(KeyEvent e) {
	}

	@Override
	public MouseEvent mouseClicked(MouseEvent e) {
		return e;
	}

	@Override
	public MouseEvent mouseReleased(MouseEvent e) {
		return e;
	}

	@Override
	public MouseEvent mouseEntered(MouseEvent e) {
		return e;
	}

	@Override
	public MouseEvent mouseExited(MouseEvent e) {
		return e;
	}

	@Override
	public MouseEvent mouseDragged(MouseEvent e) {
		return e;
	}

	@Override
	public MouseEvent mouseMoved(MouseEvent e) {
		return e;
	}
}
