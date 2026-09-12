package com.revalclan.npc;

import net.runelite.api.gameval.AnimationID;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Everything the fake NPC says: idle chatter and the dialogue tree.
 *
 * <p>Nodes are built on demand rather than held in a static map, so a node can
 * roll fresh lines every time you walk into it (see {@code task}).
 */
public final class RevalNpcScript {
	public static final String NAME = "Reval Slayer Master";
	public static final String EXAMINE = "Assigns tasks nobody asked for. Not employed by Jagex.";

	/** The first node of the conversation. */
	public static final String ROOT = "root";

	/**
	 * Chathead animation families. Each is the one-line variant; the panel adds
	 * the offset for the number of lines it ends up drawing.
	 */
	private static final int BORED = AnimationID.CHATBORED1;
	private static final int HAPPY = AnimationID.CHATHAP1;
	private static final int NEUTRAL = AnimationID.CHATNEU1;
	private static final int SHIFTY = AnimationID.CHATSHIFTY1;
	private static final int CONCERNED = AnimationID.CHATCON1;

	/** Chathead animation for your own replies. */
	public static final int PLAYER_EMOTE = NEUTRAL;

	/** Title above the reply list, matching the game's own option dialogue. */
	private static final String OPTIONS_TITLE = "Select an Option";

	private static final String NEVER_MIND = "Never mind.";

	private RevalNpcScript() {
	}

	/** Lines thrown out at passers-by, no conversation required. */
	private static final List<String> AMBIENT = List.of(
		"Another day, another thousand people buying feathers.",
		"You there. Yes, you. Standing in the Grand Exchange with an inventory full of nothing.",
		"I don't assign tasks here. I'm on my break. Permanently.",
		"Flipping is just Slayer for people who are afraid of monsters.",
		"Tere! If you don't speak Estonian, just nod when I look at you.",
		"Somebody in this crowd has three pets and twelve quest points. I can feel it.",
		"No, I will not cancel your task. There is no task. We have been over this.",
		"Reval is recruiting. Requirements: a pulse. Preferably an active one.",
		"Buy one more bond instead of finishing your diaries and I'm blocking Aviansies.",
		"I have stood on this tile for eleven hours. My feet are fine. I don't have feet.",
		"Bingo tiles do not complete themselves. Regrettably.",
		"Half of you are AFK right now. The other half are reading this. Hello.",
		"I watched someone sell a twisted bow for fifty gold yesterday. I said nothing.",
		"Every hour somebody asks a clerk for a task. The clerk has no tasks. I have no tasks.",
		"You know the plugin is on when the strange man by the bank starts talking to you.",
		"Points are earned, not traded. Mostly."
	);

	/** Joke assignments; one is rolled per visit to the task node. */
	private static final List<String> TASKS = List.of(
		"Your task is: 47 x Men. Here. In the Grand Exchange. Quietly.",
		"Your task is: 6 x Bankers. I am legally obliged to tell you I'm joking.",
		"Your task is: 120 x Feather. Not the chickens. The feathers. Buy them.",
		"Your task is: 1 x Pet. Any pet. You have until you stop believing.",
		"Your task is: 3 x clanmates who swore they would log in tonight. Good luck.",
		"Your task is: 250 x Hill Giants. Yes, still. It is 2026 and the answer is still Hill Giants.",
		"Your task is: 1 x Collection log slot. I don't care which. Surprise me."
	);

	private static final List<String> FAREWELLS = List.of(
		"Good. Go away.",
		"Wise. Off you go.",
		"Finally."
	);

	public static String randomAmbient(Random random) {
		return AMBIENT.get(random.nextInt(AMBIENT.size()));
	}

