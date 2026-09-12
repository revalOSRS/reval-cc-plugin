package com.revalclan.npc;

import com.revalclan.RevalClanConfig;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/**
 * Runs the fake NPC: keeps it spawned, turns it towards whoever it is talking
 * to, gives it a hover and a right-click menu the engine never would, and plays
 * its dialogue in the chatbox.
 *
 * <p>Prototype, off by default. Everything is client-side and visible only to
 * clanmates running this plugin.
 *
 * <p>Dev commands: {@code ::revalnpc here|where|face|talk|say|head|on|off}.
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

	/** Close enough that an NPC would look up; further away it keeps its post. */
	private static final int TRACK_RADIUS = 5;

	/** Jau per frame while turning - a snap to the new angle reads as a glitch. */
	private static final int TURN_STEP = 32;

	private static final String CONFIG_GROUP = "revalclan";
	private static final String LOCATION_KEY = "npcLocation";
	private static final String FACING_KEY = "npcRestFacing";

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

	/** Lines of the current dialogue node still waiting for a click. */
	private final Deque<String> pendingLines = new ArrayDeque<>();
	private RevalNpcScript.Node currentNode;
	private boolean inDialogue;

	/** Where you stood when the conversation opened; stepping off it ends it. */
	private WorldPoint dialogueTile;

	/** Set by '::revalnpc probe': measure the next real dialogues that open. */
	private boolean probeLeftPending;
	private boolean probeRightPending;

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
			endDialogue();
			npc.despawn();
			hovered = false;
			speech = null;
		});
	}

	// ── Lifecycle ──────────────────────────────────────────────────────

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING) {
			endDialogue();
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

		if (chatboxPanelManager.getCurrentInput() == null) {
			inDialogue = false;
		}

		Player local = client.getLocalPlayer();
		if (local == null) {
			return;
		}
		// Walking away ends a conversation, the way every real dialogue does
		if (inDialogue && dialogueTile != null && !dialogueTile.equals(local.getWorldLocation())) {
			endDialogue();
		}
		aim(local);
		tickChatter(local);
	}

	/**
	 * Looks at the player while talking or when they come close, and otherwise
	 * keeps facing its post. Tracking from across the square is what makes a
	 * fake NPC look fake.
	 */
	private void aim(Player local) {
		WorldPoint here = npc.getLocation();
		WorldPoint player = local.getWorldLocation();
		if (here == null || player == null) {
			return;
		}
		if (inDialogue || player.distanceTo(here) <= TRACK_RADIUS) {
			npc.faceTowards(player);
		} else {
			npc.faceDirection(config.npcRestFacing());
		}
	}

	private void applyConfig() {
		if (!config.npcEnabled()) {
			endDialogue();
			npc.despawn();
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

	/** One clickbox test per tick, plus the turn towards the current aim. */
	@Subscribe
	public void onClientTick(ClientTick event) {
		if (!config.npcEnabled() || !npc.isActive()) {
			hovered = false;
			if (probeLeftPending || probeRightPending) {
				probeRealDialogue();
			}
			return;
		}
		if (probeLeftPending || probeRightPending) {
			probeRealDialogue();
		}
		npc.turn(TURN_STEP);
		if (client.isMenuOpen()) {
			// Leave the flag as it was: the open menu belongs to that hover
			return;
		}
		hovered = isMouseOver();
	}

	/**
	 * Fakes what the engine does for a real NPC: while the mouse is inside the
	 * model's clickbox, put our options above "Walk here".
	 *
	 * <p>This has to run after the client's own sort, or the sort drops our
	 * entries back below the walk - and the last entry in the array is both the
	 * top of the menu and the left-click action.
	 */
	@Subscribe
	public void onPostMenuSort(PostMenuSort event) {
		if (!config.npcEnabled() || !hovered || !npc.isActive() || !cursorOnScene()) {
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

	/**
	 * True when the game offers a "Walk here", i.e. the cursor is over open
	 * ground rather than an interface - the clickbox alone would also match a
	 * mouse resting on top of an inventory panel.
	 */
	private boolean cursorOnScene() {
		for (MenuEntry entry : client.getMenu().getMenuEntries()) {
			if (entry.getType() == MenuAction.WALK) {
				return true;
			}
		}
		return false;
	}

	private boolean isMouseOver() {
		Shape clickbox = npc.getClickbox();
		if (clickbox == null) {
			return false;
		}
		Point mouse = client.getMouseCanvasPosition();
		return mouse != null && mouse.getX() != -1 && clickbox.contains(mouse.getX(), mouse.getY());
	}

	// ── Idle chatter ───────────────────────────────────────────────────

	/** Plays a line overhead, the way real NPC chatter reads. */
	private void chatter(String line) {
		say(line);
		if (config.npcChatterInChat()) {
			client.addChatMessage(ChatMessageType.NPC_SAY, RevalNpcScript.NAME, line, null);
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

	// ── Dialogue ───────────────────────────────────────────────────────

	/** Opens the conversation at the root node. Client thread. */
	private void startDialogue() {
		if (!npc.isActive()) {
			return;
		}
		Player local = client.getLocalPlayer();
		if (local != null) {
			dialogueTile = local.getWorldLocation();
			npc.faceTowards(local.getWorldLocation());
		}
		playNode(RevalNpcScript.ROOT);
	}

	private void playNode(String key) {
		if (key == null) {
			endDialogue();
			return;
		}
		RevalNpcScript.Node node = RevalNpcScript.node(key, random);
		if (node == null) {
			log.warn("No dialogue node '{}'", key);
			endDialogue();
			return;
		}
		inDialogue = true;
		currentNode = node;
		pendingLines.clear();
		pendingLines.addAll(node.getLines());
		nextPage();
	}

	/** One click through the node: another line, then its replies, then out. */
	private void nextPage() {
		String line = pendingLines.poll();
		if (line != null) {
			say(line);
			int emote = currentNode != null ? currentNode.getEmote() : 0;
			openPage(RevalNpcChathead.ofNpc(config.npcBaseId(), emote), RevalNpcScript.NAME, line, false,
				this::nextPage);
			return;
		}
		if (currentNode == null || currentNode.getOptions().isEmpty()) {
			endDialogue();
			return;
		}
		openOptions(currentNode);
	}

	private void openOptions(RevalNpcScript.Node node) {
		ChatboxTextMenuInput menu = chatboxPanelManager.openTextMenuInput(node.getOptionsTitle());
		for (RevalNpcScript.Option option : node.getOptions()) {
			// Selections arrive off the client thread when picked with a number key
			menu.option(option.getLabel(), () -> clientThread.invoke(() -> choose(option)));
		}
		menu.build();
	}

	/** Your reply gets its own page with your own chathead, like the real thing. */
	private void choose(RevalNpcScript.Option option) {
		Player local = client.getLocalPlayer();
		String name = local != null && local.getName() != null ? local.getName() : "You";
		// Your own lines are the right-hand dialogue in the game, head and all
		openPage(RevalNpcChathead.ofLocalPlayer(RevalNpcScript.PLAYER_EMOTE), name, option.getLabel(), true,
			() -> playNode(option.getNext()));
	}

	private void openPage(RevalNpcChathead head, String speaker, String text, boolean mirrored,
						  Runnable onContinue) {
		inDialogue = true;
		chatboxPanelManager.openInput(new NpcDialoguePanel(client, chatboxPanelManager, head, speaker, text,
			mirrored,
			() -> clientThread.invoke(onContinue),
			() -> clientThread.invoke(this::endDialogue)));
	}

	private void endDialogue() {
		inDialogue = false;
		currentNode = null;
		dialogueTile = null;
		pendingLines.clear();
		if (chatboxPanelManager.getCurrentInput() != null) {
			chatboxPanelManager.close();
		}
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

	/** The line currently above its head, or null. */
	public String getSpeech() {
		if (speech != null && System.currentTimeMillis() > speechExpiresAt) {
			speech = null;
		}
		return speech;
	}

	/**
	 * Measures a real dialogue and reports its geometry, so our copy can be
	 * built from the game's numbers instead of guesses - the layout lives in
	 * the cache, which the API cannot read, but an open interface can be
	 * measured.
	 *
	 * <p>Everything is reported as an offset inside the chatbox message layer,
	 * because that is the component our own widgets are children of. The
	 * interface's own relative coordinates are relative to a wrapper inside
	 * that layer, so they do not carry over directly.
	 *
	 * <p>It waits for a dialogue rather than reading one on demand: while a
	 * dialogue is open the chatbox belongs to it, so the command that starts
	 * this cannot be typed at the same time.
	 */
	private void probeRealDialogue() {
		Widget layer = client.getWidget(InterfaceID.Chatbox.MES_LAYER);
		if (layer == null || layer.getBounds() == null) {
			return;
		}
		if (probeLeftPending && probe(layer, "chat-left", InterfaceID.ChatLeft.HEAD, InterfaceID.ChatLeft.NAME,
			InterfaceID.ChatLeft.TEXT, InterfaceID.ChatLeft.CONTINUE)) {
			probeLeftPending = false;
			if (probeRightPending) {
				message("Reval NPC: now pick a dialogue option, so your own head shows");
			}
		}
		if (probeRightPending && probe(layer, "chat-right", InterfaceID.ChatRight.HEAD, InterfaceID.ChatRight.NAME,
			InterfaceID.ChatRight.TEXT, InterfaceID.ChatRight.CONTINUE)) {
			probeRightPending = false;
		}
		if (!probeLeftPending && !probeRightPending) {
			message("Reval NPC: both dialogue sides measured");
		}
	}

	private boolean probe(Widget layer, String label, int head, int name, int text, int cont) {
		Widget headWidget = client.getWidget(head);
		if (headWidget == null || headWidget.isHidden() || headWidget.getBounds() == null) {
			return false;
		}
		report(layer, label + " layer", layer);
		report(layer, label + " head", headWidget);
		report(layer, label + " name", client.getWidget(name));
		report(layer, label + " text", client.getWidget(text));
		report(layer, label + " continue", client.getWidget(cont));
		return true;
	}

	/** Goes to the log as well as the chatbox - the chatbox is busy right now. */
	private void report(Widget layer, String label, Widget widget) {
		if (widget == null || widget.getBounds() == null) {
			return;
		}
		java.awt.Rectangle bounds = widget.getBounds();
		java.awt.Rectangle layerBounds = layer.getBounds();
		String line = label + ": inLayer x=" + (bounds.x - layerBounds.x) + " y=" + (bounds.y - layerBounds.y)
			+ " w=" + bounds.width + " h=" + bounds.height
			+ " | rel x=" + widget.getRelativeX() + " y=" + widget.getRelativeY()
			+ " zoom=" + widget.getModelZoom() + " anim=" + widget.getAnimationId()
			+ " font=" + widget.getFontId() + " colour=" + Integer.toHexString(widget.getTextColor())
			+ " align=" + widget.getXTextAlignment() + "/" + widget.getYTextAlignment()
			+ " lineHeight=" + widget.getLineHeight();
		log.info("NPC probe {}", line);
		message(line);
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
			case "face": {
				Player local = client.getLocalPlayer();
				if (local == null || local.getWorldLocation() == null) {
					return;
				}
				int jau = npc.jauFrom(local.getWorldLocation());
				configManager.setConfiguration(CONFIG_GROUP, FACING_KEY, jau);
				message("Reval NPC now rests facing " + jau);
				break;
			}
			case "where":
				message("Reval NPC: " + configuredLocation() + (npc.isActive() ? " (in scene)" : " (not in scene)")
					+ ", base NPC " + config.npcBaseId() + ", animation " + config.npcAnimation()
					+ ", resting facing " + config.npcRestFacing());
				break;
			case "head":
				if (args.length == 5) {
					try {
						RevalNpcChathead.tune(Integer.parseInt(args[1]), Integer.parseInt(args[2]),
							Integer.parseInt(args[3]), Integer.parseInt(args[4]));
					} catch (NumberFormatException e) {
						message("::revalnpc head <x> <y> <size> <zoom>");
						break;
					}
				}
				message("Chathead " + RevalNpcChathead.describe());
				break;
			case "probe":
				probeLeftPending = true;
				probeRightPending = true;
				message("Reval NPC: talk to a real NPC now, then pick one of its options - both get measured");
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
				message("::revalnpc here | where | face | talk | say | head | probe | on | off");
				break;
		}
	}
}
