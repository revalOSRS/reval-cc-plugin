package com.revalclan.cosmetics;

import net.runelite.api.Client;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Finds a worn mesh inside the posed player by its triangle topology, independently
 * of lighting, dyes and vertex numbering. Only reads models; never changes client caches.
 * Unknown or changed models fail closed. Manual attachment is an explicit alternative.
 */
final class GearAttachments {
	private static final Map<Integer, int[]> MODELS = readCatalog();
	private final Map<Integer, Template> templates = new LinkedHashMap<Integer, Template>(32, .75f, true) {
		@Override protected boolean removeEldestEntry(Map.Entry<Integer, Template> entry) { return size() > 64; }
	};

	Frame locate(Client client, EffectAnchor anchor, Model posed, int item, int gender, boolean cape, Binding binding, long now) {
		int[] ids = MODELS.get(item);
		if (ids == null || posed == null || posed.getVerticesCount() == 0) { return null; }
		int id = ids[gender == 1 ? 1 : 0];
		if (id < 0) { return null; }
		Template template = templates.get(id);
		if (template == null) {
			ModelData data = client.loadModelData(id);
			if (data == null || data.getFaceCount() < 4 || data.getFaceCount() > 8192 || data.getVerticesCount() > 4096) { return null; }
			template = new Template(data);
			templates.put(id, template);
		}
		if (binding.template != template) { binding.clear(); binding.template = template; }
		if (!template.valid(posed, binding.offset, binding.mapping)) {
			binding.mapping = null;
			if (binding.scanned && now - binding.lastScan < 500_000_000L && binding.faceCount == posed.getFaceCount()) { return null; }
			binding.scanned = true; binding.lastScan = now; binding.faceCount = posed.getFaceCount();
			binding.offset = template.find(posed);
			if (binding.offset < 0) { return null; }
			binding.mapping = template.match(posed, binding.offset);
		}
		int[][] groups = cape ? template.hem : template.edge;
		GearPoint[] points = new GearPoint[groups.length];
		for (int i = 0; i < groups.length; i++) { points[i] = point(anchor, posed, binding.mapping, groups[i]); }
		GearPoint orb = point(anchor, posed, binding.mapping,
			WeaponStyle.shadow(item) && template.sun.length > 0 ? template.sun : groups[groups.length - 1]);
		return new Frame(points, orb, true);
	}

	static GearPoint point(EffectAnchor anchor, Model model, int[] mapping, int[] group) {
		double x = 0, y = 0, z = 0;
		for (int original : group) {
			int v = mapping[original];
			x += model.getVerticesX()[v]; y += model.getVerticesY()[v]; z += model.getVerticesZ()[v];
		}
		return anchor.model(x / group.length, y / group.length, z / group.length);
	}

	static final class Frame {
		final GearPoint[] points;
		final GearPoint orb;
		final boolean mesh;
		Frame(GearPoint[] points, GearPoint orb, boolean mesh) { this.points = points; this.orb = orb; this.mesh = mesh; }
	}

	static final class Binding {
		Template template;
		int offset = -1, faceCount;
		int[] mapping;
		long lastScan;
		boolean scanned;
		void clear() { template = null; mapping = null; offset = -1; scanned = false; }
	}

	static final class Template {
		final int[][] faces;
		final float[] x, y, z;
		final int[][] hem, edge;
		final int[] sun;

		Template(ModelData data) {
			faces = new int[][]{Arrays.copyOf(data.getFaceIndices1(), data.getFaceCount()),
				Arrays.copyOf(data.getFaceIndices2(), data.getFaceCount()), Arrays.copyOf(data.getFaceIndices3(), data.getFaceCount())};
			x = Arrays.copyOf(data.getVerticesX(), data.getVerticesCount());
			y = Arrays.copyOf(data.getVerticesY(), data.getVerticesCount());
			z = Arrays.copyOf(data.getVerticesZ(), data.getVerticesCount());
			boolean[] used = new boolean[x.length], orb = new boolean[x.length];
			for (int f = 0; f < faces[0].length; f++) {
				for (int[] indices : faces) {
					used[indices[f]] = true;
					// The separate orange sphere on both male and female Shadow meshes.
					if (data.getFaceColors() != null && (data.getFaceColors()[f] & 65535) == 6082) { orb[indices[f]] = true; }
				}
			}
			sun = java.util.stream.IntStream.range(0, x.length).filter(i -> orb[i]).toArray();
			hem = select(used, true);
			edge = select(used, false);
		}

