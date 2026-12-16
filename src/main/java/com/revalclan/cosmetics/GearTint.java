package com.revalclan.cosmetics;

import net.runelite.api.ColorTextureOverride;
import net.runelite.api.JagexColor;
import net.runelite.api.PlayerComposition;
import net.runelite.api.kit.KitType;

import java.util.EnumMap;
import java.util.Map;

/** Owns only overrides it created. Never edits an ItemComposition or shared model. */
final class GearTint {
	private static final KitType[] SLOTS = {
		KitType.WEAPON, KitType.SHIELD, KitType.CAPE, KitType.HEAD, KitType.TORSO, KitType.LEGS,
		KitType.HANDS, KitType.BOOTS
	};
	private final PlayerComposition composition;
	private final Map<KitType, Applied> applied = new EnumMap<>(KitType.class);

	GearTint(PlayerComposition composition) {
		this.composition = composition;
	}

	void apply(EffectTheme theme) {
		for (KitType slot : SLOTS) {
			int item = composition.getEquipmentId(slot);
			Applied previous = applied.get(slot);
			if (previous != null) {
				if (previous.item == item && previous.theme == theme
					&& composition.getColorTextureOverride(slot) == previous.owned) {
					continue;
				}
				restore(slot, previous);
				applied.remove(slot);
			}
			// Leave server dyes and other plugins' overrides alone.
			if (item < 0 || composition.getColorTextureOverride(slot) != null) {
				continue;
			}
			ColorTextureOverride override = composition.createColorTextureOverride(slot, item);
			short[] colors = override.getColorToReplaceWith();
			if (colors == null || colors.length == 0) {
				composition.removeColorTextureOverride(slot);
				continue;
			}
			for (int i = 0; i < colors.length; i++) {
				// Keep luminance variation so metal shading survives the tint.
				colors[i] = JagexColor.packHSL(theme.hue(), 5,
					Math.max(16, Math.min(110, JagexColor.unpackLuminance(colors[i]))));
			}
			applied.put(slot, new Applied(item, theme, override));
			composition.setHash();
		}
	}

	void clear() {
		applied.forEach(this::restore);
		applied.clear();
	}

	private void restore(KitType slot, Applied value) {
		if (composition.getColorTextureOverride(slot) == value.owned) {
			composition.removeColorTextureOverride(slot);
			composition.setHash();
		}
	}

	private static final class Applied {
		private final int item;
		private final EffectTheme theme;
		private final ColorTextureOverride owned;

		private Applied(int item, EffectTheme theme, ColorTextureOverride owned) {
			this.item = item;
			this.theme = theme;
			this.owned = owned;
		}
	}
}
