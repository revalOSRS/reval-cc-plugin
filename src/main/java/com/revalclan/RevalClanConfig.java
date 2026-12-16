package com.revalclan;

import com.revalclan.cosmetics.AuraStyle;
import com.revalclan.cosmetics.CapeStyle;
import com.revalclan.cosmetics.WeaponStyle;
import com.revalclan.cosmetics.GearAttachmentMode;
import com.revalclan.cosmetics.EffectTheme;
import com.revalclan.cosmetics.NativeEffect;
import com.revalclan.cosmetics.TrailStyle;
import com.revalclan.cosmetics.TrailMovement;
import com.revalclan.ui.HalloweenAppearance;
import java.awt.Color;
import net.runelite.client.config.Range;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;

/**
 * Which game events get tracked and sent to Reval is decided by the backend
 * (see FilterManager), not by the player. The only per-player switches left
 * here are the ones that change what the player themself sees or shares.
 */
@ConfigGroup("revalclan")
public interface RevalClanConfig extends Config {

	// ── Panel Settings ─────────────────────────────────────────────────
	@ConfigSection(
		name = "Panel Settings",
		description = "Customize the Reval side panel appearance",
		position = 0
	)
	String panelSection = "panelSection";

	@ConfigItem(
		keyName = "hideCompletedItems",
		name = "Hide completed items",
		description = "Only show incomplete milestones, combat achievements and collection log tiers on the profile",
		section = panelSection,
		position = 0
	)
	default boolean hideCompletedItems() {
		return false;
	}

	// ── Themes ─────────────────────────────────────────────────────────
	@ConfigSection(
		name = "Themes",
		description = "Seasonal themes for the Reval side panel",
		position = 1,
		closedByDefault = true
	)
	String themesSection = "themesSection";

	@ConfigItem(
		keyName = "halloweenTheme",
		name = "Halloween theme",
		description = "Pumpkin-orange tabs, candlelit cards and cobwebs. Automatic enables it in October; Off restores the normal theme. Changes reload the side panel.",
		section = themesSection,
		position = 0
	)
	default HalloweenAppearance halloweenTheme() {
		return HalloweenAppearance.AUTOMATIC;
	}

	// ── Profile cards ──────────────────────────────────────────────────
	@ConfigSection(
		name = "Profile cards",
		description = "Where the 'View Reval Profile' right-click option appears",
		position = 2
	)
	String profileCardsSection = "profileCardsSection";

	@ConfigItem(
		keyName = "profileCardsOnPlayers",
		name = "Players",
		description = "View Reval Profile when right-clicking a clan member in the world (off by default to keep the menu short)",
		section = profileCardsSection,
		position = 0
	)
	default boolean profileCardsOnPlayers() {
		return false;
	}

	@ConfigItem(
		keyName = "profileCardsInChat",
		name = "Chat",
		description = "View Reval Profile when right-clicking a clan member's name in chat",
		section = profileCardsSection,
		position = 1
	)
	default boolean profileCardsInChat() {
		return true;
	}

	@ConfigItem(
		keyName = "profileCardsInClanList",
		name = "Clan list",
		description = "View Reval Profile when right-clicking a member in the clan member list",
		section = profileCardsSection,
		position = 2
	)
	default boolean profileCardsInClanList() {
		return true;
	}

	// ── Events ─────────────────────────────────────────────────────────
	@ConfigSection(
		name = "Events",
		description = "Clan event features",
		position = 3
	)
	String clanEventsSection = "clanEventsSection";

	/**
	 * Keeps the old "teamNameColors" key on purpose: this used to be the single
	 * toggle for both surfaces, so anyone who had already switched colors off
	 * stays switched off for the clan list instead of having them reappear.
	 */
	@ConfigItem(
		keyName = "teamNameColors",
		name = "Team colors: clan list",
		description = "Color clan members' names by their event team in the clan member list",
		section = clanEventsSection,
		position = 0
	)
	default boolean teamColorsInClanList() {
		return true;
	}

