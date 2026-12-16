package com.revalclan.cosmetics;

import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import org.junit.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class CosmeticsOverlayTest {
	@Test
	public void auraStaysBesidePlayerWithRealClientFootprintUnits() {
		CosmeticsFixture f = new CosmeticsFixture();
		when(f.local.getFootprintSize()).thenReturn(128);
		when(f.config.fxWeapon()).thenReturn(false);
		when(f.config.fxGearGlow()).thenReturn(false);
		when(f.config.fxTrail()).thenReturn(false);
		when(f.client.getViewportWidth()).thenReturn(512);
		when(f.client.getViewportHeight()).thenReturn(512);
		when(f.client.getCameraX()).thenReturn(6528);
		when(f.client.getCameraY()).thenReturn(5928);
		when(f.client.getCameraZ()).thenReturn(-600);
		when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getScale()).thenReturn(512);
		f.manager.startUp();
		CosmeticsOverlay overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
		for (AuraStyle style : new AuraStyle[]{AuraStyle.RUNE_RING, AuraStyle.HALO, AuraStyle.ORBIT, AuraStyle.EMBERS}) {
			when(f.config.fxAura()).thenReturn(style);
			BufferedImage frame = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
			Graphics2D g = frame.createGraphics();
			overlay.render(g);
			g.dispose();
			int nearPlayer = 0;
			int farFromPlayer = 0;
			for (int y = 0; y < 512; y++) {
				for (int x = 0; x < 512; x++) {
					if ((frame.getRGB(x, y) >>> 24) != 0) {
						if (new Rectangle(185, 95, 145, 215).contains(x, y)) { nearPlayer++; }
						else { farFromPlayer++; }
					}
				}
			}
			assertTrue(style + " must appear next to the player", nearPlayer > 30);
			assertEquals(style + " must not surround distant tiles", 0, farFromPlayer);
		}
	}

	@Test
	public void rendersAllPalettesInsideViewportAndRestoresGraphicsState() throws Exception {
		CosmeticsFixture f = new CosmeticsFixture();
		when(f.client.getViewportWidth()).thenReturn(512);
		when(f.client.getViewportHeight()).thenReturn(512);
		when(f.client.getCameraX()).thenReturn(6528);
		when(f.client.getCameraY()).thenReturn(5928);
		when(f.client.getCameraZ()).thenReturn(-600);
		when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getScale()).thenReturn(512);
		when(f.config.fxGearGlow()).thenReturn(false);
		when(f.config.fxDebug()).thenReturn(true);
		f.manager.startUp();
		CosmeticsOverlay overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
		BufferedImage contactSheet = new BufferedImage(512 * EffectTheme.values().length, 512, BufferedImage.TYPE_INT_RGB);
		Graphics2D sheet = contactSheet.createGraphics();
		sheet.setColor(new Color(0x182124));
		sheet.fillRect(0, 0, contactSheet.getWidth(), contactSheet.getHeight());
		for (EffectTheme theme : EffectTheme.values()) {
			when(f.config.fxTheme()).thenReturn(theme);
			when(f.config.fxAura()).thenReturn(theme == EffectTheme.CELESTIAL ? AuraStyle.HALO : AuraStyle.RUNE_RING);
			BufferedImage frame = new BufferedImage(600, 600, BufferedImage.TYPE_INT_ARGB);
			Graphics2D graphics = frame.createGraphics();
			graphics.setClip(new Rectangle(0, 0, 600, 600));
			graphics.setColor(Color.PINK);
			overlay.render(graphics);
			assertEquals(Color.PINK, graphics.getColor());
			assertEquals(new Rectangle(0, 0, 600, 600), graphics.getClipBounds());
			graphics.dispose();
			int painted = 0;
			for (int y = 0; y < 600; y++) {
				for (int x = 0; x < 600; x++) {
					if ((frame.getRGB(x, y) >>> 24) != 0) {
						assertTrue("Particle escaped the viewport", x < 512 && y < 512);
						painted++;
					}
				}
			}
			assertTrue("No effects rendered for " + theme, painted > 100);
			sheet.drawImage(frame, theme.ordinal() * 512, 0, null);
			sheet.setColor(Color.WHITE);
			sheet.drawString(theme + " / synthetic camera, no actor model", theme.ordinal() * 512 + 20, 40);
		}
		sheet.dispose();
		File preview = new File("build/reports/cosmetics/particle-preview.png");
		assertTrue(preview.getParentFile().isDirectory() || preview.getParentFile().mkdirs());
		ImageIO.write(contactSheet, "png", preview);
	}

	@Test
	public void weaponEmitterStopsWhenWeaponIsUnequipped() {
		CosmeticsFixture f = new CosmeticsFixture();
		when(f.config.fxAura()).thenReturn(AuraStyle.OFF);
		when(f.config.fxGearGlow()).thenReturn(false);
		when(f.local.getPlayerComposition().getEquipmentId(net.runelite.api.kit.KitType.WEAPON)).thenReturn(-1);
		when(f.client.getViewportWidth()).thenReturn(512);
		when(f.client.getViewportHeight()).thenReturn(512);
		when(f.client.getCameraX()).thenReturn(6528);
		when(f.client.getCameraY()).thenReturn(5928);
		when(f.client.getCameraZ()).thenReturn(-600);
		when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getScale()).thenReturn(512);
		f.manager.startUp();
		CosmeticsOverlay overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
		BufferedImage frame = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
		Graphics2D graphics = frame.createGraphics();
		overlay.render(graphics);
		graphics.dispose();
		for (int pixel : frame.getRGB(0, 0, 512, 512, null, 0, 512)) {
			assertEquals(0, pixel);
		}
	}
}
