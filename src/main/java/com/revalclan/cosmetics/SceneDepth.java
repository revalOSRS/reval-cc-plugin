package com.revalclan.cosmetics;

import net.runelite.api.*;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.gameval.VarbitID;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Read-only software depth mask. Does not replace GPU/HD draw callbacks or change scene models. */
final class SceneDepth {
	final Client client;
	final int x, y, width, height;
	final Camera camera;
	final float[] inverse;
	private final Rectangle region;
	private boolean populated;
	private Vertex[] scratch = new Vertex[0];
	private final Vertex[] paint = {new Vertex(0, 0, 0), new Vertex(0, 0, 0), new Vertex(0, 0, 0), new Vertex(0, 0, 0)};

	SceneDepth(Client client, Rectangle region, float[] reusable) {
		this.client = client; x = client.getViewportXOffset(); y = client.getViewportYOffset();
		width = client.getViewportWidth(); height = client.getViewportHeight();
		camera = new Camera(client);
		this.region = region.intersection(new Rectangle(x, y, width, height));
		inverse = reusable != null && reusable.length == width * height ? reusable : new float[width * height];
		Arrays.fill(inverse, 0);
	}

	boolean populated() { return populated; }

	void build(Iterable<CosmeticsManager.Target> targets) {
		Set<WorldView> worlds = Collections.newSetFromMap(new IdentityHashMap<>());
		WorldView top = client.getTopLevelWorldView();
		if (top != null) { worlds.add(top); }
		for (CosmeticsManager.Target target : targets) { if (target.actor.getWorldView() != null) { worlds.add(target.actor.getWorldView()); } }
		for (WorldView world : worlds) { scene(world); }
	}

	private void scene(WorldView world) {
		Scene scene = world.getScene();
		if (scene == null || scene.getTiles() == null) { return; }
		Tile[][][] tiles = scene.getTiles();
		Set<TileObject> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		boolean hideRoofs = client.getVarbitValue(VarbitID.OPTION_HIDE_ROOFTOPS) != 0;
		int maxPlane = hideRoofs ? world.getPlane() : tiles.length - 1;
		Set<Integer> removedRoofs = roofGroups(world, scene);
		for (int p = Math.max(0, scene.getMinLevel()); p <= Math.min(maxPlane, tiles.length - 1); p++) {
			for (int tx = 0; tx < tiles[p].length; tx++) {
				for (int ty = 0; ty < tiles[p][tx].length; ty++) {
					Tile tile = tiles[p][tx][ty];
					if (tile == null || p > world.getPlane() && removedRoofs.contains(tileRoof(world, scene, p, tx, ty))) { continue; }
					tile(world, tile, p, tx, ty, visited);
					if (tile.getBridge() != null) { tile(world, tile.getBridge(), Math.max(0, p - 1), tx, ty, visited); }
				}
			}
		}
		if (world.players() != null) { for (Player actor : world.players()) { actor(actor); } }
		if (world.npcs() != null) { for (NPC actor : world.npcs()) { actor(actor); } }
	}

	private Set<Integer> roofGroups(WorldView world, Scene scene) {
		Set<Integer> groups = new java.util.HashSet<>();
		int mode = scene.getRoofRemovalMode();
		if (mode == 0) { return groups; }
		Player local = client.getLocalPlayer();
		if (local != null && local.getWorldView() == world && local.getLocalLocation() != null) {
			LocalPoint pos = local.getLocalLocation();
			if ((mode & Constants.ROOF_FLAG_POSITION) != 0) { groups.add(roof(scene, world.getPlane(), pos.getSceneX(), pos.getSceneY())); }
			if ((mode & Constants.ROOF_FLAG_BETWEEN) != 0 && world.getId() == WorldView.TOPLEVEL) {
				int sx = client.getCameraX() >> 7, sy = client.getCameraY() >> 7;
				int dx = pos.getSceneX() - sx, dy = pos.getSceneY() - sy, steps = Math.max(Math.abs(dx), Math.abs(dy));
				for (int i = 0; i <= steps; i++) {
					groups.add(roof(scene, world.getPlane(), sx + (int) Math.round(dx * i / (double) Math.max(1, steps)), sy + (int) Math.round(dy * i / (double) Math.max(1, steps))));
				}
			}
		}
		Tile hovered = world.getSelectedSceneTile();
		if ((mode & Constants.ROOF_FLAG_HOVERED) != 0 && hovered != null && hovered.getSceneLocation() != null) {
			groups.add(roof(scene, world.getPlane(), hovered.getSceneLocation().getX(), hovered.getSceneLocation().getY()));
		}
		LocalPoint destination = client.getLocalDestinationLocation();
		if ((mode & Constants.ROOF_FLAG_DESTINATION) != 0 && destination != null && destination.getWorldView() == world.getId()) {
			groups.add(roof(scene, world.getPlane(), destination.getSceneX(), destination.getSceneY()));
		}
		groups.remove(0); groups.remove(-1);
		return groups;
	}

