package com.revalclan.notifiers;

import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.ScriptEvent;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/** The contract belongs to a fight. A contract kill can also roll a random unique. */
final class YamaContractTracker {
	// yama_contract_setup(obj, model) sets interface 914's label from the item's param 2264.
	private static final int SETUP = 7879;
	private static final int LABEL = 2264;
	private static final Set<Integer> CONTRACTS = Set.of(
		ItemID.YAMA_SPECIAL_CONTRACT, ItemID.YAMA_SPELL_CONTRACT, ItemID.YAMA_2H_CONTRACT,
		ItemID.YAMA_HEAVYRANGED_CONTRACT, ItemID.YAMA_BINDING_CONTRACT, ItemID.YAMA_ARMOUR_CONTRACT,
		ItemID.YAMA_SHARD_CONTRACT, ItemID.YAMA_CATALYST_CONTRACT, ItemID.YAMA_WORM_CONTRACT,
		ItemID.YAMA_HORN_CONTRACT, ItemID.YAMA_PET_CONTRACT
	);

	private static final int NONE = 0;
	private static final int UNKNOWN = -1;
	// Setup can precede the summon, and server loot can follow the throne becoming occupied.
	private static final int SUMMON_TICKS = 15;
	private static final int LOOT_TICKS = 10;

	private boolean sawIdle;
	private boolean fighting;
	private boolean interrupted;
	private boolean lootSeen;
	private int contract = UNKNOWN;
	private int setupTicks;
	private int lootTicks;

	void onScript(ScriptPreFired event) {
		if (event.getScriptId() != SETUP) return;
		ScriptEvent input = event.getScriptEvent();
		Object[] args = input == null || input.getSource() != null ? null : input.getArguments();
		contract = args != null && args.length == 3 && Integer.valueOf(SETUP).equals(args[0])
			&& args[1] instanceof Integer && CONTRACTS.contains(args[1]) ? (int) args[1] : UNKNOWN;
		if (!fighting) {
			setupTicks = SUMMON_TICKS;
			lootTicks = 0;
		}
	}

	void onTick(Client client) {
		// Varbit 16286 transforms the occupied throne (124) into the empty one (14157).
		if (client.getVarbitValue(VarbitID.YAMA_THRONE_STATE) == 0) {
			sawIdle = true;
			fighting = false;
			if (setupTicks > 0 && --setupTicks == 0) interrupted = true;
			if (lootTicks > 0 && --lootTicks == 0 && !lootSeen) interrupted = true;
			return;
		}

		if (!fighting) {
			// A brief throne reset without a reward can be a phase change. Once
			// loot arrived, even a back-to-back fight needs fresh evidence.
			boolean resumed = lootTicks > 0 && !lootSeen;
			if (setupTicks == 0 && !resumed) {
				contract = sawIdle && !interrupted ? NONE : UNKNOWN;
			}
			setupTicks = 0;
			interrupted = lootSeen = false;
			fighting = true;
		}
		lootTicks = LOOT_TICKS;

		// A plugin enabled mid-fight can still read the active HUD. Reading a contract
		// in the inventory opens a different interface and never qualifies.
		if (contract <= NONE) {
			Widget label = client.getWidget(InterfaceID.YamaContractFight.CONTRACT_NAME);
			if (label != null && !label.isHidden()) {
				contract = fromLabel(client, label.getText());
			}
		}
	}

	private static int fromLabel(Client client, String text) {
		if (text == null || text.isBlank()) return UNKNOWN;
		for (int id : CONTRACTS) {
			var item = client.getItemDefinition(id);
			if (item != null && text.equals(item.getStringValue(LABEL))) return id;
		}
		return UNKNOWN;
	}

	void onLoot() {
		lootSeen = true;
	}

	Integer forLoot() {
		return lootTicks > 0 && contract != UNKNOWN ? contract : null;
	}

	void onSceneLoad() {
		boolean unfinished = interrupted || setupTicks > 0 || (lootTicks > 0 && !lootSeen);
		reset();
		interrupted = unfinished;
	}

	void reset() {
		sawIdle = fighting = interrupted = lootSeen = false;
		contract = UNKNOWN;
		setupTicks = lootTicks = 0;
	}
}