	@ConfigItem(
		keyName = "teamColorsInChat",
		name = "Team colors: chat",
		description = "Color clan members' names by their event team in clan chat (off by default - chat is busy enough)",
		section = clanEventsSection,
		position = 1
	)
	default boolean teamColorsInChat() {
		return false;
	}

	// ── Notifications ──────────────────────────────────────────────────
	@ConfigSection(
		name = "Notifications",
		description = "What the plugin shows you and what it shares with the clan",
		position = 4
	)
	String eventsSection = "eventsSection";

	@ConfigItem(
		keyName = "showAnnouncements",
		name = "Show clan notifications",
		description = "Show Reval announcements and notifications in chat",
		section = eventsSection,
		position = 0
	)
	default boolean showAnnouncements() {
		return true;
	}

	@ConfigItem(
		keyName = "notifyDeath",
		name = "Send player deaths to Discord",
		description = "Post your deaths (and who killed you) to the clan Discord",
		section = eventsSection,
		position = 1
	)
	default boolean notifyDeath() {
		return true;
	}

	@ConfigItem(
		keyName = "notifyLeagues",
		name = "Leagues Events",
		description = "Track Leagues events (tasks, relics, areas, combat masteries)",
		section = eventsSection,
		position = 2
	)
	default boolean notifyLeagues() {
		return true;
	}

	// ── Clan NPC (prototype) ───────────────────────────────────────────
	/**
	 * A client-side NPC: a model parked on a tile, visible only to clanmates
	 * running this plugin. It exists nowhere on the server, so it has no
	 * hitbox, blocks nothing and nobody else can see it.
	 */
	@ConfigSection(
		name = "Clan NPC (prototype)",
		description = "A fake, client-side clan NPC standing in the Grand Exchange",
		position = 4,
		closedByDefault = true
	)
	String clanNpcSection = "clanNpcSection";

	@ConfigItem(
		keyName = "npcEnabled",
		name = "Show the clan NPC",
		description = "Spawn the Reval Slayer Master. Only you and other plugin users see him",
		section = clanNpcSection,
		position = 0
	)
	default boolean npcEnabled() {
		return false;
	}

	@ConfigItem(
		keyName = "npcLocation",
		name = "Tile",
		description = "Where he stands, as x,y,plane. '::revalnpc here' fills this in from your own tile",
		section = clanNpcSection,
		position = 1
	)
	default String npcLocation() {
		return "3164,3483,0";
	}

	@ConfigItem(
		keyName = "npcBaseId",
		name = "Base NPC id",
		description = "Whose appearance he borrows from the cache (default: Duradel)",
		section = clanNpcSection,
		position = 2
	)
	default int npcBaseId() {
		return net.runelite.api.gameval.NpcID.SLAYER_MASTER_5_DURADEL;
	}

	@ConfigItem(
		keyName = "npcAnimation",
		name = "Idle animation",
		description = "Animation id to loop; 0 leaves the model in its default pose. "
			+ "An animation from another framemap will distort the model",
		section = clanNpcSection,
		position = 3
	)
	default int npcAnimation() {
		return net.runelite.api.gameval.AnimationID.HUMAN_READY;
	}

	@ConfigItem(
		keyName = "npcRestFacing",
		name = "Resting direction",
		description = "Which way he faces when nobody is near, in jau: "
			+ "0 south, 512 west, 1024 north, 1536 east. '::revalnpc face' points him at you",
		section = clanNpcSection,
		position = 4
	)
	default int npcRestFacing() {
		return 0;
	}

	@ConfigItem(
		keyName = "npcChatter",
		name = "Idle chatter",
		description = "Let him say random things to passers-by",
		section = clanNpcSection,
		position = 5
	)
	default boolean npcChatter() {
		return true;
	}

	@ConfigItem(
		keyName = "npcChatterInChat",
		name = "Chatter in the chatbox",
		description = "Also put idle chatter in the chatbox, not just above his head",
		section = clanNpcSection,
		position = 6
	)
	default boolean npcChatterInChat() {
		return false;
	}

