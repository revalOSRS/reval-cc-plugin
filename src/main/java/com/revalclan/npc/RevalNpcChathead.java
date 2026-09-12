package com.revalclan.npc;

import net.runelite.api.widgets.WidgetModelType;

/**
 * Whose head a {@link NpcDialoguePanel} draws, and which emote it plays.
 * Where it sits is the panel's business.
 */
final class RevalNpcChathead {
	/** How many variants each chathead animation family has. */
	private static final int EMOTE_VARIANTS = 4;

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

	int getModelType() {
		return modelType;
	}

	int getModelId() {
		return modelId;
	}

	/**
	 * Chathead animations come as one variant per line of dialogue - the first
	 * id of a family is the one-line version, and the game picks the variant
	 * matching the number of lines so the mouth stops when the text does. A
	 * real dialogue confirmed it: Bob Barter's two-liner played CHATHAP2, and
	 * a one-line player reply played CHATSHIFTY1.
	 */
	int getAnimationFor(int lineCount) {
		if (emote <= 0) {
			return -1;
		}
		return emote + Math.max(0, Math.min(lineCount, EMOTE_VARIANTS) - 1);
	}
}
