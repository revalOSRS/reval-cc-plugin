package com.revalclan.cosmetics;

import net.runelite.api.ColorTextureOverride;
import net.runelite.api.JagexColor;
import net.runelite.api.PlayerComposition;
import net.runelite.api.kit.KitType;
import org.junit.Before;
import org.junit.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class GearTintTest {
	private PlayerComposition composition;
	private Map<KitType, ColorTextureOverride> overrides;
	private short[] original;
	private GearTint tint;

	@Before
	public void setUp() {
		composition = mock(PlayerComposition.class);
		overrides = new EnumMap<>(KitType.class);
		original = new short[]{JagexColor.packHSL(12, 3, 30), JagexColor.packHSL(12, 3, 90)};
		when(composition.getEquipmentId(any())).thenReturn(-1);
		when(composition.getEquipmentId(KitType.WEAPON)).thenReturn(4151);
		when(composition.getColorTextureOverride(any())).thenAnswer(call -> overrides.get(call.getArgument(0)));
		when(composition.createColorTextureOverride(any(), anyInt())).thenAnswer(call -> {
			ColorTextureOverride override = mock(ColorTextureOverride.class);
			when(override.getColorToReplaceWith()).thenReturn(original.clone());
			overrides.put(call.getArgument(0), override);
			return override;
		});
		doAnswer(call -> overrides.remove(call.getArgument(0))).when(composition).removeColorTextureOverride(any());
		tint = new GearTint(composition);
	}

	@Test
	public void preservesShadingAndOriginalCacheColorsAndRestoresOnClear() {
		short[] before = original.clone();
		tint.apply(EffectTheme.FROST);
		short[] colors = overrides.get(KitType.WEAPON).getColorToReplaceWith();
		assertEquals(EffectTheme.FROST.hue(), JagexColor.unpackHue(colors[0]));
		assertEquals(30, JagexColor.unpackLuminance(colors[0]));
		assertEquals(90, JagexColor.unpackLuminance(colors[1]));
		assertArrayEquals(before, original);
		tint.apply(EffectTheme.FROST);
		verify(composition, times(1)).createColorTextureOverride(KitType.WEAPON, 4151);
		tint.clear();
		assertTrue(overrides.isEmpty());
		verify(composition, times(2)).setHash();
	}

	@Test
	public void preservesExistingDyesAndOtherPluginsOverrides() {
		ColorTextureOverride dye = mock(ColorTextureOverride.class);
		overrides.put(KitType.WEAPON, dye);
		tint.apply(EffectTheme.INFERNO);
		tint.clear();
		assertSame(dye, overrides.get(KitType.WEAPON));
		verify(composition, never()).createColorTextureOverride(any(), anyInt());
	}

	@Test
	public void equipmentSwapAndUnequipCannotLeaveOldTintBehind() {
		tint.apply(EffectTheme.INFERNO);
		ColorTextureOverride old = overrides.get(KitType.WEAPON);
		when(composition.getEquipmentId(KitType.WEAPON)).thenReturn(4587);
		tint.apply(EffectTheme.INFERNO);
		assertNotSame(old, overrides.get(KitType.WEAPON));
		verify(composition).createColorTextureOverride(KitType.WEAPON, 4587);
		when(composition.getEquipmentId(KitType.WEAPON)).thenReturn(-1);
		tint.apply(EffectTheme.INFERNO);
		assertTrue(overrides.isEmpty());
	}

	@Test
	public void cleanupDoesNotRemoveANewerServerOverride() {
		tint.apply(EffectTheme.INFERNO);
		ColorTextureOverride server = mock(ColorTextureOverride.class);
		overrides.put(KitType.WEAPON, server);
		tint.clear();
		assertSame(server, overrides.get(KitType.WEAPON));
	}

	@Test
	public void itemsWithoutRecolourSlotsAreLeftUnchanged() {
		original = new short[0];
		tint.apply(EffectTheme.INFERNO);
		assertTrue(overrides.isEmpty());
		verify(composition, never()).setHash();
	}
}
