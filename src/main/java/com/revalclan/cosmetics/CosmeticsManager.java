package com.revalclan.cosmetics;

import com.revalclan.RevalClanConfig;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.WorldView;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.PlayerDespawned;
import net.runelite.api.kit.KitType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.util.Text;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** All actor state belongs to the client thread. No cosmetic preferences leave the client. */
@Singleton
public class CosmeticsManager {
	private static final String GROUP = "revalclan";
	private static final int MAX_PLAYERS = 8;
	private final Client client;
	private final ClientThread clientThread;
	private final ConfigManager configManager;
	private final RevalClanConfig config;
	private final Map<Actor, Target> targets = new IdentityHashMap<>();
	private volatile boolean running;

	@Inject
	public CosmeticsManager(Client client, ClientThread clientThread, ConfigManager configManager,
							RevalClanConfig config) {
		this.client = client;
		this.clientThread = clientThread;
		this.configManager = configManager;
		this.config = config;
	}

	public void startUp() {
		running = true;
		clientThread.invoke(this::refresh);
	}

	public void shutDown() {
		running = false;
		clientThread.invoke(this::clear);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event) {
		if (GROUP.equals(event.getGroup()) && event.getKey() != null && event.getKey().startsWith("fx")) {
			// Pure visual changes are read on the next frame. Preserve trails and
			// native animation progress while experimenting with aura controls.
			clientThread.invoke(this::refresh);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event) {
		if (event.getGameState() != GameState.LOGGED_IN) {
			clear();
		}
	}

	@Subscribe
	public void onNpcDespawned(NpcDespawned event) { remove(event.getNpc()); }

	@Subscribe
	public void onPlayerDespawned(PlayerDespawned event) { remove(event.getPlayer()); }

	@Subscribe
	public void onGameTick(GameTick event) { refresh(); }

	@Subscribe
	public void onClientTick(ClientTick event) {
		if (!isActive()) {
			return;
		}
		long now = System.nanoTime();
		for (Target target : targets.values()) {
			if (!eligible(target.actor)) {
				target.clear();
				continue;
			}
			target.nativeEffect.update(target.pet ? config.fxPetNative() : config.fxPlayerNative());
			if (config.fxTrail() && (!target.pet || config.fxPetTrail())) {
				target.trail.sample(client, target.actor, now, config);
			} else {
				target.trail.clear();
			}
		}
	}

	boolean isActive() {
		return running && config.fxEnabled() && client.getGameState() == GameState.LOGGED_IN;
	}

	Iterable<Target> targets() { return targets.values(); }

	private void refresh() {
		if (!isActive() || client.getLocalPlayer() == null) {
			clear();
			return;
		}
		List<Actor> selected = new ArrayList<>();
		Player local = client.getLocalPlayer();
		if (eligible(local)) {
			selected.add(local);
		}
		Set<String> names = parseNames(config.fxPlayers());
		WorldView world = local.getWorldView();
		if (!names.isEmpty() && world != null) {
			for (Player player : world.players()) {
				if (selected.size() >= MAX_PLAYERS) {
					break;
				}
				if (player != local && player.getName() != null
					&& names.contains(Text.standardize(player.getName())) && eligible(player)) {
					selected.add(player);
				}
			}
		}
		NPC pet = config.fxPet() ? client.getFollower() : null;
		if (pet != null && eligible(pet)) {
			selected.add(pet);
		}
		for (Actor actor : new ArrayList<>(targets.keySet())) {
			if (!selected.contains(actor)) {
				remove(actor);
			}
		}
		for (Actor actor : selected) {
			Target target = targets.computeIfAbsent(actor, a -> new Target(a, a instanceof NPC));
			PlayerComposition composition = actor instanceof Player ? ((Player) actor).getPlayerComposition() : null;
			if (target.composition != composition) {
				if (target.tint != null) {
					target.tint.clear();
				}
				target.composition = composition;
				target.tint = composition == null ? null : new GearTint(composition);
			}
			if (target.tint != null) {
				if (config.fxGearTint()) {
					target.tint.apply(config.fxTheme());
				} else {
					target.tint.clear();
				}
			}
		}
	}

	boolean eligible(Actor actor) {
		Player local = client.getLocalPlayer();
		if (local == null || actor.isDead() || actor.getWorldView() != local.getWorldView()
			|| actor.getLocalLocation() == null || local.getLocalLocation() == null
			|| actor.getWorldLocation() == null || local.getWorldLocation() == null
			|| actor.getWorldLocation().getPlane() != local.getWorldLocation().getPlane()
			|| actor.getLocalLocation().distanceTo(local.getLocalLocation()) > 15 * 128) {
			return false;
		}
		return !(actor instanceof Player) || (((Player) actor).getPlayerComposition() != null
			&& ((Player) actor).getPlayerComposition().getTransformedNpcId() == -1);
	}

	static Set<String> parseNames(String raw) {
		return raw == null ? Collections.emptySet() : Stream.of(raw.split(","))
			.map(Text::standardize).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
	}

	private void remove(Actor actor) {
		Target target = targets.remove(actor);
		if (target != null) {
			target.clear();
		}
	}

	private void clear() {
		targets.values().forEach(Target::clear);
		targets.clear();
	}

	@Subscribe
	public void onCommandExecuted(CommandExecuted event) {
		if (!"revalfx".equalsIgnoreCase(event.getCommand())) {
			return;
		}
		String[] args = event.getArguments();
		String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
		if ("off".equals(action) || "on".equals(action)) {
			set("fxEnabled", "on".equals(action));
			message("Cosmetics " + action + ".");
		} else if ("cape".equals(action) || "weapon".equals(action)) {
			try {
				String name = args.length < 2 ? "" : String.join("_", java.util.Arrays.copyOfRange(args, 1, args.length))
					.toUpperCase(Locale.ROOT).replace('-', '_');
				boolean cape = "cape".equals(action);
				if ("OFF".equals(name)) { set(cape ? "fxCape" : "fxWeapon", false); }
				else {
					if (cape) { set("fxCapeStyle", CapeStyle.valueOf(name)); }
					else { set("fxWeaponStyle", WeaponStyle.valueOf(name)); }
					set(cape ? "fxCape" : "fxWeapon", true);
				}
				message(action + " updated. " + (config.fxEnabled() ? "" : "Use ::revalfx on to enable previews."));
			} catch (IllegalArgumentException ex) {
				message("cape".equals(action) ? "Capes: off, " + enumNames(CapeStyle.values())
					: "Weapons: off, " + enumNames(WeaponStyle.values()));
			}
		} else if ("aura".equals(action) || "trail".equals(action)) {
			try {
				String name = args.length < 2 ? "" : String.join("_", java.util.Arrays.copyOfRange(args, 1, args.length))
					.toUpperCase(Locale.ROOT).replace('-', '_');
				if ("aura".equals(action)) {
					set("fxAura", AuraStyle.valueOf(name));
				} else if ("OFF".equals(name)) {
					set("fxTrail", false);
				} else {
					set("fxTrailStyle", TrailStyle.valueOf(name));
					set("fxTrail", true);
				}
				message(action + " updated. " + (config.fxEnabled() ? "" : "Use ::revalfx on to enable previews."));
			} catch (IllegalArgumentException ex) {
				message("aura".equals(action) ? "Auras: " + enumNames(AuraStyle.values()) : "Trails: off, " + enumNames(TrailStyle.values()));
			}
		} else if ("list".equals(action)) {
			message("Themes: " + enumNames(EffectTheme.values()));
			message("::revalfx aura <style> | trail <style> | cape <style> | weapon <style> | on | off | status");
		} else if ("status".equals(action)) {
			Player local = client.getLocalPlayer();
			PlayerComposition composition = local == null ? null : local.getPlayerComposition();
			NPC follower = client.getFollower();
			message((config.fxEnabled() ? "Enabled" : "Disabled") + ", " + config.fxTheme()
				+ "; aura=" + config.fxAura() + "; radius=" + config.fxAuraRadius()
				+ "; trail=" + (config.fxTrail() ? config.fxTrailStyle() : "Off")
				+ "; cape=" + (config.fxCape() ? config.fxCapeStyle() : "Off")
				+ "; weapon FX=" + config.fxWeaponStyle() + "; targets=" + targets.size() + "; weapon="
				+ (composition == null ? -1 : composition.getEquipmentId(KitType.WEAPON))
				+ "; follower=" + (follower == null ? "none" : follower.getId()) + ". Local preview only.");
		} else {
			EffectTheme theme;
			try {
				theme = EffectTheme.valueOf(action.toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ex) {
				message("::revalfx <theme> | aura <style> | trail <style> | cape <style> | weapon <style> | list | on | off | status");
				message("Fine-tune in Reval Clan > Cosmetics lab (experimental). Presets reset effect switches, not attachment offsets.");
				return;
			}
			set("fxTheme", theme);
			set("fxWeapon", true);
			set("fxGearGlow", false);
			set("fxGearTint", false);
			set("fxCape", true);
			set("fxTrail", true);
			set("fxPet", true);
			set("fxPlayerNative", NativeEffect.OFF);
			set("fxPetNative", NativeEffect.OFF);
			set("fxAura", theme.aura);
			set("fxTrailStyle", theme.trail);
			set("fxPetAura", AuraStyle.ORBIT);
			set("fxPetTrail", true);
			set("fxEnabled", true);
			message(theme + " preset enabled. Equip a weapon and take out your pet. ::revalfx off clears everything.");
		}
	}

	private static String enumNames(Enum<?>[] values) {
		return Stream.of(values).map(v -> v.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
	}

	private void set(String key, Object value) { configManager.setConfiguration(GROUP, key, value); }

	private void message(String text) {
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Reval FX: " + text, "", false);
	}

	static final class Target {
		final Actor actor;
		final boolean pet;
		final ActorEffect nativeEffect;
		final FootstepTrail trail = new FootstepTrail();
		final GearEffectState gear = new GearEffectState();
		PlayerComposition composition;
		GearTint tint;

		Target(Actor actor, boolean pet) {
			this.actor = actor;
			this.pet = pet;
			this.nativeEffect = new ActorEffect(actor);
		}

		void clear() {
			nativeEffect.clear();
			if (tint != null) {
				tint.clear();
			}
			trail.clear();
			gear.clear();
		}
	}

}