	@ConfigItem(
		keyName = "npcDebug",
		name = "Show clickbox",
		description = "Outline the area the mouse has to be in for him to be hoverable",
		section = clanNpcSection,
		position = 7
	)
	default boolean npcDebug() {
		return false;
	}

	@ConfigSection(
		name = "Cosmetics lab (experimental)",
		description = "Local visual experiments for you, named players and your follower",
		position = 5,
		closedByDefault = true
	)
	String cosmeticsSection = "cosmeticsSection";

	@ConfigItem(
		keyName = "fxEnabled",
		name = "Enable cosmetics lab",
		description = "Enable local cosmetics. Use ::revalfx list for all presets",
		section = cosmeticsSection,
		position = 0
	)
	default boolean fxEnabled() {
		return false;
	}

	@ConfigItem(
		keyName = "fxTheme",
		name = "Theme",
		description = "Particle shapes, motion and palette. Changing theme here preserves your selected aura and trail styles",
		section = cosmeticsSection,
		position = 1
	)
	default EffectTheme fxTheme() {
		return EffectTheme.INFERNO;
	}

	@ConfigItem(
		keyName = "fxPlayers",
		name = "Also preview on players",
		description = "Comma-separated display names. Always includes you; previews up to 7 additional players within 15 tiles. These settings are local",
		section = cosmeticsSection,
		position = 2
	)
	default String fxPlayers() {
		return "";
	}

	@ConfigItem(
		keyName = "fxWeapon",
		name = "Weapon effects",
		description = "Follow the equipped weapon with the effect selected under Cosmetics: weapons",
		section = cosmeticsSection,
		position = 3
	)
	default boolean fxWeapon() {
		return true;
	}

	@ConfigItem(
		keyName = "fxAura",
		name = "Player aura",
		description = "Choose the player aura shape; changes are visible immediately",
		section = fxAuraSection,
		position = 4
	)
	default AuraStyle fxAura() {
		return AuraStyle.RUNE_RING;
	}

	@ConfigItem(
		keyName = "fxGearGlow",
		name = "Gear outline glow",
		description = "Outline the entire player model in the theme colour",
		section = cosmeticsSection,
		position = 5
	)
	default boolean fxGearGlow() {
		return false;
	}

	@ConfigItem(
		keyName = "fxGearTint",
		name = "Tint recolourable gear",
		description = "Tint equipment with cache recolour slots. Items without them will not change; existing dyes and overrides are preserved",
		section = cosmeticsSection,
		position = 6
	)
	default boolean fxGearTint() {
		return false;
	}

	@ConfigItem(
		keyName = "fxCape",
		name = "Cape effects",
		description = "Animate the cape hem and leave a short dissolving wake while moving",
		section = cosmeticsSection,
		position = 7
	)
	default boolean fxCape() {
		return false;
	}

	@ConfigItem(
		keyName = "fxTrail",
		name = "Footstep trail",
		description = "Leave distance-spaced marks. Configure the style and movement below",
		section = fxTrailSection,
		position = 8
	)
	default boolean fxTrail() {
		return true;
	}

	@ConfigItem(
		keyName = "fxPet",
		name = "Pet effects",
		description = "Orbit, particles and glow on your current follower, including cats. Uses the client follower reference",
		section = cosmeticsSection,
		position = 9
	)
	default boolean fxPet() {
		return true;
	}

	@ConfigItem(
		keyName = "fxPlayerNative",
		name = "Player 3D effect",
		description = "Loop a native cache effect on selected players; independent of the custom particles",
		section = cosmeticsSection,
		position = 10
	)
	default NativeEffect fxPlayerNative() {
		return NativeEffect.OFF;
	}

	@ConfigItem(
		keyName = "fxPetNative",
		name = "Pet 3D effect",
		description = "Loop a native cache effect on your follower when pet effects are enabled",
		section = cosmeticsSection,
		position = 11
	)
	default NativeEffect fxPetNative() {
		return NativeEffect.OFF;
	}

