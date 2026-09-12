package com.revalclan.npc;

import com.revalclan.RevalClanConfig;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextMenuInput;
import net.runelite.client.util.ColorUtil;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.awt.Color;
import java.awt.Shape;
import java.util.Random;

/**
 * Runs the fake NPC: keeps it spawned, turns it towards you, gives it a hover
 * and a right-click menu the engine never would, and plays its dialogue.
 *
 * <p>Prototype, off by default. Everything is client-side and visible only to
 * clanmates running this plugin.
 *
 * <p>Dev command: {@code ::revalnpc here|where|talk|say|on|off}.
 */
@Slf4j
@Singleton
public class RevalNpcManager {
	/** Grand Exchange, open floor just inside the south entrance. */
	private static final WorldPoint DEFAULT_LOCATION = new WorldPoint(3164, 3483, 0);

	/** How long a spoken line stays above its head. */
	private static final long SPEECH_MS = 6_000;

	/** Idle chatter gap, in game ticks (0.6s each). */
	private static final int CHATTER_MIN_TICKS = 40;
	private static final int CHATTER_MAX_TICKS = 85;

	/** Nobody is chattered at from across the city. */
	private static final int CHATTER_RADIUS = 15;

	private static final String CONFIG_GROUP = "revalclan";
	private static final String LOCATION_KEY = "npcLocation";

	private final Client client;
	private final ClientThread clientThread;
	private final ConfigManager configManager;
	private final RevalClanConfig config;
	private final ChatboxPanelManager chatboxPanelManager;
	private final RevalNpc npc;

	private final Random random = new Random();

	private boolean hovered;
	private String speech;
	private long speechExpiresAt;
	private int ticksUntilChatter;

	@Inject
	public RevalNpcManager(Client client, ClientThread clientThread, ConfigManager configManager,
						   RevalClanConfig config, ChatboxPanelManager chatboxPanelManager, RevalNpc npc) {
		this.client = client;
		this.clientThread = clientThread;
		this.configManager = configManager;
		this.config = config;
		this.chatboxPanelManager = chatboxPanelManager;
		this.npc = npc;
	}

	public void startUp() {
		scheduleChatter();
		clientThread.invoke(this::applyConfig);
	}

	public void shutDown() {
		clientThread.invoke(() -> {
			npc.despawn();
			closeDialogue();
			hovered = false;
			speech = null;
		});
	}

