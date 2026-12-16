package com.revalclan.cosmetics;

import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.kit.KitType;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import org.junit.Test;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class GearVisualTest {
	private final CosmeticsFixture f = new CosmeticsFixture();
	private CosmeticsOverlay overlay;

	private void setup(boolean gpu) {
		when(f.client.getViewportWidth()).thenReturn(360); when(f.client.getViewportHeight()).thenReturn(360);
		when(f.client.getCameraX()).thenReturn(6528); when(f.client.getCameraY()).thenReturn(6150);
		when(f.client.getCameraZ()).thenReturn(-378); when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getScale()).thenReturn(512); when(f.client.isGpu()).thenReturn(gpu);
		when(f.client.getCameraFpX()).thenReturn(6528f); when(f.client.getCameraFpY()).thenReturn(6150f);
		when(f.client.getCameraFpZ()).thenReturn(-378f); when(f.client.getCameraFpPitch()).thenReturn((float) (Math.PI / 4));
		when(f.config.fxGearGlow()).thenReturn(false); when(f.config.fxAura()).thenReturn(AuraStyle.OFF);
		when(f.config.fxTrail()).thenReturn(false); when(f.config.fxCape()).thenReturn(true);
		when(f.local.getPlayerComposition().getEquipmentId(KitType.CAPE)).thenReturn(1007);
		when(f.config.fxCapeAttachment()).thenReturn(GearAttachmentMode.MANUAL);
		when(f.config.fxWeaponAttachment()).thenReturn(GearAttachmentMode.MANUAL);
		when(f.config.fxTheme()).thenReturn(EffectTheme.CELESTIAL);
		f.manager.startUp(); overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
	}

	private BufferedImage frame(int tick) {
		BufferedImage image = new BufferedImage(360, 360, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		overlay.renderFrame(g, 1_000_000_000L + tick * 50_000_000L, tick * .05);
		g.dispose();
		// Projection invokes many client getters; do not retain every frame's mock call history.
		clearInvocations(f.client, f.world, f.config, f.local);
		return image;
	}

	@Test public void everyCapeStyleHasDifferentVisibleBehaviourAndProducesAContactSheet() throws Exception {
		for (boolean gpu : new boolean[]{false, true}) {
			setup(gpu); when(f.config.fxWeapon()).thenReturn(false);
			Set<Integer> hashes = new HashSet<>(); BufferedImage sheet = sheet(3, 2);
			for (CapeStyle style : CapeStyle.values()) {
				when(f.config.fxCapeStyle()).thenReturn(style);
				f.manager.targets().iterator().next().gear.clear();
				BufferedImage image = null;
				for (int tick = 0; tick <= 30; tick++) {
					when(f.local.getLocalLocation()).thenReturn(new LocalPoint(6428 + tick * 4, 6528, WorldView.TOPLEVEL));
					image = frame(tick);
				}
				assertDistinct(hashes, style.toString(), image);
				cell(sheet, style.ordinal(), 3, style.toString(), image);
			}
			if (!gpu) { save("cape-effects", sheet); }
		}
	}

	@Test public void weaponEffectsChangeOverTimeAndHaveDifferentGeometryOnCpuAndGpu() throws Exception {
		for (boolean gpu : new boolean[]{false, true}) {
			setup(gpu); when(f.config.fxCape()).thenReturn(false);
			BufferedImage sheet = sheet(3, 3); Set<Integer> hashes = new HashSet<>(); int cell = 0;
			for (WeaponStyle style : WeaponStyle.values()) {
				if (style == WeaponStyle.AUTOMATIC) { continue; }
				when(f.config.fxWeaponStyle()).thenReturn(style); f.manager.targets().iterator().next().gear.clear();
				Set<Integer> animation = new HashSet<>(); BufferedImage representative = null; int painted = 0;
				for (int tick = 0; tick <= 45; tick++) {
					BufferedImage image = frame(tick); int[] pixels = pixels(image);
					animation.add(Arrays.hashCode(pixels)); int count = (int) Arrays.stream(pixels).filter(p -> (p >>> 24) != 0).count();
					if (count >= painted) { painted = count; representative = image; }
				}
				assertTrue("No animation: " + style, animation.size() > 5);
				assertDistinct(hashes, style.toString(), representative);
				cell(sheet, cell++, 3, style.toString(), representative);
			}
			if (!gpu) { save("weapon-effects", sheet); }
		}
	}

	@Test public void modelModeRendersOnAnAnimatedMeshAndStopsOnUnequip() {
		setup(false); when(f.config.fxWeapon()).thenReturn(false);
		when(f.config.fxCapeAttachment()).thenReturn(GearAttachmentMode.MODEL);
		net.runelite.api.ModelData raw = GearAttachmentsTest.cape();
		when(f.client.loadModelData(323)).thenReturn(raw);
		net.runelite.api.Model posed = GearAttachmentsTest.posed(raw, 5, true);
		when(f.local.getModel()).thenReturn(posed);
		assertTrue(Arrays.stream(pixels(frame(1))).anyMatch(p -> (p >>> 24) != 0));
		when(f.local.getPlayerComposition().getEquipmentId(KitType.CAPE)).thenReturn(-1);
		assertFalse(Arrays.stream(pixels(frame(2))).anyMatch(p -> (p >>> 24) != 0));
	}

	@Test public void entireHemGlowsEvenAtThePreviousIntensityAndDetail() {
		for (boolean gpu : new boolean[]{false, true}) {
			setup(gpu); when(f.config.fxWeapon()).thenReturn(false);
			when(f.config.fxCapeIntensity()).thenReturn(55); when(f.config.fxCapeDetail()).thenReturn(4);
			for (CapeStyle style : CapeStyle.values()) {
				when(f.config.fxCapeStyle()).thenReturn(style);
				BufferedImage image = frame(20);
				EffectAnchor anchor = new EffectAnchor(f.client, f.local);
				for (int i = 0; i <= 16; i++) {
					net.runelite.api.Point point = anchor.at((i / 16.0 - .5) * 54, -25, 37);
					int brightest = 0;
					for (int dy = -1; dy <= 1; dy++) {
						for (int dx = -1; dx <= 1; dx++) {
							brightest = Math.max(brightest, image.getRGB(point.getX() + dx, point.getY() + dy) >>> 24);
						}
					}
					assertTrue(style + " leaves a dim gap at hem sample " + i, brightest >= 110);
				}
			}
		}
	}

	@Test public void bladeAuraControlExpandsEnergeticStylesWithoutChangingLiquids() {
		setup(false); when(f.config.fxCape()).thenReturn(false);
		for (WeaponStyle style : new WeaponStyle[]{WeaponStyle.EMBER_EDGE, WeaponStyle.EDGE_GLINT,
			WeaponStyle.SOUL_TETHER, WeaponStyle.LIGHTNING_COIL, WeaponStyle.BLOOD_DRIP, WeaponStyle.VENOM_BUBBLES}) {
			when(f.config.fxWeaponStyle()).thenReturn(style);
			when(f.config.fxWeaponAuraWidth()).thenReturn(0); int[] narrow = pixels(frame(20));
			when(f.config.fxWeaponAuraWidth()).thenReturn(12); int[] wide = pixels(frame(20));
			if (style == WeaponStyle.BLOOD_DRIP || style == WeaponStyle.VENOM_BUBBLES) { assertArrayEquals(narrow, wide); }
			else {
				long narrowCount = Arrays.stream(narrow).filter(p -> (p >>> 24) >= 20).count();
				long wideCount = Arrays.stream(wide).filter(p -> (p >>> 24) >= 20).count();
				assertTrue(style + " needs a visible aura", wideCount > narrowCount * 1.35);
				assertTrue(style + " is still too faint", Arrays.stream(wide).filter(p -> (p >>> 24) >= 100).count() > 60);
			}
		}
	}

	private static void assertDistinct(Set<Integer> hashes, String style, BufferedImage image) {
		int[] pixels = pixels(image);
		assertTrue("No visible effect: " + style, Arrays.stream(pixels).filter(p -> (p >>> 24) != 0).count() > 2);
		assertTrue("Identical geometry: " + style, hashes.add(Arrays.hashCode(pixels)));
	}

	private static int[] pixels(BufferedImage image) { return image.getRGB(0, 0, 360, 360, null, 0, 360); }
	private static BufferedImage sheet(int cols, int rows) {
		BufferedImage image = new BufferedImage(cols * 360, rows * 360, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics(); g.setColor(new Color(0x30332C)); g.fillRect(0, 0, image.getWidth(), image.getHeight()); g.dispose();
		return image;
	}
	private void cell(BufferedImage sheet, int index, int cols, String label, BufferedImage image) {
		Graphics2D g = sheet.createGraphics(); int x = index % cols * 360, y = index / cols * 360;
		g.drawImage(image, x, y, null);
		g.setColor(new Color(0xE1D8BC)); g.drawString(label, x + 15, y + 302);
		g.setColor(new Color(0x8E9286)); g.drawString("Synthetic camera / no game model", x + 15, y + 324); g.dispose();
	}
	private static void save(String name, BufferedImage image) throws Exception {
		File file = new File("build/reports/cosmetics/" + name + ".png");
		assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs()); ImageIO.write(image, "png", file);
	}
}
