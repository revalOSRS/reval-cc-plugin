package com.revalclan.notifiers;

import com.revalclan.collectionlog.GreenlogCounterSnapshot;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.NpcLootReceived;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.http.api.loottracker.LootRecordType;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sends one PET event per personal pet message, named from whatever names it in the
 * few ticks around it:
 * <ul>
 *   <li>the clan pet broadcast (the only source for an ordinary duplicate),</li>
 *   <li>"Untradeable drop: X" and the new collection log line, in chat, popup or clan broadcast.</li>
 * </ul>
 * Evidence may arrive before the personal message, so it is kept for a few ticks.
 * Without a name the event still goes out; the server keeps it pending and names it
 * from the next collection log sync or an admin.
 * <p>
 * The source is the NPC the pet came from: the broadcast's "from X" when it has one,
 * else the one NPC whose loot arrived within {@link #SOURCE_TICKS} of the pet's tick.
 * Two different NPCs in that window (a cannon, a multi) send no source: a wrong
 * source would reject a real pet, a missing one only leaves it unchecked.
 */
@Slf4j
@Singleton
public class PetNotifier extends BaseNotifier {
	@Inject private GreenlogCounterSnapshot greenlogCounterSnapshot;

	/** The personal message. It never names the pet. */
	private static final Pattern PET_PATTERN = Pattern.compile(
		"You (?:have a funny feeling like you(?:'re being followed| would have been followed)|feel something weird sneaking into your backpack)\\.?",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern UNTRADEABLE_PATTERN = Pattern.compile(
		"Untradeable drop: (.+)",
		Pattern.CASE_INSENSITIVE
	);

	/**
	 * Clan pet broadcasts. Since the 2026-11-18 game update the pronoun (and sometimes the
	 * number of the count) is a tag variable that arrives stripped, so both are optional:
	 * <ul>
	 *   <li>"Name has a funny feeling like she would have been followed: Herbi at 500 kills."</li>
	 *   <li>"Name has a funny feeling like would have been followed: Chompy chick at 4,001 kills."</li>
	 *   <li>"Name feels something weird sneaking into backpack: Pet snakeling at 38 killcount from Zulrah."</li>
	 *   <li>"Name feels like acquired something special: Abyssal orphan"</li>
	 * </ul>
	 */
	static final Pattern CLAN_REGEX = Pattern.compile(
		"^(?<user>[\\w -]+?) (?:has a funny feeling like (?:[\\w']+ )?(?:would have been|being|been) followed"
			+ "|feels something weird sneaking into (?:[\\w']+ )?backpack"
			+ "|feels like (?:[\\w']+ )?acquired something special): (?<pet>.+?)(?: at (?<milestone>.+?))?$",
		Pattern.CASE_INSENSITIVE
	);

	private static final Pattern SOURCE_SUFFIX = Pattern.compile("\\s+from\\s+(?<source>.+?)\\.?$", Pattern.CASE_INSENSITIVE);

	private static final String POPUP_PREFIX = "New item:";

	/** How long to wait for a name after the personal message before sending without one. */
	static final int MAX_TICKS_WAIT = 10;
	/** Once named, how long to wait for the broadcast's count (it can trail the item line). */
	static final int MILESTONE_WAIT = 3;
	/** How long evidence seen before the personal message stays usable. */
	static final int LOOKBACK_TICKS = 5;
	/** NPC loot this many ticks either side of the personal message counts as the pet's source. */
	static final int SOURCE_TICKS = 2;

	// The pending drop, from its personal message until it is sent (null when none).
	private String gameMessage;
	/** "would have been followed": a duplicate, unless a new collection log slot says otherwise. */
	private boolean wouldHave;
	private int ticksWaited;
	private int ticksNamed;
	private String petName;
	/** A new collection log slot named it: a first copy, even when the game said "would have been followed" (sent to Probita). */
	private boolean newLogEntry;
	private String killCount;
	/** A clan broadcast already described this drop: the next one is for the next drop. */
	private boolean broadcastSeen;
	private Map<String, Object> pendingData;

	// Evidence that arrived before any personal message.
	private String earlyName;
	private boolean earlyNewLog;
	private String earlyMilestone;
	private boolean earlyBroadcast;
	private int earlyAge;

	private boolean popupStarted;

	/** Recent NPC loot (any loot, not only watched drops), oldest first. */
	private final Deque<Loot> recentLoot = new ArrayDeque<>();
	/** Client tick of the pending drop's personal message. */
	private int dropTick;
	/** Infer nothing for the pending drop: it straddled a hop, or goes out early on logout. */
	private boolean noInference;
	/** The broadcast's "from X" for the pending drop, or before one. */
	private String broadcastSource;
	private String earlySource;

	@Override
	public boolean isEnabled() {
		return filterManager.getFilters().isPetEnabled();
	}

	@Override
	protected String getEventType() {
		return "PET";
	}

	/** Plain game messages: the personal message and the item lines that can name it. */
	public void onChatMessage(String message) {
		if (!isEnabled()) return;

		if (PET_PATTERN.matcher(message).find()) {
			// A second pet before the first went out: send the first with what it has.
			if (gameMessage != null) flush();
			startDrop(message);
			return;
		}

		Matcher untradeable = UNTRADEABLE_PATTERN.matcher(message);
		if (untradeable.find()) offerItemName(untradeable.group(1), false);
		Matcher collection = COLLECTION_LOG_PATTERN.matcher(message);
		if (collection.find()) offerItemName(collection.group("item"), true);
	}

	/** Clan system broadcasts; only lines about the local player are used. */
	public void onClanNotification(String raw) {
		if (!isEnabled()) return;
		String message = expandBroadcast(raw);

		Matcher collection = CLAN_COLLECTION_LOG_PATTERN.matcher(message);
		if (collection.matches()) {
			if (isLocalPlayer(collection.group("user"))) offerItemName(collection.group("item"), true);
			return;
		}

		Matcher clan = CLAN_REGEX.matcher(message);
		if (!clan.matches()) {
			if (looksLikePetBroadcast(message)) log.debug("Pet broadcast not understood: {}", message);
			return;
		}
		if (!isLocalPlayer(clan.group("user"))) return;
		String source = parseSource(clan.group("milestone"));
		if (source == null) source = parseSource(clan.group("pet"));
		offer(broadcastPetName(clan.group("pet")), false, parseMilestone(clan.group("milestone")), source, true);
	}

	/** Collection log popup: NOTIFICATION_START then NOTIFICATION_DELAY, titled "Collection log". */
	public void onScript(int scriptId) {
		if (!isEnabled()) return;
		if (scriptId == ScriptID.NOTIFICATION_START) {
			popupStarted = true;
		} else if (scriptId == ScriptID.NOTIFICATION_DELAY && popupStarted) {
			popupStarted = false;
			if (!"Collection log".equalsIgnoreCase(client.getVarcStrValue(VarClientID.NOTIFICATION_TITLE))) return;
			String main = clean(client.getVarcStrValue(VarClientID.NOTIFICATION_MAIN));
			if (main.regionMatches(true, 0, POPUP_PREFIX, 0, POPUP_PREFIX.length())) {
				offerItemName(main.substring(POPUP_PREFIX.length()), true);
			}
		}
	}

	/** NPC kills: a pet drops on the tick of the kill that gave it. */
	@Subscribe
	public void onNpcLootReceived(NpcLootReceived event) {
		recordLoot(event.getNpc().getName());
	}

	/** Bosses whose loot only reaches the loot tracker (Araxxor, the Whisperer, ...). */
	@Subscribe
	public void onLootReceived(LootReceived event) {
		if (event.getType() == LootRecordType.NPC) recordLoot(event.getName());
	}

	private void recordLoot(String name) {
		if (name == null || name.isEmpty()) return;
		int now = client.getTickCount();
		recentLoot.addLast(new Loot(name, now));
		// Older than any window a pending or upcoming drop could still look at.
		while (!recentLoot.isEmpty() && now - recentLoot.peekFirst().tick > SOURCE_TICKS + MAX_TICKS_WAIT) recentLoot.removeFirst();
	}

	public void onGameTick() {
		// Early evidence ages even while another drop is pending.
		if (earlyName != null || earlyMilestone != null) {
			if (++earlyAge > LOOKBACK_TICKS) clearEarly();
		}
		if (gameMessage == null) return;

		// First tick after the personal message: the drop tick's varp and XP updates are applied
		if (pendingData == null) {
			pendingData = new HashMap<>();
			greenlogCounterSnapshot.attachTo(pendingData, null);
		}
		ticksWaited++;

		if (petName != null) ticksNamed++;

		// Without the broadcast's "from X", wait out the loot window: the kill can land a tick or two late.
		boolean sourceKnown = broadcastSource != null || client.getTickCount() - dropTick > SOURCE_TICKS;
		boolean settled = petName != null && (killCount != null || ticksNamed >= MILESTONE_WAIT) && sourceKnown;
		if (settled || ticksWaited > MAX_TICKS_WAIT) flush();
	}

	/** Logout: forget the pending drop and every bit of evidence. */
	@Override
	public void reset() {
		clearPending();
		clearEarly();
		recentLoot.clear();
	}

	/** World hop: loot from the old world is no one's source on the new one. */
	public void onHop() {
		recentLoot.clear();
		clearEarly();
		if (gameMessage != null) noInference = true;
	}

	/**
	 * Logout, before the membership cache resets: a named pet that was only waiting out its
	 * loot window goes out now, without an inferred source. An unnamed one is dropped, as before.
	 */
	public void flushPending() {
		if (gameMessage == null || petName == null) return;
		noInference = true;
		flush();
	}

	/** The pending drop is done. Recent loot and early evidence stay: they may belong to the next pet. */
	private void clearPending() {
		gameMessage = null;
		wouldHave = false;
		ticksWaited = 0;
		ticksNamed = 0;
		petName = null;
		newLogEntry = false;
		killCount = null;
		broadcastSeen = false;
		pendingData = null;
		popupStarted = false;
		broadcastSource = null;
		noInference = false;
	}

	private void startDrop(String message) {
		gameMessage = message;
		dropTick = client.getTickCount();
		broadcastSource = earlySource;
		wouldHave = message.toLowerCase(Locale.ROOT).contains("would have been");
		ticksWaited = 0;
		ticksNamed = 0;
		if (earlyName != null || earlyMilestone != null) {
			petName = earlyName;
			newLogEntry = earlyNewLog;
			killCount = earlyMilestone;
			broadcastSeen = earlyBroadcast;
		}
		clearEarly();
	}

	/** An item line names the drop only when the item is a known pet. */
	private void offerItemName(String item, boolean fromNewLogEntry) {
		String name = item.trim();
		if (name.endsWith(".") && !isPetItem(name)) name = name.substring(0, name.length() - 1).trim();
		if (isPetItem(name)) offer(name, fromNewLogEntry, null, null, false);
	}

	/** Evidence for a drop; the count and source only stick to the pet they name. */
	private void offer(String name, boolean fromNewLogEntry, String milestone, String source, boolean broadcast) {
		// Another pet, or a second broadcast for this one: it's the next drop's, arriving
		// while this drop waits out its loot window.
		boolean nextDrop = gameMessage != null && petName != null
			&& (!name.equalsIgnoreCase(petName) || (broadcast && broadcastSeen));
		if (gameMessage == null || nextDrop) {
			if (earlyName == null) earlyName = name;
			if (name.equalsIgnoreCase(earlyName)) {
				earlyNewLog |= fromNewLogEntry;
				if (milestone != null) earlyMilestone = milestone;
				if (source != null) earlySource = source;
				earlyBroadcast |= broadcast;
				earlyAge = 0;
			}
			return;
		}
		if (petName == null) petName = name;
		if (name.equalsIgnoreCase(petName)) {
			newLogEntry |= fromNewLogEntry;
			if (milestone != null) killCount = milestone;
			if (source != null) broadcastSource = source;
			broadcastSeen |= broadcast;
		}
	}

	private void clearEarly() {
		earlyName = null;
		earlyNewLog = false;
		earlyMilestone = null;
		earlySource = null;
		earlyBroadcast = false;
		earlyAge = 0;
	}

	private void flush() {
		if (gameMessage != null && isEnabled()) handleNotify();
		clearPending();
	}

	private void handleNotify() {
		Map<String, Object> petData = pendingData != null ? pendingData : new HashMap<>();
		if (pendingData == null) greenlogCounterSnapshot.attachTo(petData, null);
		petData.put("message", gameMessage);
		// A new collection log slot proves a first copy, even when it went to Probita.
		petData.put("obtained", !wouldHave || newLogEntry);
		if (petName != null && !petName.isEmpty()) petData.put("petName", petName);
		if (killCount != null && !killCount.isEmpty()) petData.put("killCount", killCount);
		String source = petSource();
		if (source != null) petData.put("source", source);
		if (petName == null) log.debug("Pet sent without a name after {} ticks: {}", ticksWaited, gameMessage);
		sendNotification(petData);
	}

	/** The broadcast's "from X", else the only NPC whose loot landed within the window; null when unsure. */
	private String petSource() {
		if (broadcastSource != null) return broadcastSource;
		// Sent early (a second pet, a logout) or across a hop: the kill window isn't trustworthy.
		if (noInference || client.getTickCount() - dropTick <= SOURCE_TICKS) return null;
		// Only NPCs this pet can come from: a missed boss loot must not hand the pet to a nearby goblin.
		Set<String> possible = petName == null ? null : PET_NPCS.get(petName.toLowerCase(Locale.ROOT).trim());
		if (possible == null) return null;
		String found = null;
		for (Loot loot : recentLoot) {
			if (Math.abs(loot.tick - dropTick) > SOURCE_TICKS) continue;
			if (found == null) found = loot.name;
			else if (!found.equalsIgnoreCase(loot.name)) return null;
		}
		return found != null && possible.contains(found.toLowerCase(Locale.ROOT)) ? found : null;
	}

	private static final class Loot {
		final String name;
		final int tick;

		Loot(String name, int tick) {
			this.name = name;
			this.tick = tick;
		}
	}

	/** "38 killcount from Zulrah." → "Zulrah"; null when there is no "from". */
	static String parseSource(String raw) {
		if (raw == null) return null;
		Matcher m = SOURCE_SUFFIX.matcher(raw.trim());
		if (!m.find()) return null;
		String source = m.group("source").trim();
		return source.isEmpty() ? null : source;
	}

	/** Trust system broadcasts; the catalogue only disambiguates a pet's own final period. */
	private String broadcastPetName(String rawName) {
		String name = SOURCE_SUFFIX.matcher(rawName.trim()).replaceFirst("");
		return isPetItem(name) || !name.endsWith(".") ? name : name.substring(0, name.length() - 1).trim();
	}

	/** "4,001 kills." or "38 killcount from Zulrah." → the count; a count whose number was stripped is none. */
	static String parseMilestone(String raw) {
		if (raw == null) return null;
		String milestone = SOURCE_SUFFIX.matcher(raw.trim()).replaceFirst("").trim();
		if (milestone.endsWith(".")) milestone = milestone.substring(0, milestone.length() - 1).trim();
		return milestone.matches(".*\\d.*") ? milestone : null;
	}

	private static boolean looksLikePetBroadcast(String message) {
		String lower = message.toLowerCase(Locale.ROOT);
		return lower.contains(" followed") || lower.contains("backpack") || lower.contains("something special");
	}


	/**
	 * Set of all known pet names (case-insensitive matching)
	 */
	private static final Set<String> PET_NAMES = Set.of(
		// Boss pets
		"abyssal orphan",
		"aggy",
		"baby mole",
		"baron",
		"beef",
		"bran",
		"butch",
		"callisto cub",
		"dom",
		"gull",
		"hellpuppy",
		"huberte",
		"ikkle hydra",
		"jal-nib-rek",
		"kalphite princess",
		"lil' zik",
		"lil'viathan",
		"little nightmare",
		"maggot marquess",
		"moxi",
		"mr mcgroot",
		"muphin",
		"nexling",
		"nid",
		"noon",
		"olmlet",
		"orion",
		"pet chaos elemental",
		"pet dagannoth prime",
		"pet dagannoth rex",
		"pet dagannoth supreme",
		"pet dark core",
		"pet general graardor",
		"pet k'ril tsutsaroth",
		"pet kraken",
		"pet kree'arra",
		"pet smoke devil",
		"pet snakeling",
		"pet zilyana",
		"phoenix",
		"prince black dragon",
		"scorpia's offspring",
		"scurry",
		"skotos",
		"smolcano",
		"smol heredit",
		"sraracha",
		"tiny tempor",
		"tumeken's guardian",
		"tzrek-jad",
		"venenatis spiderling",
		"vet'ion jr.",
		"vorki",
		"wisp",
		"yami",
		"youngllef",
		// Skill pets
		"baby chinchompa",
		"beaver",
		"giant squirrel",
		"heron",
		"rift guardian",
		"rock golem",
		"rocky",
		"soup",
		"tangleroot",
		// Other pets
		"abyssal protector",
		"bloodhound",
		"chompy chick",
		"herbi",
		"lil' creator",
		"pet penance queen",
		"quetzin"
	);

	/**
	 * NPCs whose kill can drop each boss pet (lower case). A pet missing here never gets
	 * an inferred source: skilling, minigame and raid pets, and any boss not listed.
	 */
	static final Map<String, Set<String>> PET_NPCS = Map.ofEntries(
		Map.entry("abyssal orphan", Set.of("abyssal sire")),
		Map.entry("baby mole", Set.of("giant mole")),
		Map.entry("callisto cub", Set.of("callisto", "artio")),
		Map.entry("hellpuppy", Set.of("cerberus")),
		Map.entry("kalphite princess", Set.of("kalphite queen")),
		Map.entry("pet chaos elemental", Set.of("chaos elemental", "chaos fanatic")),
		Map.entry("pet dagannoth prime", Set.of("dagannoth prime")),
		Map.entry("pet dagannoth rex", Set.of("dagannoth rex")),
		Map.entry("pet dagannoth supreme", Set.of("dagannoth supreme")),
		Map.entry("pet dark core", Set.of("corporeal beast")),
		Map.entry("pet general graardor", Set.of("general graardor")),
		Map.entry("pet k'ril tsutsaroth", Set.of("k'ril tsutsaroth")),
		Map.entry("pet kraken", Set.of("kraken")),
		Map.entry("pet kree'arra", Set.of("kree'arra")),
		Map.entry("pet smoke devil", Set.of("thermonuclear smoke devil")),
		Map.entry("pet snakeling", Set.of("zulrah")),
		Map.entry("pet zilyana", Set.of("commander zilyana")),
		Map.entry("prince black dragon", Set.of("king black dragon")),
		Map.entry("scorpia's offspring", Set.of("scorpia")),
		Map.entry("venenatis spiderling", Set.of("venenatis", "spindel")),
		Map.entry("vet'ion jr.", Set.of("vet'ion", "calvar'ion")),
		Map.entry("vorki", Set.of("vorkath")),
		Map.entry("ikkle hydra", Set.of("alchemical hydra")),
		Map.entry("sraracha", Set.of("sarachnis")),
		Map.entry("nexling", Set.of("nex")),
		Map.entry("muphin", Set.of("phantom muspah")),
		Map.entry("scurry", Set.of("scurrius")),
		Map.entry("nid", Set.of("araxxor")),
		Map.entry("baron", Set.of("duke sucellus")),
		Map.entry("butch", Set.of("vardorvis")),
		Map.entry("lil'viathan", Set.of("the leviathan")),
		Map.entry("wisp", Set.of("the whisperer")),
		Map.entry("skotos", Set.of("skotizo")),
		Map.entry("moxi", Set.of("amoxliatl")),
		Map.entry("little nightmare", Set.of("the nightmare", "phosani's nightmare")),
		Map.entry("yami", Set.of("yama"))
	);

	/**
	 * Check if an item name is a known pet
	 */
	static boolean isPetItem(String itemName) {
		if (itemName == null || itemName.isEmpty()) return false;
		String normalized = itemName.toLowerCase(Locale.ROOT).trim();
		// Direct match, or "pet " followed by a known name
		return PET_NAMES.contains(normalized)
			|| (normalized.startsWith("pet ") && PET_NAMES.contains(normalized.substring(4).trim()));
	}
}