	@Range(min = 4, max = 40)
	@ConfigItem(
		keyName = "fxDensity",
		name = "Classic / pet density",
		description = "Count for classic theme motes and pets. New cape and weapon styles have separate detail and release controls",
		section = cosmeticsSection,
		position = 12
	)
	default int fxDensity() {
		return 18;
	}

	@Range(min = -128, max = 128)
	@ConfigItem(
		keyName = "fxWeaponSide",
		name = "Weapon side offset",
		description = "Manual/classic attachment: local units to the player right; negative moves left",
		section = fxWeaponSection,
		position = 13
	)
	default int fxWeaponSide() {
		return 30;
	}

	@Range(min = -128, max = 128)
	@ConfigItem(
		keyName = "fxWeaponForward",
		name = "Weapon forward offset",
		description = "Manual/classic attachment: local units in front of the player",
		section = fxWeaponSection,
		position = 14
	)
	default int fxWeaponForward() {
		return 10;
	}

	@Range(min = 0, max = 300)
	@ConfigItem(
		keyName = "fxWeaponHeight",
		name = "Weapon base height",
		description = "Manual/classic attachment: emitter height above the ground in local units",
		section = fxWeaponSection,
		position = 15
	)
	default int fxWeaponHeight() {
		return 85;
	}

	@Range(min = 0, max = 200)
	@ConfigItem(
		keyName = "fxWeaponLength",
		name = "Weapon effect length",
		description = "Manual/classic attachment: vertical length of the emitter",
		section = fxWeaponSection,
		position = 16
	)
	default int fxWeaponLength() {
		return 75;
	}

	@ConfigItem(
		keyName = "fxDebug",
		name = "Show attachment guides",
		description = "Mark player feet, aura extent and weapon attachment; ::revalfx status reports active styles",
		section = cosmeticsSection,
		position = 17
	)
	default boolean fxDebug() {
		return false;
	}

	@ConfigSection(name = "Cosmetics: auras", description = "Shape, size and movement around players and pets", position = 7, closedByDefault = true)
	String fxAuraSection = "fxAuraSection";

	@ConfigSection(name = "Cosmetics: footstep trails", description = "Distance-spaced marks with live style and colour controls", position = 8, closedByDefault = true)
	String fxTrailSection = "fxTrailSection";

	@Range(min = 50, max = 200)
	@ConfigItem(keyName = "fxParticleSize", name = "Particle size (%)",
		description = "Size of classic theme motes and pet particles", section = cosmeticsSection, position = 18)
	default int fxParticleSize() {
		return 100;
	}

	@ConfigItem(keyName = "fxPetAura", name = "Pet aura",
		description = "Independent aura shape for your follower", section = fxAuraSection, position = 5)
	default AuraStyle fxPetAura() {
		return AuraStyle.ORBIT;
	}

	@Range(min = 20, max = 120)
	@ConfigItem(keyName = "fxAuraRadius", name = "Aura radius",
		description = "Radius in local units; 128 units is one tile. Pet auras also adapt to follower size", section = fxAuraSection, position = 6)
	default int fxAuraRadius() {
		return 48;
	}

	@Range(min = -80, max = 100)
	@ConfigItem(keyName = "fxAuraHeight", name = "Aura height offset",
		description = "Raise or lower the selected aura relative to its normal attachment", section = fxAuraSection, position = 7)
	default int fxAuraHeight() {
		return 0;
	}

	@Range(min = 0, max = 200)
	@ConfigItem(keyName = "fxAuraSpeed", name = "Aura speed (%)",
		description = "Animation speed; zero freezes the aura for inspection", section = fxAuraSection, position = 8)
	default int fxAuraSpeed() {
		return 100;
	}

	@Range(min = 10, max = 100)
	@ConfigItem(keyName = "fxAuraOpacity", name = "Aura opacity (%)",
		description = "Visibility of the aura only", section = fxAuraSection, position = 9)
	default int fxAuraOpacity() {
		return 75;
	}

