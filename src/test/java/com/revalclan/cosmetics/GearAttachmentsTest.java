package com.revalclan.cosmetics;

import net.runelite.api.Model;
import net.runelite.api.ModelData;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class GearAttachmentsTest {
	static ModelData cape() {
		// A small original cloth fixture, including a duplicate vertex that model assembly welds.
		return data(new float[]{-20, 0, 20, -28, 0, 28, -20},
			new float[]{-150, -150, -150, -30, -30, -30, -150}, new float[]{8, 8, 8, 25, 25, 25, 8},
			new int[]{0, 1, 1, 2, 6}, new int[]{3, 3, 4, 4, 1}, new int[]{1, 4, 2, 5, 2});
	}

	static ModelData data(float[] x, float[] y, float[] z, int[] a, int[] b, int[] c) {
		ModelData raw = mock(ModelData.class);
		when(raw.getVerticesCount()).thenReturn(x.length); when(raw.getFaceCount()).thenReturn(a.length);
		when(raw.getVerticesX()).thenReturn(x); when(raw.getVerticesY()).thenReturn(y); when(raw.getVerticesZ()).thenReturn(z);
		when(raw.getFaceIndices1()).thenReturn(a); when(raw.getFaceIndices2()).thenReturn(b); when(raw.getFaceIndices3()).thenReturn(c);
		when(raw.getFaceColors()).thenReturn(new short[a.length]);
		return raw;
	}

	static Model posed(ModelData raw, int prefix, boolean weld) {
		Model model = mock(Model.class);
		int count = raw.getVerticesCount(), faces = raw.getFaceCount();
		float[] x = new float[count + 3], y = new float[count + 3], z = new float[count + 3];
		for (int i = 0; i < count; i++) {
			// Deform the mesh: attachment lookup must not compare live coordinates to bind-pose coordinates.
			x[i + 3] = raw.getVerticesX()[i] + 5; y[i + 3] = raw.getVerticesY()[i] - 12; z[i + 3] = raw.getVerticesZ()[i] + i * 2;
		}
		int[][] indices = new int[3][prefix + faces];
		int[][] source = {raw.getFaceIndices1(), raw.getFaceIndices2(), raw.getFaceIndices3()};
		for (int c = 0; c < 3; c++) {
			for (int f = 0; f < prefix; f++) { indices[c][f] = c; }
			for (int f = 0; f < faces; f++) {
				int v = source[c][f]; indices[c][f + prefix] = (weld && v == 6 ? 0 : v) + 3;
			}
		}
		when(model.getVerticesCount()).thenReturn(x.length); when(model.getFaceCount()).thenReturn(prefix + faces);
		when(model.getVerticesX()).thenReturn(x); when(model.getVerticesY()).thenReturn(y); when(model.getVerticesZ()).thenReturn(z);
		when(model.getFaceIndices1()).thenReturn(indices[0]); when(model.getFaceIndices2()).thenReturn(indices[1]); when(model.getFaceIndices3()).thenReturn(indices[2]);
		return model;
	}

	@Test public void findsWeldedEquipmentInsideAnAnimatedPlayerAndFollowsItsHem() {
		CosmeticsFixture f = new CosmeticsFixture();
		ModelData raw = cape(); Model model = posed(raw, 17, true);
		when(f.client.loadModelData(323)).thenReturn(raw);
		GearAttachments attachments = new GearAttachments(); GearAttachments.Binding binding = new GearAttachments.Binding();
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		GearAttachments.Frame frame = attachments.locate(f.client, a, model, 1007, 0, true, binding, 1_000_000_000L);
		assertNotNull(frame); assertEquals(17, binding.offset);
		assertEquals("Merged duplicate maps to the same vertex", binding.mapping[0], binding.mapping[6]);
		assertEquals(a.model(-23, -42, 31).x, frame.points[0].x, .001);
		assertEquals(-42, frame.points[0].z, .001);
		model.getVerticesY()[6] -= 21;
		GearAttachments.Frame moved = attachments.locate(f.client, a, model, 1007, 0, true, binding, 1_020_000_000L);
		assertEquals(frame.points[0].z - 21, moved.points[0].z, .001);
		assertEquals("Old snapshot is immutable", -42, frame.points[0].z, .001);
	}

	@Test public void rejectsUnrelatedOrReplacedModelsInsteadOfAttachingToBody() {
		CosmeticsFixture f = new CosmeticsFixture(); ModelData raw = cape(); Model model = posed(raw, 4, true);
		when(f.client.loadModelData(323)).thenReturn(raw);
		GearAttachments attachments = new GearAttachments(); GearAttachments.Binding binding = new GearAttachments.Binding();
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		assertNotNull(attachments.locate(f.client, a, model, 1007, 0, true, binding, 1_000_000_000L));
		model.getFaceIndices1()[6] = 0;
		assertNull(attachments.locate(f.client, a, model, 1007, 0, true, binding, 1_020_000_000L));
		assertNull(attachments.locate(f.client, a, model, 999999, 0, true, binding, 2_000_000_000L));
	}

	@Test public void femaleEquipmentUsesItsOwnMeshAndMissingAssetsCanRetry() {
		CosmeticsFixture f = new CosmeticsFixture(); ModelData raw = cape(); Model model = posed(raw, 0, false);
		GearAttachments attachments = new GearAttachments(); GearAttachments.Binding binding = new GearAttachments.Binding();
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		assertNull(attachments.locate(f.client, a, model, 1007, 1, true, binding, 1_000_000_000L));
		when(f.client.loadModelData(481)).thenReturn(raw);
		assertNotNull(attachments.locate(f.client, a, model, 1007, 1, true, binding, 1_020_000_000L));
		verify(f.client, never()).loadModelData(323);
	}

	@Test public void shadowSphereUsesItsOwnVerticesInsteadOfStaffTipOrPlayerHeight() {
		CosmeticsFixture f = new CosmeticsFixture(); ModelData raw = cape();
		short[] colors = raw.getFaceColors(); colors[0] = 6082;
		Model model = posed(raw, 9, true); when(f.client.loadModelData(45281)).thenReturn(raw);
		EffectAnchor a = new EffectAnchor(f.client, f.local);
		GearAttachments.Frame frame = new GearAttachments().locate(f.client, a, model, 27275, 0, false, new GearAttachments.Binding(), 1_000_000_000L);
		assertNotNull(frame);
		GearPoint expected = a.model((-15 - 23 + 5) / 3.0, (-162 - 42 - 162) / 3.0, (8 + 31 + 10) / 3.0);
		assertEquals(expected.x, frame.orb.x, .001); assertEquals(expected.y, frame.orb.y, .001); assertEquals(expected.z, frame.orb.z, .001);
		assertEquals(WeaponStyle.SUN_ORB, WeaponStyle.AUTOMATIC.resolve(27275));
		assertEquals(WeaponStyle.BLOOD_DRIP, WeaponStyle.AUTOMATIC.resolve(30955));
		assertEquals(WeaponStyle.EDGE_GLINT, WeaponStyle.AUTOMATIC.resolve(4587));
	}

	@Test public void modelCoordinatesRotateAroundActorFeetWithoutRadiusOrHeightScaling() {
		CosmeticsFixture f = new CosmeticsFixture();
		for (int orientation : new int[]{0, 512, 1024, 1536}) {
			when(f.local.getCurrentOrientation()).thenReturn(orientation);
			GearPoint p = new EffectAnchor(f.client, f.local).model(-30, -185, -142);
			double angle = orientation * Math.PI / 1024;
			assertEquals(6528 - 30 * Math.cos(angle) - 142 * Math.sin(angle), p.x, .001);
			assertEquals(6528 - 142 * Math.cos(angle) + 30 * Math.sin(angle), p.y, .001);
			assertEquals(-185, p.z, .001);
		}
	}
	@Test public void coarseHemVerticesProduceEvenlySpacedAttachmentSamples() {
		GearPoint left = new GearPoint(0, 0, 0, 0), middle = new GearPoint(24, 0, 0, 0), right = new GearPoint(48, 0, 0, 0);
		GearPoint[] hem = GearRenderer.resampleHem(new GearPoint[]{left, left, middle, middle, middle, right, right});
		assertEquals(0, hem[0].x, .001); assertEquals(48, hem[16].x, .001);
		for (int i = 1; i < hem.length; i++) { assertEquals(3, hem[i - 1].distance(hem[i]), .001); }
		for (GearPoint point : GearRenderer.resampleHem(new GearPoint[]{left, left, left})) {
			assertEquals(0, point.x, .001); assertFalse(Double.isNaN(point.z));
		}
	}

}