	private int roof(Scene scene, int p, int tx, int ty) {
		int[][][] roofs = scene.getRoofs();
		if (roofs == null || p < 0 || p >= roofs.length) { return -1; }
		if (scene.getWorldViewId() == WorldView.TOPLEVEL && roofs[p].length == Constants.EXTENDED_SCENE_SIZE) {
			int offset = (Constants.EXTENDED_SCENE_SIZE - Constants.SCENE_SIZE) / 2; tx += offset; ty += offset;
		}
		if (tx < 0 || tx >= roofs[p].length || ty < 0 || ty >= roofs[p][tx].length) { return -1; }
		return roofs[p][tx][ty];
	}

	private int tileRoof(WorldView world, Scene scene, int plane, int tx, int ty) {
		byte[][][] settings = world.getTileSettings();
		int level = plane;
		if (settings != null && settings.length > 1 && tx < settings[1].length && ty < settings[1][tx].length) {
			if ((settings[1][tx][ty] & Constants.TILE_FLAG_BRIDGE) != 0) { level++; }
			if (level < settings.length && (settings[level][tx][ty] & Constants.TILE_FLAG_VIS_BELOW) != 0) { return -1; }
		}
		// A roof group is stored on the plane below the geometry it controls.
		return roof(scene, level - 1, tx, ty);
	}

	private void tile(WorldView world, Tile tile, int plane, int tx, int ty, Set<TileObject> visited) {
		WallObject wall = tile.getWallObject();
		if (wall != null && visited.add(wall)) {
			model(world, wall.getRenderable1(), 0, wall.getX(), wall.getY(), wall.getZ());
			model(world, wall.getRenderable2(), 0, wall.getX(), wall.getY(), wall.getZ());
		}
		DecorativeObject decor = tile.getDecorativeObject();
		if (decor != null && visited.add(decor)) {
			model(world, decor.getRenderable(), 0, decor.getX() + decor.getXOffset(), decor.getY() + decor.getYOffset(), decor.getZ());
			model(world, decor.getRenderable2(), 0, decor.getX() + decor.getXOffset2(), decor.getY() + decor.getYOffset2(), decor.getZ());
		}
		GroundObject ground = tile.getGroundObject();
		if (ground != null && visited.add(ground)) { model(world, ground.getRenderable(), 0, ground.getX(), ground.getY(), ground.getZ()); }
		GameObject[] objects = tile.getGameObjects();
		if (objects != null) {
			for (GameObject object : objects) {
				if (object != null && visited.add(object)) { model(world, object.getRenderable(), object.getModelOrientation(), object.getX(), object.getY(), object.getZ()); }
			}
		}
		SceneTileModel mesh = tile.getSceneTileModel();
		if (mesh != null) {
			int[] vx = mesh.getVertexX(), vy = mesh.getVertexY(), vz = mesh.getVertexZ();
			Vertex[] vertices = vertices(vx.length);
			for (int i = 0; i < vx.length; i++) { camera.vertex(world, vx[i], vz[i], vy[i], vertices[i]); }
			for (int f = 0; f < mesh.getFaceX().length; f++) {
				if (mesh.getTriangleColorA()[f] != 12345678) { triangle(vertices[mesh.getFaceX()[f]], vertices[mesh.getFaceY()[f]], vertices[mesh.getFaceZ()[f]]); }
			}
		} else if (tile.getSceneTilePaint() != null && tile.getSceneTilePaint().getNeColor() != 12345678) {
			int[][][] heights = world.getTileHeights();
			if (heights == null || plane >= heights.length || tx + 1 >= heights[plane].length || ty + 1 >= heights[plane][tx].length) { return; }
			Vertex a = camera.vertex(world, tx * 128, ty * 128, heights[plane][tx][ty], paint[0]);
			Vertex b = camera.vertex(world, (tx + 1) * 128, ty * 128, heights[plane][tx + 1][ty], paint[1]);
			Vertex c = camera.vertex(world, (tx + 1) * 128, (ty + 1) * 128, heights[plane][tx + 1][ty + 1], paint[2]);
			Vertex d = camera.vertex(world, tx * 128, (ty + 1) * 128, heights[plane][tx][ty + 1], paint[3]);
			triangle(a, b, c); triangle(a, c, d);
		}
	}