	@Range(min = 4, max = 32)
	@ConfigItem(keyName = "fxAuraDensity", name = "Aura detail",
		description = "Particle count for swirls and embers. Geometric styles retain their silhouette", section = fxAuraSection, position = 10)
	default int fxAuraDensity() {
		return 14;
	}

	@ConfigItem(keyName = "fxTrailStyle", name = "Trail style",
		description = "Boot prints, paws, runes, ripples, roots, cracks, chips, comet wake, puddles or embers", section = fxTrailSection, position = 9)
	default TrailStyle fxTrailStyle() {
		return TrailStyle.FOOTPRINTS;
	}

	@Range(min = 300, max = 5000)
	@ConfigItem(keyName = "fxTrailLifetime", name = "Trail lifetime (ms)",
		description = "How long each mark lasts before fading out", section = fxTrailSection, position = 10)
	default int fxTrailLifetime() {
		return 1800;
	}

	@Range(min = 12, max = 128)
	@ConfigItem(keyName = "fxTrailSpacing", name = "Step spacing",
		description = "Distance between marks in local units; 128 units is one tile", section = fxTrailSection, position = 11)
	default int fxTrailSpacing() {
		return 48;
	}

	@Range(min = 0, max = 80)
	@ConfigItem(keyName = "fxTrailWidth", name = "Foot separation",
		description = "Distance between left and right tracks in local units", section = fxTrailSection, position = 12)
	default int fxTrailWidth() {
		return 22;
	}

	@Range(min = 50, max = 250)
	@ConfigItem(keyName = "fxTrailSize", name = "Mark size (%)",
		description = "Scale of each footprint, rune or ripple", section = fxTrailSection, position = 13)
	default int fxTrailSize() {
		return 100;
	}

	@Range(min = 10, max = 100)
	@ConfigItem(keyName = "fxTrailOpacity", name = "Trail opacity (%)",
		description = "Visibility of the trail independently of the aura", section = fxTrailSection, position = 14)
	default int fxTrailOpacity() {
		return 75;
	}

	@Range(min = 1, max = 6)
	@ConfigItem(keyName = "fxTrailDetail", name = "Trail detail",
		description = "Debris and secondary particles per mark", section = fxTrailSection, position = 15)
	default int fxTrailDetail() {
		return 3;
	}

	@ConfigItem(keyName = "fxTrailMovement", name = "Create trails while",
		description = "Only emit marks during the selected movement; turning in place leaves none", section = fxTrailSection, position = 16)
	default TrailMovement fxTrailMovement() {
		return TrailMovement.WALK_AND_RUN;
	}

	@ConfigItem(keyName = "fxTrailCustomColor", name = "Custom trail colour",
		description = "Use the colour below instead of the selected theme palette", section = fxTrailSection, position = 17)
	default boolean fxTrailCustomColor() {
		return false;
	}

	@ConfigItem(keyName = "fxTrailColor", name = "Trail colour",
		description = "Custom trail colour; enable Custom trail colour to apply", section = fxTrailSection, position = 18)
	default Color fxTrailColor() {
		return new Color(0xB49B72);
	}

	@ConfigItem(keyName = "fxPetTrail", name = "Pet trail",
		description = "Let your follower leave its own movement trail", section = fxTrailSection, position = 19)
	default boolean fxPetTrail() {
		return true;
	}

	@ConfigItem(keyName = "fxPetTrailStyle", name = "Pet trail style",
		description = "Independent style for your follower", section = fxTrailSection, position = 20)
	default TrailStyle fxPetTrailStyle() {
		return TrailStyle.PAWPRINTS;
	}

	@ConfigSection(name = "Cosmetics: capes", description = "Glowing full-width hems, particles and dissolving wakes", position = 9, closedByDefault = true)
	String fxCapeSection = "fxCapeSection";

	@ConfigSection(name = "Cosmetics: weapons", description = "Blade drips, edge effects and staff orb radiance", position = 10, closedByDefault = true)
	String fxWeaponSection = "fxWeaponSection";

