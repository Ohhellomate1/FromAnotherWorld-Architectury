package com.adeptclaws.thething.client.burstout;

import com.adeptclaws.thething.TheThing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads a Blockbench (Bedrock / AzureLib) {@code .geo.json} file into a plain Minecraft model, so growth
 * models can be made and edited in Blockbench and simply dropped into the mod.
 *
 * <p>Supported: bones with parents, pivots and rotations; box-UV cubes with inflate, mirror and their
 * own rotation. Per-face UV is read as box UV from the north face's corner.
 */
public final class GeoModelLoader {
	public record Loaded(ModelPart root, List<String> boneNames) {
	}

	private GeoModelLoader() {
	}

	public static @Nullable Loaded load(ResourceManager resources, Identifier id) {
		Optional<Resource> resource = resources.getResource(id);
		if (resource.isEmpty()) {
			TheThing.LOGGER.warn("Missing growth model {}", id);
			return null;
		}
		try (Reader reader = resource.get().openAsReader()) {
			return parse(JsonParser.parseReader(reader).getAsJsonObject());
		} catch (Exception e) {
			TheThing.LOGGER.error("Couldn't read growth model {}", id, e);
			return null;
		}
	}

	private static float[] vec(JsonObject obj, String key) {
		if (!obj.has(key)) {
			return new float[3];
		}
		JsonArray a = obj.getAsJsonArray(key);
		return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
	}

	private static float rad(float degrees) {
		return (float) Math.toRadians(degrees);
	}

	static Loaded parse(JsonObject json) {
		JsonObject geometry = json.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
		JsonObject description = geometry.getAsJsonObject("description");
		int texWidth = description.has("texture_width") ? description.get("texture_width").getAsInt() : 64;
		int texHeight = description.has("texture_height") ? description.get("texture_height").getAsInt() : 64;

		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		Map<String, float[]> pivots = new HashMap<>();
		List<String> names = new ArrayList<>();

		for (JsonElement element : geometry.getAsJsonArray("bones")) {
			JsonObject bone = element.getAsJsonObject();
			String name = bone.get("name").getAsString();
			String parentName = bone.has("parent") ? bone.get("parent").getAsString() : null;
			PartDefinition parent = parentName != null && parts.containsKey(parentName) ? parts.get(parentName) : mesh.getRoot();
			float[] parentPivot = parentName != null && pivots.containsKey(parentName) ? pivots.get(parentName) : new float[3];
			float[] pivot = vec(bone, "pivot");
			float[] rot = vec(bone, "rotation");

			// Bedrock has y pointing up; Minecraft's own models have it pointing down.
			CubeListBuilder cubes = CubeListBuilder.create();
			List<JsonObject> rotatedCubes = new ArrayList<>();
			if (bone.has("cubes")) {
				for (JsonElement c : bone.getAsJsonArray("cubes")) {
					JsonObject cube = c.getAsJsonObject();
					if (cube.has("rotation")) {
						rotatedCubes.add(cube);
					} else {
						addCube(cubes, cube, pivot);
					}
				}
			}
			PartDefinition part = parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(
					pivot[0] - parentPivot[0], -(pivot[1] - parentPivot[1]), pivot[2] - parentPivot[2],
					rad(rot[0]), rad(rot[1]), rad(rot[2])));
			// A cube with its own rotation becomes a tiny bone of its own.
			for (int i = 0; i < rotatedCubes.size(); i++) {
				JsonObject cube = rotatedCubes.get(i);
				float[] cubePivot = cube.has("pivot") ? vec(cube, "pivot") : pivot;
				float[] cubeRot = vec(cube, "rotation");
				CubeListBuilder single = CubeListBuilder.create();
				addCube(single, cube, cubePivot);
				part.addOrReplaceChild(name + "_cube" + i, single, PartPose.offsetAndRotation(
						cubePivot[0] - pivot[0], -(cubePivot[1] - pivot[1]), cubePivot[2] - pivot[2],
						rad(cubeRot[0]), rad(cubeRot[1]), rad(cubeRot[2])));
			}
			parts.put(name, part);
			pivots.put(name, pivot);
			names.add(name);
		}
		ModelPart root = LayerDefinition.create(mesh, texWidth, texHeight).bakeRoot();
		return new Loaded(root, names);
	}

	private static void addCube(CubeListBuilder builder, JsonObject cube, float[] pivot) {
		float[] origin = vec(cube, "origin");
		float[] size = vec(cube, "size");
		float inflate = cube.has("inflate") ? cube.get("inflate").getAsFloat() : 0;
		int u = 0, v = 0;
		JsonElement uv = cube.get("uv");
		if (uv != null && uv.isJsonArray()) {
			u = uv.getAsJsonArray().get(0).getAsInt();
			v = uv.getAsJsonArray().get(1).getAsInt();
		} else if (uv != null && uv.isJsonObject() && uv.getAsJsonObject().has("north")) {
			JsonArray north = uv.getAsJsonObject().getAsJsonObject("north").getAsJsonArray("uv");
			u = north.get(0).getAsInt() - (int) size[2];
			v = north.get(1).getAsInt() - (int) size[2];
		}
		boolean mirror = cube.has("mirror") && cube.get("mirror").getAsBoolean();
		builder.texOffs(Math.max(0, u), Math.max(0, v)).mirror(mirror).addBox(
				origin[0] - pivot[0], -(origin[1] + size[1]) + pivot[1], origin[2] - pivot[2],
				size[0], size[1], size[2], new CubeDeformation(inflate));
	}
}