	void actor(Actor actor) {
		if (actor == null || actor.getLocalLocation() == null || actor.getWorldLocation() == null) { return; }
		EffectAnchor anchor = new EffectAnchor(client, actor);
		model(actor.getWorldView(), actor, actor.getCurrentOrientation(), anchor.location.getX(), anchor.location.getY(), anchor.ground);
	}

	private void model(WorldView world, Renderable renderable, int orientation, int px, int py, int pz) {
		if (renderable == null) { return; }
		Model model = renderable instanceof Model ? (Model) renderable : renderable.getModel();
		if (model == null || model.getVerticesCount() == 0) { return; }
		double angle = orientation * Math.PI / 1024, sin = Math.sin(angle), cos = Math.cos(angle);
		float[] mx = model.getVerticesX(), my = model.getVerticesY(), mz = model.getVerticesZ();
		Vertex[] vertices = vertices(model.getVerticesCount());
		for (int i = 0; i < model.getVerticesCount(); i++) { camera.vertex(world, px + mx[i] * cos + mz[i] * sin, py + mz[i] * cos - mx[i] * sin, pz + my[i], vertices[i]); }
		int[] a = model.getFaceIndices1(), b = model.getFaceIndices2(), c = model.getFaceIndices3(), colors = model.getFaceColors3();
		byte[] alpha = model.getFaceTransparencies();
		for (int f = 0; f < model.getFaceCount(); f++) {
			if (colors != null && colors[f] == -2 || alpha != null && (alpha[f] & 255) >= 128) { continue; }
			triangle(vertices[a[f]], vertices[b[f]], vertices[c[f]]);
		}
	}

	private Vertex[] vertices(int count) {
		if (scratch.length < count) {
			int old = scratch.length; scratch = Arrays.copyOf(scratch, Math.max(count, old * 2));
			for (int i = old; i < scratch.length; i++) { scratch[i] = new Vertex(0, 0, 0); }
		}
		return scratch;
	}

	private void triangle(Vertex a, Vertex b, Vertex c) {
		if (a == null || b == null || c == null) { return; }
		if (a.z >= 50 && b.z >= 50 && c.z >= 50) { raster(a, b, c); return; }
		if (a.z < 50 && b.z < 50 && c.z < 50) { return; }
		// Clip at the near plane; skipping a crossing triangle would open a hole beside the camera.
		Vertex[] input = {a, b, c}, output = new Vertex[4]; int count = 0;
		Vertex previous = c;
		for (Vertex current : input) {
			if ((current.z >= 50) != (previous.z >= 50)) { output[count++] = previous.mix(current, (50 - previous.z) / (current.z - previous.z)); }
			if (current.z >= 50) { output[count++] = current; }
			previous = current;
		}
		for (int i = 2; i < count; i++) { raster(output[0], output[i - 1], output[i]); }
	}

