package com.adeptclaws.thething.client.burstout;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * A growth's model, animated in code from the names of its bones so any Blockbench model that follows
 * the naming rules moves without hand-made animations:
 * <ul>
 * <li>{@code seg...}: a chain that writhes like a tentacle (seg1 at the base, seg2 next, ...)</li>
 * <li>{@code jaw_upper...} / {@code jaw_lower...}: open and close; {@code jaw_left/right...} open sideways</li>
 * <li>{@code flap...}: petals that peel open</li>
 * <li>{@code leg_upper...} / {@code leg_lower...}: step in time with walking</li>
 * <li>{@code arm...}: sways, and strikes when attacking; {@code talon...}: clench</li>
 * <li>{@code lump...}: pulse</li>
 * </ul>
 */
public class GrowthModel extends Model<GrowthRenderState> {
	private final List<ModelPart> segments = new ArrayList<>();
	private final List<ModelPart> jawsUp = new ArrayList<>(), jawsDown = new ArrayList<>(), jawsLeft = new ArrayList<>(), jawsRight = new ArrayList<>();
	private final List<ModelPart> flaps = new ArrayList<>(), legUpper = new ArrayList<>(), legLower = new ArrayList<>();
	private final List<ModelPart> arms = new ArrayList<>(), talons = new ArrayList<>(), lumps = new ArrayList<>();

	public GrowthModel(GeoModelLoader.Loaded loaded) {
		super(loaded.root(), RenderTypes::entityCutout);
		Function<String, ModelPart> lookup = loaded.root().createPartLookup();
		List<String> segNames = new ArrayList<>();
		for (String name : loaded.boneNames()) {
			String n = name.toLowerCase(Locale.ROOT);
			ModelPart part = lookup.apply(name);
			if (part == null) {
				continue;
			}
			if (n.startsWith("seg")) {
				segNames.add(name);
			} else if (n.startsWith("jaw_upper")) {
				jawsUp.add(part);
			} else if (n.startsWith("jaw_lower")) {
				jawsDown.add(part);
			} else if (n.startsWith("jaw_left")) {
				jawsLeft.add(part);
			} else if (n.startsWith("jaw_right")) {
				jawsRight.add(part);
			} else if (n.startsWith("flap")) {
				flaps.add(part);
			} else if (n.startsWith("leg_upper")) {
				legUpper.add(part);
			} else if (n.startsWith("leg_lower")) {
				legLower.add(part);
			} else if (n.startsWith("arm")) {
				arms.add(part);
			} else if (n.startsWith("talon")) {
				talons.add(part);
			} else if (n.startsWith("lump")) {
				lumps.add(part);
			}
		}
		segNames.sort(Comparator.comparingInt(GrowthModel::number));
		for (String name : segNames) {
			segments.add(lookup.apply(name));
		}
	}

	private static int number(String name) {
		String digits = name.replaceAll("\\D", "");
		return digits.isEmpty() ? 0 : Integer.parseInt(digits);
	}

	@Override
	public void setupAnim(GrowthRenderState s) {
		resetPose();
		float t = s.age;
		float phase = (s.growth.seed() & 0xFFFF) / 65536F * (float) Math.PI * 2;
		float f = s.frantic ? 2.2F : 1.0F;

		for (int i = 0; i < segments.size(); i++) {
			ModelPart seg = segments.get(i);
			float reach = 0.6F + 0.4F * i / Math.max(1, segments.size() - 1);
			seg.xRot += (float) Math.sin(t * 0.12F * f + phase + i * 0.7F) * 0.2F * f * reach;
			seg.zRot += (float) Math.cos(t * 0.09F * f + phase * 1.3F + i * 0.6F) * 0.16F * f * reach;
		}

		float open = s.frantic
				? 0.45F + 0.4F * Math.abs((float) Math.sin(t * 0.35F + phase))
				: 0.12F + 0.15F * Math.abs((float) Math.sin(t * 0.07F + phase));
		// Mouths gape as they push out of the body.
		open = open * s.progress + (1 - s.progress) * 0.9F;
		for (ModelPart p : jawsUp) {
			p.xRot -= open;
		}
		for (ModelPart p : jawsDown) {
			p.xRot += open;
		}
		for (ModelPart p : jawsLeft) {
			p.zRot += open;
		}
		for (ModelPart p : jawsRight) {
			p.zRot -= open;
		}
		for (ModelPart p : flaps) {
			p.xRot += open * 0.8F;
		}

		float step = s.walkPosition * 0.6662F;
		float walk = Math.min(1, s.walkSpeed);
		for (int i = 0; i < legUpper.size(); i++) {
			legUpper.get(i).xRot += (float) Math.sin(step + phase + i * Math.PI) * 0.7F * walk + (float) Math.sin(t * 0.1F + phase) * 0.05F;
		}
		for (int i = 0; i < legLower.size(); i++) {
			legLower.get(i).xRot += Math.max(0, (float) Math.cos(step + phase + i * Math.PI)) * 0.6F * walk;
		}

		for (ModelPart p : arms) {
			p.xRot += (float) Math.sin(t * 0.1F + phase) * 0.12F;
			if (s.frantic) {
				p.xRot += (float) Math.sin(t * 0.45F + phase) * 0.55F;
			}
		}
		for (ModelPart p : talons) {
			p.xRot += 0.25F + 0.25F * (float) Math.sin(t * (s.frantic ? 0.5F : 0.15F) + phase);
		}
		for (int i = 0; i < lumps.size(); i++) {
			float pulse = 1 + 0.09F * (float) Math.sin(t * 0.15F + phase + i * 1.7F);
			ModelPart p = lumps.get(i);
			p.xScale *= pulse;
			p.yScale *= pulse;
			p.zScale *= pulse;
		}
	}
}