		private int[][] select(boolean[] used, boolean cape) {
			float min = Float.MAX_VALUE, max = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
			for (int v = 0; v < x.length; v++) { if (used[v]) { bottom = Math.max(bottom, y[v]); } }
			for (int v = 0; v < x.length; v++) {
				if (!used[v] || cape && y[v] < bottom - 25) { continue; }
				float axis = cape ? x[v] : z[v]; min = Math.min(min, axis); max = Math.max(max, axis);
			}
			// Weapons are modelled pointing toward negative Z, with the grip near Z=0.
			// Stop at the guard instead of tracing the staff's butt or sword pommel.
			if (!cape) { max = Math.min(max, -16); }
			int[][] result = new int[7][];
			for (int i = 0; i < result.length; i++) {
				double goal = cape ? min + (max - min) * i / 6 : max + (min - max) * i / 6;
				double best = Double.MAX_VALUE; int selected = 0;
				for (int v = 0; v < x.length; v++) {
					if (!used[v]) { continue; }
					double score = Math.abs((cape ? x[v] : z[v]) - goal) * 5 + (bottom - y[v]) * (cape ? 2 : .35);
					if (score < best) { best = score; selected = v; }
				}
				result[i] = new int[]{selected};
			}
			return result;
		}

		int find(Model model) {
			// Reuse scratch arrays across candidate offsets: no per-face search allocations.
			int[] mapping = new int[x.length], seen = new int[x.length];
			int[] reverse = new int[model.getVerticesCount()], reverseSeen = new int[model.getVerticesCount()];
			int[][] target = {model.getFaceIndices1(), model.getFaceIndices2(), model.getFaceIndices3()};
			for (int offset = 0; offset <= model.getFaceCount() - faces[0].length; offset++) {
				if (matches(target, offset, mapping, seen, reverse, reverseSeen, offset + 1)) { return offset; }
			}
			return -1;
		}

		int[] match(Model model, int offset) {
			int[] mapping = new int[x.length]; Arrays.fill(mapping, -1);
			int[][] target = {model.getFaceIndices1(), model.getFaceIndices2(), model.getFaceIndices3()};
			return matches(target, offset, mapping, new int[x.length], new int[model.getVerticesCount()],
				new int[model.getVerticesCount()], 1) ? mapping : null;
		}

		private boolean matches(int[][] target, int offset, int[] mapping, int[] seen, int[] reverse, int[] reverseSeen, int stamp) {
			for (int f = 0; f < faces[0].length; f++) {
				for (int corner = 0; corner < 3; corner++) {
					int a = faces[corner][f], b = target[corner][f + offset];
					if (b < 0 || b >= reverse.length || seen[a] == stamp && mapping[a] != b) { return false; }
					int previous = reverse[b];
					// Model assembly may weld duplicate coordinates from the raw mesh.
					if (reverseSeen[b] == stamp && (x[a] != x[previous] || y[a] != y[previous] || z[a] != z[previous])) { return false; }
					mapping[a] = b; reverse[b] = a; seen[a] = stamp; reverseSeen[b] = stamp;
				}
			}
			return true;
		}

		boolean valid(Model model, int offset, int[] mapping) {
			if (mapping == null || offset < 0 || offset + faces[0].length > model.getFaceCount()) { return false; }
			int[][] target = {model.getFaceIndices1(), model.getFaceIndices2(), model.getFaceIndices3()};
			for (int f = 0; f < faces[0].length; f++) {
				for (int c = 0; c < 3; c++) {
					int mapped = mapping[faces[c][f]];
					if (mapped < 0 || mapped >= model.getVerticesCount() || mapped != target[c][f + offset]) { return false; }
				}
			}
			return true;
		}
	}

	private static Map<Integer, int[]> readCatalog() {
		Map<Integer, int[]> result = new HashMap<>();
		try (InputStream input = GearAttachments.class.getResourceAsStream("worn-models.csv")) {
			if (input == null) { return result; }
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (line.startsWith("#") || line.isEmpty()) { continue; }
					String[] fields = line.split(",");
					result.put(Integer.parseInt(fields[0]), new int[]{Integer.parseInt(fields[1]), Integer.parseInt(fields[2])});
				}
			}
		} catch (IOException | NumberFormatException ex) { return new HashMap<>(); }
		return result;
	}
}
