package com.revalclan.npc;

import net.runelite.api.widgets.WidgetModelType;

/**
 * Which head a {@link NpcDialoguePanel} draws, and where it sits in the
 * chatbox.
 *
 * <p>The geometry is the game's own, measured off a live dialogue with
 * {@code ::revalnpc probe}: a 32x32 box the model overflows, and a zoom that
 * behaves as a camera distance - larger numbers render the head smaller. It
 * stays tunable at runtime because the layout lives in the cache, not the API.
 */
final class RevalNpcChathead {
	/** How many variants each chathead animation family has. */
	private static final int EMOTE_VARIANTS = 4;

	private static int x = 35;
	private static int y = 43;
	private static int size = 32;
	private static int zoom = 796;
	private static int rotationX = 0;
	private static int rotationY = 0;

	private final int modelType;
	private final int modelId;
	private final int emote;

	private RevalNpcChathead(int modelType, int modelId, int emote) {
		this.modelType = modelType;
		this.modelId = modelId;
		this.emote = emote;
	}

	/** The NPC's own chathead, recoloured by the cache the way the game draws it. */
	static RevalNpcChathead ofNpc(int npcId, int emote) {
		return new RevalNpcChathead(WidgetModelType.NPC_CHATHEAD, npcId, emote);
	}

	/** Your own head, for the replies you pick. */
	static RevalNpcChathead ofLocalPlayer(int emote) {
		return new RevalNpcChathead(WidgetModelType.LOCAL_PLAYER_CHATHEAD, 0, emote);
	}

	static void tune(int newX, int newY, int newSize, int newZoom) {
		x = newX;
		y = newY;
		size = newSize;
		zoom = newZoom;
	}

	static String describe() {
		return "x=" + x + " y=" + y + " size=" + size + " zoom=" + zoom;
	}

	int getModelType() {
		return modelType;
	}

	int getModelId() {
		return modelId;
	}

	/**
	 * Chathead animations come as one variant per line of dialogue - the first
	 * id of a family is the one-line version, and the game picks the variant
	 * matching the number of lines so the mouth stops when the text does.
	 */
	int getAnimationFor(int lineCount) {
		if (emote <= 0) {
			return -1;
		}
		return emote + Math.max(0, Math.min(lineCount, EMOTE_VARIANTS) - 1);
	}

	int getX() {
		return x;
	}

	int getY() {
		return y;
	}

	int getSize() {
		return size;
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