	private void raster(Vertex a, Vertex b, Vertex c) {
		double ax = camera.screenX(a), ay = camera.screenY(a), bx = camera.screenX(b), by = camera.screenY(b), cx = camera.screenX(c), cy = camera.screenY(c);
		double determinant = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy);
		if (determinant >= -.0001) { return; } // Same front-face winding as the scene renderer.
		int minX = Math.max(region.x, (int) Math.floor(Math.min(ax, Math.min(bx, cx))));
		int maxX = Math.min(region.x + region.width - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
		int minY = Math.max(region.y, (int) Math.floor(Math.min(ay, Math.min(by, cy))));
		int maxY = Math.min(region.y + region.height - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
		if (minX > maxX || minY > maxY) { return; }
		double za = 1 / a.z, zb = 1 / b.z, zc = 1 / c.z;
		for (int sy = minY; sy <= maxY; sy++) {
			int index = (sy - y) * width + minX - x;
			for (int sx = minX; sx <= maxX; sx++, index++) {
				double wa = ((by - cy) * (sx + .5 - cx) + (cx - bx) * (sy + .5 - cy)) / determinant;
				double wb = ((cy - ay) * (sx + .5 - cx) + (ax - cx) * (sy + .5 - cy)) / determinant;
				if (wa >= -.00001 && wb >= -.00001 && wa + wb <= 1.00001) {
					float depth = (float) (wa * za + wb * zb + (1 - wa - wb) * zc);
					if (depth > inverse[index]) { inverse[index] = depth; populated = true; }
				}
			}
		}
	}

	boolean hidden(int sx, int sy, double depth) {
		if (sx < x || sy < y || sx >= x + width || sy >= y + height || depth <= 0) { return false; }
		// Small local-unit bias avoids self-occlusion and floor z-fighting at attachment surfaces.
		return inverse[(sy - y) * width + sx - x] > depth + depth * depth * 3;
	}

	static final class Vertex {
		double x, y, z;
		Vertex(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
		Vertex mix(Vertex other, double t) { return new Vertex(x + (other.x - x) * t, y + (other.y - y) * t, z + (other.z - z) * t); }
	}

	static final class Camera {
		private final Client client;
		private final float[] projected = new float[3];
		private final double x, y, z, sinYaw, cosYaw, sinPitch, cosPitch, scale, midX, midY;
		Camera(Client client) {
			this.client = client; boolean gpu = client.isGpu();
			x = gpu ? client.getCameraFpX() : client.getCameraX(); y = gpu ? client.getCameraFpY() : client.getCameraY(); z = gpu ? client.getCameraFpZ() : client.getCameraZ();
			double yaw = gpu ? client.getCameraFpYaw() : client.getCameraYaw() * Math.PI / 8192;
			double pitch = gpu ? client.getCameraFpPitch() : client.getCameraPitch() * Math.PI / 8192;
			sinYaw = Math.sin(yaw); cosYaw = Math.cos(yaw); sinPitch = Math.sin(pitch); cosPitch = Math.cos(pitch);
			scale = client.getScale(); midX = client.getViewportXOffset() + client.getViewportWidth() / 2.0; midY = client.getViewportYOffset() + client.getViewportHeight() / 2.0;
		}
		Vertex vertex(WorldView world, double px, double py, double pz, Vertex result) {
			if (world != null && world.getId() != WorldView.TOPLEVEL) {
				Projection projection = world.getCanvasProjection(); if (projection == null) { result.z = -1; return result; }
				projection.project((float) px, (float) pz, (float) py, projected);
				result.x = projected[0]; result.y = projected[1]; result.z = projected[2]; return result;
			}
			double dx = px - x, dy = py - y, dz = pz - z;
			double horizontal = dx * cosYaw + dy * sinYaw, forward = dy * cosYaw - dx * sinYaw;
			result.x = horizontal; result.y = dz * cosPitch - forward * sinPitch; result.z = forward * cosPitch + dz * sinPitch;
			return result;
		}
		double inverse(GearPoint point) {
			double depth;
			if (point.world == WorldView.TOPLEVEL) {
				depth = ((point.y - y) * cosYaw - (point.x - x) * sinYaw) * cosPitch + (point.z - z) * sinPitch;
			} else {
				WorldView world = client.getWorldView(point.world);
				if (world == null || world.getCanvasProjection() == null) { return 0; }
				world.getCanvasProjection().project((float) point.x, (float) point.z, (float) point.y, projected); depth = projected[2];
			}
			return depth < 50 ? 0 : 1 / depth;
		}
		double screenX(Vertex v) { return midX + v.x * scale / v.z; }
		double screenY(Vertex v) { return midY + v.y * scale / v.z; }
	}
}
