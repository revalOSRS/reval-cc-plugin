package com.revalclan.npc;

import net.runelite.api.widgets.WidgetModelType;

/**
 * Which head a {@link NpcDialoguePanel} draws, and where it sits in the
 * chatbox.
 *
 * <p>The geometry is shared and tunable at runtime ({@code ::revalnpc head})
 * because the game's own dialogue layout lives in the cache, not the API -
 * these numbers were dialled in by eye.
 */
final class RevalNpcChathead {
	private static int x = 8;
	private static int y = 0;
	private static int width = 100;
	private static int height = 0;
	// Bigger numbers render the head SMALLER: this is a camera distance, not a scale
	private static int zoom = 1000;
	private static int rotationX = 0;
	private static int rotationY = 0;

	private final int modelType;
	private final int modelId;
	private final int animationId;

	private RevalNpcChathead(int modelType, int modelId, int animationId) {
		this.modelType = modelType;
		this.modelId = modelId;
		this.animationId = animationId;
	}

	/** The NPC's own chathead, recoloured by the cache the way the game draws it. */
	static RevalNpcChathead ofNpc(int npcId, int animationId) {
		return new RevalNpcChathead(WidgetModelType.NPC_CHATHEAD, npcId, animationId);
	}

	/** Your own head, for the replies you pick. */
	static RevalNpcChathead ofLocalPlayer(int animationId) {
		return new RevalNpcChathead(WidgetModelType.LOCAL_PLAYER_CHATHEAD, 0, animationId);
	}

	/** {@code newHeight} of 0 means "as tall as the chatbox", which centres the head. */
	static void tune(int newX, int newY, int newWidth, int newHeight, int newZoom) {
		x = newX;
		y = newY;
		width = newWidth;
		height = newHeight;
		zoom = newZoom;
	}

	static String describe() {
		return "x=" + x + " y=" + y + " w=" + width + " h=" + height + " zoom=" + zoom;
	}

	int getModelType() {
		return modelType;
	}

	int getModelId() {
		return modelId;
	}

	/** The chathead animation to play while this page is up. */
	int getAnimationId() {
		return animationId;
	}

	int getX() {
		return x;
	}

	int getY() {
		return y;
	}

	int getWidth() {
		return width;
	}

	int getHeight() {
		return height;
	}

	int getZoom() {
		return zoom;
	}

	int getRotationX() {
		return rotationX;
	}

	int getRotationY() {
		return rotationY;
	}
}