	@ConfigItem(keyName = "fxCapeStyle", name = "Cape effect",
		description = "Each style changes how the hem and wake behave", section = fxCapeSection, position = 0)
	default CapeStyle fxCapeStyle() {
		return CapeStyle.EMBER_HEM;
	}

	@ConfigItem(keyName = "fxCapeAttachment", name = "Cape attachment",
		description = "Mesh follows the animated hem. Manual uses the width, back and height controls", section = fxCapeSection, position = 1)
	default GearAttachmentMode fxCapeAttachment() {
		return GearAttachmentMode.MODEL;
	}

	@Range(min = 10, max = 100)
	@ConfigItem(keyName = "fxCapeIntensity", name = "Cape intensity (%)",
		description = "Brightness of the hem and its wake", section = fxCapeSection, position = 2)
	default int fxCapeIntensity() {
		return 85;
	}

	@ConfigItem(keyName = "fxCapeWake", name = "Cape movement wake",
		description = "Leave a short trail from the hem only while moving", section = fxCapeSection, position = 3)
	default boolean fxCapeWake() {
		return true;
	}

	@Range(min = 200, max = 1600)
	@ConfigItem(keyName = "fxCapeLifetime", name = "Wake lifetime (ms)",
		description = "Shorter keeps the dissolving trail close to the cape", section = fxCapeSection, position = 4)
	default int fxCapeLifetime() {
		return 650;
	}

	@Range(min = 2, max = 10)
	@ConfigItem(keyName = "fxCapeDetail", name = "Hem detail",
		description = "Density across the entire hem; even low detail retains a continuous glow", section = fxCapeSection, position = 5)
	default int fxCapeDetail() {
		return 6;
	}

	@Range(min = 50, max = 160)
	@ConfigItem(keyName = "fxCapeSpread", name = "Hem width (%)",
		description = "Scale the effect around the detected hem centre", section = fxCapeSection, position = 6)
	default int fxCapeSpread() {
		return 100;
	}

	@Range(min = -30, max = 30)
	@ConfigItem(keyName = "fxCapeLift", name = "Hem height adjustment",
		description = "Raise or lower the attachment a few local units", section = fxCapeSection, position = 7)
	default int fxCapeLift() {
		return 2;
	}

	@Range(min = 0, max = 80)
	@ConfigItem(keyName = "fxCapeBack", name = "Manual cape back",
		description = "Distance behind the player in manual attachment mode", section = fxCapeSection, position = 8)
	default int fxCapeBack() {
		return 25;
	}

	@Range(min = 0, max = 180)
	@ConfigItem(keyName = "fxCapeHeight", name = "Manual hem height",
		description = "Height above feet in manual attachment mode", section = fxCapeSection, position = 9)
	default int fxCapeHeight() {
		return 35;
	}

	@Range(min = 10, max = 100)
	@ConfigItem(keyName = "fxCapeWidth", name = "Manual cape width",
		description = "Full hem width in manual attachment mode", section = fxCapeSection, position = 10)
	default int fxCapeWidth() {
		return 54;
	}

	@ConfigItem(keyName = "fxCapeCustomColor", name = "Custom cape colour",
		description = "Override the cape effect palette", section = fxCapeSection, position = 11)
	default boolean fxCapeCustomColor() {
		return false;
	}

	@ConfigItem(keyName = "fxCapeColor", name = "Cape colour",
		description = "Used when Custom cape colour is enabled", section = fxCapeSection, position = 12)
	default Color fxCapeColor() {
		return new Color(0xE7AA51);
	}

	@ConfigItem(keyName = "fxWeaponStyle", name = "Weapon effect",
		description = "Automatic: blood for Arkan, sun orb for Shadow, edge glint for other weapons", section = fxWeaponSection, position = 0)
	default WeaponStyle fxWeaponStyle() {
		return WeaponStyle.AUTOMATIC;
	}

