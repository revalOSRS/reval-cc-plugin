package com.revalclan.npc;

import net.runelite.api.Client;
import net.runelite.api.FontID;
import net.runelite.api.FontTypeFace;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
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
 * same thing out of widgets in the chatbox message layer. That layer is the
 * very component the game's own dialogue opens into, so the geometry below is
 * the game's own, measured off a live dialogue with {@code ::revalnpc probe}.
 *
 * <p>Clicking the chatbox or pressing space/enter continues; escape ends it.
 */
class NpcDialoguePanel extends ChatboxInput implements KeyListener, MouseListener {
	/*
	 * Geometry measured off real dialogues with ::revalnpc probe, as offsets
	 * inside the chatbox message layer (505x128) - the same component our
	 * widgets are children of. The player side is the NPC side mirrored, which
	 * the game does too, give or take a pixel on the head.
	 */
	private static final int HEAD_X = 46;
	private static final int HEAD_X_MIRRORED = 426;
	private static final int HEAD_Y = 52;
	private static final int HEAD_SIZE = 32;
	private static final int HEAD_ZOOM = 796;

	private static final int TEXT_X = 108;
	private static final int TEXT_X_MIRRORED = 17;
	private static final int TEXT_WIDTH = 380;
	private static final int ROW_HEIGHT = 17;

	private static final int NAME_TOP = 16;
	private static final int BODY_TOP = 32;
	private static final int BODY_HEIGHT = 67;
	private static final int CONTINUE_TOP = 96;

	/**
	 * Line spacing by line count, so the block fills its 67px box the way the
	 * game's does. One and two lines are measured (16 and 28); three and four
	 * are the tightest spacings that still fit.
	 */
	private static final int[] BODY_LINE_HEIGHTS = {16, 28, 22, 16};

	private static final int NAME_COLOR = 0x800000;
	private static final int TEXT_COLOR = 0x000000;
	private static final int CONTINUE_COLOR = 0x0000FF;

	/** The game turns the prompt white under the cursor. */
	private static final int CONTINUE_HOVER_COLOR = 0xFFFFFF;

	/** The game's dialogue font, for every row. */
	private static final int DIALOGUE_FONT = FontID.QUILL_8;

	/** Chathead animations come in one variant per line of dialogue, 1 to 4. */
	private static final int MAX_LINES = 4;

	/** Widget text breaks lines on this, not on a newline. */
	private static final String LINE_BREAK = "<br>";

	private final Client client;
	private final ChatboxPanelManager panelManager;
	private final RevalNpcChathead head;
	private final String speaker;
	private final String text;
	private final Runnable onContinue;
	private final Runnable onAbort;

	/** Your own lines put the head on the right, as the game's do. */
	private final boolean mirrored;

	/** Guards against a click and a keypress both advancing the same page. */
	private boolean consumed;

	NpcDialoguePanel(Client client, ChatboxPanelManager panelManager, RevalNpcChathead head,
					 String speaker, String text, boolean mirrored, Runnable onContinue, Runnable onAbort) {
		this.mirrored = mirrored;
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

		Widget name = row(container, speaker, NAME_COLOR, NAME_TOP, ROW_HEIGHT);
		name.setYTextAlignment(WidgetTextAlignment.TOP);
		name.revalidate();

		// The widget has to exist before its font can measure anything
		List<String> lines = wrap(name.getFont(), text, TEXT_WIDTH);

		// One widget holding every line, as the game does it: it centres the
		// block vertically, so one line and four lines both sit right
		Widget body = row(container, String.join(LINE_BREAK, lines), TEXT_COLOR, BODY_TOP, BODY_HEIGHT);
		body.setYTextAlignment(WidgetTextAlignment.CENTER);
		body.setLineHeight(BODY_LINE_HEIGHTS[Math.max(1, Math.min(lines.size(), MAX_LINES)) - 1]);
		body.revalidate();

		Widget prompt = row(container, "Click here to continue", CONTINUE_COLOR, CONTINUE_TOP, ROW_HEIGHT);
		prompt.setYTextAlignment(WidgetTextAlignment.TOP);
		prompt.revalidate();
		highlightOnHover(prompt);

		buildHead(container, lines.size());
	}

	private void buildHead(Widget container, int lineCount) {
		Widget model = container.createChild(-1, WidgetType.MODEL);
		model.setModelType(head.getModelType());
		model.setModelId(head.getModelId());
		model.setAnimationId(head.getAnimationFor(lineCount));
		model.setModelZoom(HEAD_ZOOM);
		model.setOriginalX(mirrored ? HEAD_X_MIRRORED : HEAD_X);
		model.setOriginalY(HEAD_Y);
		model.setOriginalWidth(HEAD_SIZE);
		model.setOriginalHeight(HEAD_SIZE);
		model.revalidate();
	}

	private Widget row(Widget container, String value, int color, int top, int height) {
		Widget widget = container.createChild(-1, WidgetType.TEXT);
		widget.setText(value);
		widget.setTextColor(color);
		widget.setFontId(DIALOGUE_FONT);
		widget.setXTextAlignment(WidgetTextAlignment.CENTER);
		widget.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
		widget.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
		widget.setOriginalX(mirrored ? TEXT_X_MIRRORED : TEXT_X);
		widget.setOriginalY(top);
		widget.setOriginalWidth(TEXT_WIDTH);
		widget.setOriginalHeight(height);
		return widget;
	}

	/** The game turns the prompt white under the cursor and calls it "Continue". */
	private void highlightOnHover(Widget prompt) {
		prompt.setHasListener(true);
		prompt.setNoClickThrough(true);
		prompt.setAction(0, "Continue");
		prompt.setOnMouseOverListener((JavaScriptCallback) ev -> prompt.setTextColor(CONTINUE_HOVER_COLOR));
		prompt.setOnMouseLeaveListener((JavaScriptCallback) ev -> prompt.setTextColor(CONTINUE_COLOR));
		prompt.setOnOpListener((JavaScriptCallback) ev -> advance());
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
