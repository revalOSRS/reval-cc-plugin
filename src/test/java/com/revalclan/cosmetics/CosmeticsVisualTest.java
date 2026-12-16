package com.revalclan.cosmetics;

import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.events.ConfigChanged;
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

public class CosmeticsVisualTest {
	private static final long NOW = 2_000_000_000L;
	private final CosmeticsFixture f = new CosmeticsFixture();
	private CosmeticsOverlay overlay;

	private void setupCamera(boolean gpu) {
		when(f.client.getViewportWidth()).thenReturn(400);
		when(f.client.getViewportHeight()).thenReturn(440);
		when(f.client.getCameraX()).thenReturn(6528);
		when(f.client.getCameraY()).thenReturn(6150);
		when(f.client.getCameraZ()).thenReturn(-378);
		when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getScale()).thenReturn(512);
		when(f.client.isGpu()).thenReturn(gpu);
		when(f.client.getCameraFpX()).thenReturn(6528f);
		when(f.client.getCameraFpY()).thenReturn(6150f);
		when(f.client.getCameraFpZ()).thenReturn(-378f);
		when(f.client.getCameraFpPitch()).thenReturn((float) (Math.PI / 4));
		when(f.config.fxGearGlow()).thenReturn(false);
		f.manager.startUp();
		overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
	}

	private BufferedImage frame() {
		BufferedImage image = new BufferedImage(400, 440, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		overlay.renderFrame(g, NOW, 2.4);
		g.dispose();
		return image;
	}

	@Test
	public void everyAuraSwitchChangesVisibleGeometryImmediatelyOnCpuAndGpu() {
		for (boolean gpu : new boolean[]{false, true}) {
			setupCamera(gpu);
			when(f.config.fxWeapon()).thenReturn(false);
			when(f.config.fxTrail()).thenReturn(false);
			Set<Integer> hashes = new HashSet<>();
			for (AuraStyle style : AuraStyle.values()) {
				when(f.config.fxAura()).thenReturn(style);
				ConfigChanged event = new ConfigChanged();
				event.setGroup("revalclan"); event.setKey("fxAura");
				f.manager.onConfigChanged(event);
				BufferedImage image = frame();
				int[] pixels = image.getRGB(0, 0, 400, 440, null, 0, 400);
				assertTrue("Aura geometry did not change: " + style, hashes.add(Arrays.hashCode(pixels)));
				long visible = Arrays.stream(pixels).filter(p -> (p >>> 24) != 0).count();
				if (style == AuraStyle.OFF) { assertEquals(0, visible); }
				else { assertTrue("Aura did not render: " + style, visible > 30); }
			}
		}
	}

	@Test
	public void changingAuraDoesNotEraseExistingFootsteps() {
		setupCamera(false);
		CosmeticsManager.Target target = f.manager.targets().iterator().next();
		seedTrail(target);
		int count = target.trail.marks.size();
		assertTrue(count > 0);
		when(f.config.fxAura()).thenReturn(AuraStyle.HALO);
		ConfigChanged event = new ConfigChanged();
		event.setGroup("revalclan"); event.setKey("fxAura");
		f.manager.onConfigChanged(event);
		assertSame(target, f.manager.targets().iterator().next());
		assertEquals(count, target.trail.marks.size());
	}

	@Test
	public void createsContactSheetsAndTrailStylesHaveDifferentGeometry() throws Exception {
		setupCamera(false);
		CosmeticsManager.Target target = f.manager.targets().iterator().next();
		seedTrail(target);
		BufferedImage themes = sheet(EffectTheme.values().length);
		for (EffectTheme theme : EffectTheme.values()) {
			when(f.config.fxTheme()).thenReturn(theme);
			when(f.config.fxAura()).thenReturn(theme.aura);
			when(f.config.fxTrailStyle()).thenReturn(theme.trail);
			cell(themes, theme.ordinal(), theme.name().toLowerCase(), frame());
		}
		save("themes", themes);
		when(f.config.fxWeapon()).thenReturn(false);
		when(f.config.fxTrail()).thenReturn(false);
		when(f.config.fxTheme()).thenReturn(EffectTheme.ANCIENT);
		BufferedImage auras = sheet(AuraStyle.values().length - 1);
		for (AuraStyle style : AuraStyle.values()) {
			if (style == AuraStyle.OFF) { continue; }
			when(f.config.fxAura()).thenReturn(style);
			cell(auras, style.ordinal() - 1, style.toString(), frame());
		}
		save("auras", auras);
		when(f.config.fxAura()).thenReturn(AuraStyle.OFF);
		when(f.config.fxTrail()).thenReturn(true);
		BufferedImage trails = sheet(TrailStyle.values().length);
		Set<Integer> hashes = new HashSet<>();
		for (TrailStyle style : TrailStyle.values()) {
			when(f.config.fxTrailStyle()).thenReturn(style);
			BufferedImage image = frame();
			assertTrue("Trail style did not change: " + style,
				hashes.add(Arrays.hashCode(image.getRGB(0, 0, 400, 440, null, 0, 400))));
			cell(trails, style.ordinal(), style.toString(), image);
		}
		save("trails", trails);
	}

	private void seedTrail(CosmeticsManager.Target target) {
		for (int i = 0; i <= 40; i++) {
			LocalPoint location = new LocalPoint(6288 + i * 6, 6528 + (int) (24 * Math.sin(i * Math.PI / 40)), WorldView.TOPLEVEL);
			when(f.local.getLocalLocation()).thenReturn(location);
			target.trail.sample(f.client, f.local, 1_000_000_000L + i * 20_000_000L, f.config);
		}
	}

	private static BufferedImage sheet(int count) {
		BufferedImage image = new BufferedImage(2000, ((count + 4) / 5) * 440, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(0x252A24)); g.fillRect(0, 0, image.getWidth(), image.getHeight()); g.dispose();
		return image;
	}

	private void cell(BufferedImage sheet, int index, String label, BufferedImage image) {
		Graphics2D g = sheet.createGraphics();
		int x = index % 5 * 400, y = index / 5 * 440;
		g.drawImage(image, x, y, null);
		// A grey reference line marks feet-to-head, not a simulated game model.
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		Point feet = a.at(0, 0, 0), head = a.at(0, 0, a.height);
		g.setColor(new Color(0x55594E));
		g.drawLine(x + feet.getX(), y + feet.getY(), x + head.getX(), y + head.getY());
		g.drawLine(x + feet.getX() - 4, y + feet.getY(), x + feet.getX() + 4, y + feet.getY());
		g.setColor(new Color(0xDED6B6)); g.drawString(label, x + 16, y + 380);
		g.setColor(new Color(0x8F9384)); g.drawString("Synthetic projection / grey = actor anchor", x + 16, y + 402);
		g.dispose();
	}

	private static void save(String name, BufferedImage image) throws Exception {
		File file = new File("build/reports/cosmetics/" + name + ".png");
		assertTrue(file.getParentFile().isDirectory() || file.getParentFile().mkdirs());
		ImageIO.write(image, "png", file);
	}
}