	@ConfigItem(keyName = "fxWeaponAttachment", name = "Weapon attachment",
		description = "Mesh follows the weapon pose. Manual uses side, forward, height and length", section = fxWeaponSection, position = 1)
	default GearAttachmentMode fxWeaponAttachment() {
		return GearAttachmentMode.MODEL;
	}

	@Range(min = 10, max = 100)
	@ConfigItem(keyName = "fxWeaponIntensity", name = "Weapon intensity (%)",
		description = "Brightness of attached effects and released particles", section = fxWeaponSection, position = 2)
	default int fxWeaponIntensity() {
		return 60;
	}

	@Range(min = 1, max = 12)
	@ConfigItem(keyName = "fxWeaponRate", name = "Release rate per second",
		description = "Liquid drops per second; smouldering edge releases twice this many embers", section = fxWeaponSection, position = 3)
	default int fxWeaponRate() {
		return 4;
	}

	@Range(min = 50, max = 180)
	@ConfigItem(keyName = "fxWeaponSize", name = "Weapon effect size (%)",
		description = "Size of droplets, edge sparks and orb radiance", section = fxWeaponSection, position = 4)
	default int fxWeaponSize() {
		return 100;
	}

	@Range(min = 300, max = 2000)
	@ConfigItem(keyName = "fxWeaponLifetime", name = "Particle lifetime (ms)",
		description = "Maximum life of released weapon particles", section = fxWeaponSection, position = 5)
	default int fxWeaponLifetime() {
		return 1100;
	}

	@ConfigItem(keyName = "fxWeaponImpacts", name = "Small ground impacts",
		description = "Let blood and venom leave a tiny fading landing mark", section = fxWeaponSection, position = 6)
	default boolean fxWeaponImpacts() {
		return true;
	}

	@ConfigItem(keyName = "fxWeaponCustomColor", name = "Custom weapon colour",
		description = "Override effect colours; blood is red and the sun orb is amber by default", section = fxWeaponSection, position = 7)
	default boolean fxWeaponCustomColor() {
		return false;
	}

	@ConfigItem(keyName = "fxWeaponColor", name = "Weapon colour",
		description = "Used when Custom weapon colour is enabled", section = fxWeaponSection, position = 8)
	default Color fxWeaponColor() {
		return new Color(0xE7AA51);
	}
	@Range(min = 0, max = 20)
	@ConfigItem(keyName = "fxCapeGlowWidth", name = "Hem glow width",
		description = "Width of the glow around the full bottom edge; zero retains just the bright seam", section = fxCapeSection, position = 13)
	default int fxCapeGlowWidth() { return 7; }

	@Range(min = 1, max = 12)
	@ConfigItem(keyName = "fxCapeParticleRate", name = "Hem particle release rate",
		description = "Releases across the whole hem per second, while idle and moving", section = fxCapeSection, position = 14)
	default int fxCapeParticleRate() { return 8; }

	@Range(min = 300, max = 1600)
	@ConfigItem(keyName = "fxCapeParticleLifetime", name = "Hem particle lifetime (ms)",
		description = "Lifetime of particles released from the hem, separate from the movement wake", section = fxCapeSection, position = 15)
	default int fxCapeParticleLifetime() { return 900; }

	@Range(min = 50, max = 250)
	@ConfigItem(keyName = "fxCapeParticleSize", name = "Hem particle size (%)",
		description = "Size of released cinders, ash, frost and lights", section = fxCapeSection, position = 16)
	default int fxCapeParticleSize() { return 130; }

	@Range(min = 6, max = 50)
	@ConfigItem(keyName = "fxCapeParticleReach", name = "Hem particle reach",
		description = "How far particles rise or fall away from the hem in local units", section = fxCapeSection, position = 17)
	default int fxCapeParticleReach() { return 24; }

	@Range(min = 0, max = 24)
	@ConfigItem(keyName = "fxWeaponAuraWidth", name = "Blade aura width",
		description = "Glow around smouldering edge, soul tether, lightning coil and travelling glint; zero keeps their cores", section = fxWeaponSection, position = 9)
	default int fxWeaponAuraWidth() { return 9; }

}
