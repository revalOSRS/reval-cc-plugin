package com.revalclan.notifiers;

import com.revalclan.collectionlog.GreenlogCounterSnapshot;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.HashMap;
import java.util.HashSet;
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
 *   <li>"Untradeable drop: X" and the new collection log line, in chat, popup or clan broadcast,</li>
 *   <li>the new follower, or the pet that landed in the backpack.</li>
 * </ul>
 * Evidence may arrive before the personal message, so it is kept for a few ticks.
 * Without a name the event still goes out; the server keeps it pending and names it
 * from the next collection log sync or an admin.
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

	private static final Pattern CLAN_COLLECTION_LOG_PATTERN = Pattern.compile(
		"^(?<user>[\\w -]+?) received a new collection log item: (?<item>.+?)(?: \\([\\d,]+/[\\d,]+\\))?\\.?$",
		Pattern.CASE_INSENSITIVE
	);

	/** A clan line may carry its channel name in front: "[Reval] Name has a funny feeling…". */
	private static final Pattern CHANNEL_PREFIX = Pattern.compile("^\\[[^\\]]{1,20}\\] ");

	private static final Pattern SOURCE_SUFFIX = Pattern.compile("\\s+from\\s+.+$", Pattern.CASE_INSENSITIVE);

	private static final String POPUP_PREFIX = "New item:";

	/** How long to wait for a name after the personal message before sending without one. */
	static final int MAX_TICKS_WAIT = 10;
	/** Once named, how long to wait for the broadcast's count (it can trail the item line). */
	static final int MILESTONE_WAIT = 3;
	/** How long evidence seen before the personal message stays usable. */
	static final int LOOKBACK_TICKS = 5;

	private enum Kind { FOLLOWER, BACKPACK, WOULD_HAVE }

	// The pending drop, from its personal message until it is sent.
	private Kind kind;
	private String gameMessage;
	private int ticksWaited;
	private int ticksNamed;
	private String petName;
	/** A new collection log slot named it: a first copy, even when the game said "would have been followed" (sent to Probita). */
	private boolean newLogEntry;
	private String killCount;
	private Map<String, Object> pendingData;
	private int followerBefore = -1;
	private Set<String> petItemsBefore = Set.of();

	// Evidence that arrived before any personal message.
	private String earlyName;
	private boolean earlyNewLog;
	private String earlyMilestone;
	private int earlyAge;

	private boolean popupStarted;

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
			if (kind != null) flush();
			startDrop(message);
			return;
		}

		Matcher untradeable = UNTRADEABLE_PATTERN.matcher(message);
		if (untradeable.find()) offerItemName(untradeable.group(1), false);
		Matcher collection = COLLECTION_LOG_PATTERN.matcher(message);
		if (collection.find()) offerItemName(collection.group("item"), true);
	}

	/** Clan, group ironman, guest clan and friends chat system broadcasts. */
	public void onClanNotification(String raw) {
		if (!isEnabled()) return;
		String message = CHANNEL_PREFIX.matcher(raw).replaceFirst("");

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
		offer(broadcastPetName(clan.group("pet")), false, parseMilestone(clan.group("milestone")));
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

	public void onGameTick() {
		if (kind == null) {
			if (earlyName != null || earlyMilestone != null) {
				if (++earlyAge > LOOKBACK_TICKS) clearEarly();
			}
			return;
		}

		// First tick after the personal message: the drop tick's varp and XP updates are applied
		if (pendingData == null) {
			pendingData = new HashMap<>();
			greenlogCounterSnapshot.attachTo(pendingData, null);
		}
		ticksWaited++;

		if (petName == null) petName = physicalEvidence();
		if (petName != null) ticksNamed++;

		boolean settled = petName != null && (killCount != null || ticksNamed >= MILESTONE_WAIT);
		if (settled || ticksWaited > MAX_TICKS_WAIT) flush();
	}

	@Override
	public void reset() {
		kind = null;
		gameMessage = null;
		ticksWaited = 0;
		ticksNamed = 0;
		petName = null;
		newLogEntry = false;
		killCount = null;
		pendingData = null;
		followerBefore = -1;
		petItemsBefore = Set.of();
		popupStarted = false;
		clearEarly();
	}

	private void startDrop(String message) {
		String lower = message.toLowerCase(Locale.ROOT);
		kind = lower.contains("would have been") ? Kind.WOULD_HAVE
			: lower.contains("backpack") ? Kind.BACKPACK : Kind.FOLLOWER;
		gameMessage = message;
		ticksWaited = 0;
		ticksNamed = 0;
		followerBefore = followerId();
		petItemsBefore = petItemsInInventory();
		if (earlyName != null || earlyMilestone != null) {
			petName = earlyName;
			newLogEntry = earlyNewLog;
			killCount = earlyMilestone;
		}
		clearEarly();
	}

	/** An item line names the drop only when the item is a known pet. */
	private void offerItemName(String item, boolean fromNewLogEntry) {
		String name = item.trim();
		if (name.endsWith(".") && !isPetItem(name)) name = name.substring(0, name.length() - 1).trim();
		if (isPetItem(name)) offer(name, fromNewLogEntry, null);
	}

	private void offer(String name, boolean fromNewLogEntry, String milestone) {
		if (kind == null) {
			if (earlyName == null) earlyName = name;
			earlyNewLog |= fromNewLogEntry && name.equalsIgnoreCase(earlyName);
			if (milestone != null) earlyMilestone = milestone;
			earlyAge = 0;
			return;
		}
		if (petName == null) petName = name;
		if (name.equalsIgnoreCase(petName)) {
			newLogEntry |= fromNewLogEntry;
			if (milestone != null) killCount = milestone;
		}
	}

	private void clearEarly() {
		earlyName = null;
		earlyNewLog = false;
		earlyMilestone = null;
		earlyAge = 0;
	}

	/** The pet that just started following, or just appeared in the backpack. */
	private String physicalEvidence() {
		if (kind == Kind.FOLLOWER) {
			NPC follower = client.getFollower();
			if (follower != null && follower.getId() != followerBefore && isPetItem(follower.getName())) return follower.getName();
		} else if (kind == Kind.BACKPACK) {
			Set<String> now = petItemsInInventory();
			now.removeAll(petItemsBefore);
			if (now.size() == 1) return now.iterator().next();
		}
		return null;
	}

	private int followerId() {
		NPC follower = client.getFollower();
		return follower == null ? -1 : follower.getId();
	}

	private Set<String> petItemsInInventory() {
		Set<String> pets = new HashSet<>();
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null) return pets;
		for (Item item : inventory.getItems()) {
			if (item == null || item.getId() <= 0) continue;
			String name = itemManager.getItemComposition(item.getId()).getName();
			if (isPetItem(name)) pets.add(name);
		}
		return pets;
	}

	private void flush() {
		if (kind != null && isEnabled()) handleNotify();
		reset();
	}

	private void handleNotify() {
		Map<String, Object> petData = pendingData != null ? pendingData : new HashMap<>();
		if (pendingData == null) greenlogCounterSnapshot.attachTo(petData, null);
		petData.put("message", gameMessage);
		// A new collection log slot proves a first copy, even when it went to Probita.
		petData.put("obtained", kind != Kind.WOULD_HAVE || newLogEntry);
		if (petName != null && !petName.isEmpty()) petData.put("petName", petName);
		if (killCount != null && !killCount.isEmpty()) petData.put("killCount", killCount);
		if (petName == null) log.debug("Pet sent without a name after {} ticks: {}", ticksWaited, gameMessage);
		sendNotification(petData);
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

	private static String clean(String text) {
		return text == null ? "" : Text.removeTags(text.replace("<br>", " ")).replace('\u00A0', ' ').trim();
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
	 * Check if an item name is a known pet
	 */
	static boolean isPetItem(String itemName) {
		if (itemName == null || itemName.isEmpty()) return false;
		String normalized = itemName.toLowerCase(Locale.ROOT).trim();
		// Direct match, or "pet " followed by a known name
		return PET_NAMES.contains(normalized)
			|| (normalized.startsWith("pet ") && PET_NAMES.contains(normalized.substring(4).trim()));
	}

	private boolean isLocalPlayer(String name) {
		if (client.getLocalPlayer() == null) return false;
		String playerName = client.getLocalPlayer().getName();
		return playerName != null && Text.toJagexName(name).equalsIgnoreCase(Text.toJagexName(playerName));
	}
}