	/**
	 * The node for {@code key}, or null if there is no such node.
	 *
	 * @param random used by nodes that roll their own lines
	 */
	public static Node node(String key, Random random) {
		switch (key) {
			case ROOT:
				return new Node(
					BORED,
					Arrays.asList(
						"Hmph. Another adventurer.",
						"You do realise this is the Grand Exchange? The only thing worth killing here is your own afternoon."),
					Arrays.asList(
						option("Give me a task.", "task"),
						option("Who are you, really?", "who"),
						option("What's going on in Reval?", "clan"),
						option(NEVER_MIND, "bye")));

			case "task":
				return new Node(
					SHIFTY,
					Arrays.asList(
						TASKS.get(random.nextInt(TASKS.size())),
						"Report back when it's done. Or don't. I have no way of knowing either way."),
					Arrays.asList(
						option("That sounds illegal.", "illegal"),
						option("Give me a different one.", "task"),
						option("On it.", "onit")));

			case "illegal":
				return new Node(
					CONCERNED,
					Arrays.asList(
						"So is your gear setup.",
						"Off you go."),
					Collections.emptyList());

			case "onit":
				return new Node(
					NEUTRAL,
					Arrays.asList(
						"Good. Don't come back until it's done.",
						"Or do. I'll be here. Forever. On this exact tile."),
					Collections.emptyList());

			case "who":
				return new Node(
					BORED,
					Arrays.asList(
						"Duradel couldn't make it.",
						"I am a forgery. Pixel-accurate, client-side and entirely unemployed.",
						"Look closely: no combat level, no examine worth reading, no soul."),
					Arrays.asList(
						option("So you're not real?", "fake"),
						option("Can other people see you?", "visible"),
						option(NEVER_MIND, "bye")));

			case "fake":
				return new Node(
					SHIFTY,
					Arrays.asList(
						"I am client-side. There is a difference. Mostly to me.",
						"The Grand Exchange does not know I'm here. Neither does the server. Neither, frankly, do you."),
					Collections.emptyList());

			case "visible":
				return new Node(
					SHIFTY,
					Arrays.asList(
						"Only clanmates running the Reval plugin.",
						"To everybody else you are a person standing by a bank booth, talking to thin air, nodding occasionally.",
						"Enjoy your reputation."),
					Collections.emptyList());

			case "clan":
				return new Node(
					HAPPY,
					Arrays.asList(
						"Points are up. Pets are down. Somebody is still holding a rank they cannot explain."),
					Arrays.asList(
						option("Any events coming up?", "events"),
						option("How do I get points?", "points"),
						option(NEVER_MIND, "bye")));

			case "events":
				return new Node(
					NEUTRAL,
					Arrays.asList(
						"There is always an event. Check the side panel - the one with the logo you have been ignoring.",
						"Register before it starts, then actually show up. The second part is the hard one."),
					Collections.emptyList());

			case "points":
				return new Node(
					BORED,
					Arrays.asList(
						"Drops, kills, collection log slots, diaries, combat achievements. Mostly by playing the game like a normal person.",
						"Or you stand in the Grand Exchange talking to a plugin. Your choice. No judgement. Some judgement."),
					Collections.emptyList());

			case "bye":
				return new Node(
					BORED,
					Collections.singletonList(FAREWELLS.get(random.nextInt(FAREWELLS.size()))),
					Collections.emptyList());

			default:
				return null;
		}
	}

	private static Option option(String label, String next) {
		return new Option(label, next);
	}

	/** What the NPC says at one step, how you may answer, and how it looks. */
	public static final class Node {
		private final List<String> lines;
		private final List<Option> options;
		private final int emote;

		Node(int emote, List<String> lines, List<Option> options) {
			this.emote = emote;
			this.lines = lines;
			this.options = options;
		}

		/** Chathead animation played while these lines are up. */
		public int getEmote() {
			return emote;
		}

		public List<String> getLines() {
			return lines;
		}

		/** Empty ends the conversation. */
		public List<Option> getOptions() {
			return options;
		}

		public String getOptionsTitle() {
			return OPTIONS_TITLE;
		}
	}

	/** One selectable reply, and the node it leads to. */
	public static final class Option {
		private final String label;
		private final String next;

		Option(String label, String next) {
			this.label = label;
			this.next = next;
		}

		public String getLabel() {
			return label;
		}

		public String getNext() {
			return next;
		}
	}
}
