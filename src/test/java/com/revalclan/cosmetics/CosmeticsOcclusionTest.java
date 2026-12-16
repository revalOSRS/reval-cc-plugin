package com.revalclan.cosmetics;

import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.kit.KitType;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import org.junit.Test;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class CosmeticsOcclusionTest {
	private final CosmeticsFixture f = new CosmeticsFixture();
	private final Tile[][][] tiles = new Tile[4][104][104];
	private final Tile tile = mock(Tile.class);
	private final Model wall = mock(Model.class);
	private final GameObject object = mock(GameObject.class);
	private CosmeticsOverlay overlay;

	private void setup(boolean gpu, int xOffset, int yOffset) {
		when(f.client.getViewportWidth()).thenReturn(360); when(f.client.getViewportHeight()).thenReturn(360);
		when(f.client.getViewportXOffset()).thenReturn(xOffset); when(f.client.getViewportYOffset()).thenReturn(yOffset);
		when(f.client.getCameraX()).thenReturn(6528); when(f.client.getCameraY()).thenReturn(6150);
		when(f.client.getCameraZ()).thenReturn(-378); when(f.client.getCameraPitch()).thenReturn(2048);
		when(f.client.getCameraFpX()).thenReturn(6528f); when(f.client.getCameraFpY()).thenReturn(6150f);
		when(f.client.getCameraFpZ()).thenReturn(-378f); when(f.client.getCameraFpPitch()).thenReturn((float) (Math.PI / 4));
		when(f.client.isGpu()).thenReturn(gpu); when(f.client.getScale()).thenReturn(512);
		when(f.config.fxAura()).thenReturn(AuraStyle.OFF); when(f.config.fxTrail()).thenReturn(false);
		when(f.config.fxWeaponAttachment()).thenReturn(GearAttachmentMode.MANUAL);
		when(f.config.fxWeaponStyle()).thenReturn(WeaponStyle.EMBER_EDGE);
		Scene scene = mock(Scene.class);
		when(f.world.getScene()).thenReturn(scene); when(scene.getTiles()).thenReturn(tiles);
		f.manager.startUp(); overlay = new CosmeticsOverlay(f.client, f.config, f.manager, mock(ModelOutlineRenderer.class));
		when(wall.getModel()).thenReturn(wall);
		when(wall.getVerticesCount()).thenReturn(4); when(wall.getFaceCount()).thenReturn(2);
		when(wall.getVerticesX()).thenReturn(new float[]{-220, 220, 220, -220});
		when(wall.getVerticesZ()).thenReturn(new float[]{0, 0, 0, 0});
		when(wall.getFaceIndices1()).thenReturn(new int[]{0, 0});
		when(wall.getFaceIndices2()).thenReturn(new int[]{1, 2});
		when(wall.getFaceIndices3()).thenReturn(new int[]{2, 3});
		when(wall.getFaceColors3()).thenReturn(new int[]{1, 1});
		when(object.getX()).thenReturn(6528); when(object.getRenderable()).thenReturn(wall);
		when(tile.getGameObjects()).thenReturn(new GameObject[]{object});
	}

	private void wall(int distance, int height) {
		when(object.getY()).thenReturn(distance);
		when(wall.getVerticesY()).thenReturn(new float[]{0, 0, -height, -height});
		tiles[0][51][50] = tile;
	}

	@Test public void solidForegroundObjectHidesWeaponEffectsOnCpuAndGpu() {
		for (boolean gpu : new boolean[]{false, true}) {
			setup(gpu, 0, 0); tiles[0][51][50] = null;
			assertTrue("Control: weapon effect must be visible", count(frame()) > 20);
			wall(6400, 400);
			assertEquals("Opaque geometry between camera and weapon must hide its glow", 0, count(frame()));
		}
	}

	@Test public void lowWallOnlyClipsCoveredPortionAndMovingItBehindRestoresVisibility() {
		setup(false, 71, 49);
		long clear = count(frame()); wall(6400, 200);
		BufferedImage partial = frame(); long visible = count(partial);
		assertTrue("Exposed tip must remain visible", visible > 20);
		assertTrue("Covered lower blade must disappear", visible < clear * .8);
		for (int y = 49 + 97; y < 49 + 360; y++) {
			for (int x = 71; x < 71 + 360; x++) { assertEquals("Glow leaked below the wall edge", 0, partial.getRGB(x, y)); }
		}
		wall(6900, 400);
		assertTrue("An object behind the weapon must not hide it", count(frame()) >= clear * .95);
		tiles[0][51][50] = null;
		assertEquals("Opening/removing the obstacle must restore the effect immediately", clear, count(frame()));
	}

	@Test public void capesAurasAndGroundTrailsUseTheSameDepthTest() {
		setup(true, 35, 27); when(f.config.fxWeapon()).thenReturn(false);
		when(f.config.fxCape()).thenReturn(true);
		when(f.config.fxCapeAttachment()).thenReturn(GearAttachmentMode.MANUAL);
		when(f.local.getPlayerComposition().getEquipmentId(KitType.CAPE)).thenReturn(1007);
		assertTrue(count(frame()) > 20); wall(6400, 400); assertEquals(0, count(frame()));
		when(f.config.fxCape()).thenReturn(false);
		for (AuraStyle style : new AuraStyle[]{AuraStyle.RUNE_RING, AuraStyle.HALO, AuraStyle.TWIN_SPIRAL}) {
			when(f.config.fxAura()).thenReturn(style); tiles[0][51][50] = null; assertTrue(count(frame()) > 20);
			tiles[0][51][50] = tile; assertEquals(style + " leaked through the wall", 0, count(frame()));
		}
		when(f.config.fxAura()).thenReturn(AuraStyle.OFF); when(f.config.fxTrail()).thenReturn(true);
		CosmeticsManager.Target target = f.manager.targets().iterator().next();
		for (int i = 0; i < 12; i++) {
			when(f.local.getLocalLocation()).thenReturn(new LocalPoint(6450 + i * 7, 6528, WorldView.TOPLEVEL));
			target.trail.sample(f.client, f.local, 1_000_000_000L + i * 50_000_000L, f.config);
		}
		tiles[0][51][50] = null; assertTrue(count(frame()) > 10);
		tiles[0][51][50] = tile; assertEquals("Old ground marks must also be occluded", 0, count(frame()));
	}

	@Test public void invisibleFacesDoNotCreateSolidOccluders() {
		setup(false, 0, 0); wall(6400, 400); assertEquals(0, count(frame()));
		when(wall.getFaceColors3()).thenReturn(new int[]{-2, -2}); assertTrue(count(frame()) > 20);
		when(wall.getFaceColors3()).thenReturn(new int[]{1, 1});
		when(wall.getFaceTransparencies()).thenReturn(new byte[]{(byte) 255, (byte) 255}); assertTrue(count(frame()) > 20);
	}

	@Test public void nearPlaneCrossingGeometryDoesNotLeaveAHole() {
		setup(false, 0, 0); wall(6200, 500);
		assertEquals(0, count(frame()));
	}

	@Test public void rotatingCameraAndObjectPreservesOcclusion() {
		for (boolean gpu : new boolean[]{false, true}) {
			setup(gpu, 17, 29); tiles[0][51][50] = null;
			when(f.client.getCameraX()).thenReturn(6906); when(f.client.getCameraY()).thenReturn(6528);
			when(f.client.getCameraYaw()).thenReturn(4096);
			when(f.client.getCameraFpX()).thenReturn(6906f); when(f.client.getCameraFpY()).thenReturn(6528f);
			when(f.client.getCameraFpYaw()).thenReturn((float) (Math.PI / 2));
			when(f.local.getCurrentOrientation()).thenReturn(512);
			assertTrue(count(frame()) > 20);
			wall(6528, 400); when(object.getX()).thenReturn(6656); when(object.getModelOrientation()).thenReturn(1536);
			assertEquals(0, count(frame()));
		}
	}

	@Test public void hiddenAndSelectivelyRemovedRoofsDoNotOccludeEffects() {
		setup(true, 0, 0); wall(6400, 400);
		tiles[0][51][50] = null; tiles[1][51][50] = tile;
		assertEquals(0, count(frame()));
		when(f.client.getVarbitValue(net.runelite.api.gameval.VarbitID.OPTION_HIDE_ROOFTOPS)).thenReturn(1);
		assertTrue(count(frame()) > 20);
		when(f.client.getVarbitValue(net.runelite.api.gameval.VarbitID.OPTION_HIDE_ROOFTOPS)).thenReturn(0);
		Scene scene = f.world.getScene();
		int[][][] roofs = new int[4][Constants.EXTENDED_SCENE_SIZE][Constants.EXTENDED_SCENE_SIZE];
		roofs[0][91][90] = 7; roofs[0][91][91] = 7;
		when(scene.getRoofs()).thenReturn(roofs);
		when(scene.getRoofRemovalMode()).thenReturn(Constants.ROOF_FLAG_POSITION);
		assertTrue("Removed roof group uses extended coordinates and the lower plane", count(frame()) > 20);
		when(scene.getRoofRemovalMode()).thenReturn(Constants.ROOF_FLAG_HOVERED);
		assertEquals("Position removal must not apply when only hover removal is enabled", 0, count(frame()));
	}

	@Test public void optionalModelOutlineAlsoDisappearsBehindWalls() {
		setup(false, 0, 0); when(f.config.fxWeapon()).thenReturn(false); when(f.config.fxGearGlow()).thenReturn(true);
		Model body = mock(Model.class);
		when(body.getVerticesCount()).thenReturn(4); when(body.getFaceCount()).thenReturn(2);
		when(body.getVerticesX()).thenReturn(new float[]{-25, 25, 25, -25});
		when(body.getVerticesY()).thenReturn(new float[]{0, 0, -180, -180});
		when(body.getVerticesZ()).thenReturn(new float[4]);
		when(body.getFaceIndices1()).thenReturn(new int[]{0, 0}); when(body.getFaceIndices2()).thenReturn(new int[]{1, 2});
		when(body.getFaceIndices3()).thenReturn(new int[]{2, 3}); when(f.local.getModel()).thenReturn(body);
		assertTrue(count(frame()) > 20);
		wall(6400, 400); assertEquals(0, count(frame()));
	}

	private BufferedImage frame() {
		BufferedImage image = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics(); overlay.renderFrame(g, 2_000_000_000L, 1); g.dispose();
		clearInvocations(f.client, f.world, f.local, f.config, wall, object);
		return image;
	}
	private static long count(BufferedImage image) {
		return Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth())).filter(p -> (p >>> 24) != 0).count();
	}
}