	// ── Lifecycle ──────────────────────────────────────────────────────

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING) {
			npc.despawn();
			speech = null;
			hovered = false;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event) {
		if (!CONFIG_GROUP.equals(event.getGroup()) || event.getKey() == null
			|| !event.getKey().startsWith("npc")) {
			return;
		}
		clientThread.invoke(this::applyConfig);
	}

	@Subscribe
	public void onGameTick(GameTick event) {
		if (!config.npcEnabled()) {
			return;
		}
		// Re-anchors after every region load, and retries the spawn while the
		// model cache is still warming up
		npc.spawn(configuredLocation(), config.npcBaseId(), config.npcAnimation());
		if (!npc.isActive()) {
			return;
		}

		Player local = client.getLocalPlayer();
		if (local == null) {
			return;
		}
		npc.faceTowards(local.getWorldLocation());
		tickChatter(local);
	}

	private void applyConfig() {
		if (!config.npcEnabled()) {
			npc.despawn();
			closeDialogue();
			speech = null;
			hovered = false;
			return;
		}
		if (client.getGameState() != GameState.LOGGED_IN) {
			return;
		}
		npc.spawn(configuredLocation(), config.npcBaseId(), config.npcAnimation());
	}

	/** Parses the configured {@code x,y,plane}, falling back to the Grand Exchange. */
	private WorldPoint configuredLocation() {
		String raw = config.npcLocation();
		if (raw == null || raw.trim().isEmpty()) {
			return DEFAULT_LOCATION;
		}
		String[] parts = raw.split(",");
		try {
			int x = Integer.parseInt(parts[0].trim());
			int y = Integer.parseInt(parts[1].trim());
			int plane = parts.length > 2 ? Integer.parseInt(parts[2].trim()) : 0;
			return new WorldPoint(x, y, plane);
		} catch (RuntimeException e) {
			log.warn("Unparseable NPC location '{}', using the Grand Exchange", raw);
			return DEFAULT_LOCATION;
		}
	}

	// ── Hover and menu ─────────────────────────────────────────────────

	/** One clickbox test per tick, shared by the menu and the overlay. */
	@Subscribe
	public void onClientTick(ClientTick event) {
		if (!config.npcEnabled() || !npc.isActive()) {
			hovered = false;
			return;
		}
		if (client.isMenuOpen()) {
			// Leave the flag as it was: the open menu belongs to that hover
			return;
		}
		hovered = isMouseOver();
	}

	/**
	 * Fakes what the engine does for a real NPC: while the mouse is inside the
	 * model's clickbox, put our options on top of the menu. "Walk here" is the
	 * anchor because the game adds it on every build with the cursor over the
	 * scene, which is exactly when a hover can happen - and inserting during
	 * the build is what makes Talk-to the left-click action (the last entry
	 * added is the top one).
	 */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event) {
		if (!config.npcEnabled() || !hovered || !npc.isActive()
			|| event.getType() != MenuAction.WALK.getId()) {
			return;
		}

		String target = ColorUtil.wrapWithColorTag(RevalNpcScript.NAME, Color.YELLOW);

		client.getMenu().createMenuEntry(-1)
			.setOption("Examine")
			.setTarget(target)
			.setType(MenuAction.RUNELITE)
			.onClick(e -> message(RevalNpcScript.EXAMINE));

		client.getMenu().createMenuEntry(-1)
			.setOption("Talk-to")
			.setTarget(target)
			.setType(MenuAction.RUNELITE)
			.onClick(e -> startDialogue());
	}

	private boolean isMouseOver() {
		Shape clickbox = npc.getClickbox();
		if (clickbox == null) {
			return false;
		}
		Point mouse = client.getMouseCanvasPosition();
		return mouse != null && mouse.getX() != -1 && clickbox.contains(mouse.getX(), mouse.getY());
	}

	// ── Talking ────────────────────────────────────────────────────────

	/** Plays a line overhead and into the chatbox, the way real NPC chatter reads. */
	private void chatter(String line) {
		say(line);
		if (config.npcChatterInChat()) {
			addDialogLine(RevalNpcScript.NAME, line);
		}
	}

	private void tickChatter(Player local) {
		if (!config.npcChatter() || chatboxPanelManager.getCurrentInput() != null) {
			return;
		}
		WorldPoint here = npc.getLocation();
		if (here == null || local.getWorldLocation() == null
			|| local.getWorldLocation().distanceTo(here) > CHATTER_RADIUS) {
			return;
		}
		if (--ticksUntilChatter > 0) {
			return;
		}
		scheduleChatter();
		chatter(RevalNpcScript.randomAmbient(random));
	}

	private void scheduleChatter() {
		ticksUntilChatter = CHATTER_MIN_TICKS + random.nextInt(CHATTER_MAX_TICKS - CHATTER_MIN_TICKS + 1);
	}

	/** Opens the conversation at the root node. Client thread. */
	private void startDialogue() {
		if (!npc.isActive()) {
			return;
		}
		Player local = client.getLocalPlayer();
		if (local != null) {
			npc.faceTowards(local.getWorldLocation());
		}
		playNode(RevalNpcScript.ROOT);
	}

	/**
	 * Says a node's lines, then offers its replies in the chatbox. The real NPC
	 * dialogue interface is opened by the server, so the options come from
	 * {@link ChatboxPanelManager} instead - same chatbox, same styling.
	 */
	private void playNode(String key) {
		if (key == null) {
			return;
		}
		RevalNpcScript.Node node = RevalNpcScript.node(key, random);
		if (node == null) {
			log.warn("No dialogue node '{}'", key);
			return;
		}

		for (String line : node.getLines()) {
			addDialogLine(RevalNpcScript.NAME, line);
		}
		if (!node.getLines().isEmpty()) {
			say(node.getLines().get(node.getLines().size() - 1));
		}
		if (node.getOptions().isEmpty()) {
			return;
		}

		ChatboxTextMenuInput menu = chatboxPanelManager.openTextMenuInput(node.getOptionsTitle());
		for (RevalNpcScript.Option option : node.getOptions()) {
			// Selections can arrive off the client thread (number keys)
			menu.option(option.getLabel(), () -> clientThread.invoke(() -> choose(option)));
		}
		menu.build();
	}

	private void choose(RevalNpcScript.Option option) {
		Player local = client.getLocalPlayer();
		if (local != null && local.getName() != null) {
			addDialogLine(local.getName(), option.getLabel());
		}
		playNode(option.getNext());
	}

	private void closeDialogue() {
		if (chatboxPanelManager.getCurrentInput() != null) {
			chatboxPanelManager.close();
		}
	}

	/** A chatbox line in the game's dialogue format ({@code name|message}). */
	private void addDialogLine(String name, String line) {
		client.addChatMessage(ChatMessageType.DIALOG, "", name + "|" + line, null);
	}

	private void say(String line) {
		speech = line;
		speechExpiresAt = System.currentTimeMillis() + SPEECH_MS;
	}

	private void message(String text) {
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", text, "");
	}

	// ── Read by the overlay ────────────────────────────────────────────

	public RevalNpc getNpc() {
		return npc;
	}

	public boolean isHovered() {
		return hovered;
	}

	/** The line currently above its head, or null. */
	public String getSpeech() {
		if (speech != null && System.currentTimeMillis() > speechExpiresAt) {
			speech = null;
		}
		return speech;
	}

	// ── ::revalnpc ─────────────────────────────────────────────────────

	@Subscribe
	public void onCommandExecuted(CommandExecuted event) {
		if (!"revalnpc".equalsIgnoreCase(event.getCommand())) {
			return;
		}
		String[] args = event.getArguments();
		String action = args.length > 0 ? args[0].toLowerCase() : "where";

		switch (action) {
			case "here": {
				Player local = client.getLocalPlayer();
				if (local == null || local.getWorldLocation() == null) {
					return;
				}
				WorldPoint where = local.getWorldLocation();
				String value = where.getX() + "," + where.getY() + "," + where.getPlane();
				configManager.setConfiguration(CONFIG_GROUP, LOCATION_KEY, value);
				message("Reval NPC moved to " + value);
				break;
			}
			case "where":
				message("Reval NPC: " + configuredLocation() + (npc.isActive() ? " (in scene)" : " (not in scene)")
					+ ", base NPC " + config.npcBaseId() + ", animation " + config.npcAnimation());
				break;
			case "talk":
				startDialogue();
				break;
			case "say":
				chatter(RevalNpcScript.randomAmbient(random));
				break;
			case "on":
			case "off":
				configManager.setConfiguration(CONFIG_GROUP, "npcEnabled", "on".equals(action));
				message("Reval NPC " + action);
				break;
			default:
				message("::revalnpc here | where | talk | say | on | off");
				break;
		}
	}
}
