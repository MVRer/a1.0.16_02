package com.forzacode.a1016_02.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.dig.DigConfig;
import com.forzacode.a1016_02.director.DirectorConfig;
import com.forzacode.a1016_02.director.PacingMemory;
import com.forzacode.a1016_02.entity.EntityConfig;
import com.forzacode.a1016_02.entity.EntityData;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/**
 * VERIFY-3 (v1.3): v1.2's config and saves load in v1.3.
 *
 * <p>The config fixtures are written by the release jars themselves (every section's defaults as
 * {@code ModConfig.section} writes them, read and upgraded): {@code review/a1016_02_v12.json} by v1.2's jar
 * ({@code dist/a1016_02-1.2.0-preview.2-26.3.jar}, b6873af) and {@code review/a1016_02_v13_preview1.json} by the v1.3
 * preview ({@code dist/a1016_02-1.3.0-preview.1-26.3.jar}, INT-2). The save fixtures are v1.2's verifier's (a real
 * v1.0 dev world), and v1.2's shape is v1.3's output without the keys only v1.3 writes.
 */
public class VerifyV13Tests {
	/** Keys only v1.3 writes in a world's files (PacingMemory's rechecks, EntityData's screenshot). */
	private static final Set<String> V13_KEYS = Set.of("rechecks", "recheckFires", "screenshotDay", "screenshotBy");

	record Part(String name, Class<?> type, Supplier<?> fresh, int version) {
	}

	static final List<Part> VERSIONED = List.of(new Part("director", DirectorConfig.class, DirectorConfig::new, 3),
			new Part("atmosphere", AtmosphereConfig.class, AtmosphereConfig::new, 2), new Part("dig", DigConfig.class, DigConfig::new, 2),
			new Part("entity", EntityConfig.class, EntityConfig::new, 5));

	static JsonObject file(String name) throws IOException {
		Path path = FabricLoader.getInstance().getModContainer("a1016_02_gametest").orElseThrow().findPath("review/" + name).orElseThrow();
		return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
	}

	/** A section as the game reads it from this file's {@code sections}, as JSON. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	static JsonObject read(JsonObject sections, Part part) {
		Object section = ModConfig.readSection(sections, part.name(), (Class) part.type(), (Supplier) part.fresh());
		return JsonParser.parseString(new Gson().toJson(section)).getAsJsonObject();
	}

	static CompoundTag fixture(String name) {
		Path path = FabricLoader.getInstance().getModContainer("a1016_02_gametest").orElseThrow().findPath("review/v10world/" + name + ".dat").orElseThrow();
		try {
			return NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** {@code tag} without any v1.3-only key, at any depth: what v1.2 would have written for the same data. */
	static Tag v12(Tag tag) {
		if (tag instanceof CompoundTag compound) {
			CompoundTag out = new CompoundTag();
			for (String key : compound.keySet()) {
				if (!V13_KEYS.contains(key)) {
					out.put(key, v12(compound.get(key)));
				}
			}
			return out;
		}
		if (tag instanceof ListTag list) {
			ListTag out = new ListTag();
			for (Tag element : list) {
				out.add(v12(element));
			}
			return out;
		}
		return tag.copy();
	}

	/** FIX-GLIMPSE's dig step 1 to 2: these keys, still at v1.2's (and v1.3's) defaults in the files, step to the new ones. */
	static final Set<String> DIG_STEPPED = Set.of("ladderVolumeFar", "ladderVolumeNear", "ladderGlimpseVolumeMax", "blindStepVolume",
			"blindTorchOtherLightRadius");

	static boolean numberEquals(JsonElement a, JsonElement b) {
		if (a == null || b == null) {
			return a == b;
		}
		if (a.isJsonPrimitive() && b.isJsonPrimitive() && a.getAsJsonPrimitive().isNumber() && b.getAsJsonPrimitive().isNumber()) {
			return a.getAsDouble() == b.getAsDouble();
		}
		return a.equals(b);
	}

	/** Sets rechecks 7 and recheckFires 2 in every compound that has a {@code rechecks} key. */
	static void putRechecks(Tag tag, boolean[] put) {
		if (tag instanceof CompoundTag compound) {
			if (compound.contains("rechecks")) {
				compound.putInt("rechecks", 7);
				compound.putInt("recheckFires", 2);
				put[0] = true;
			}
			for (String key : compound.keySet()) {
				putRechecks(compound.get(key), put);
			}
		} else if (tag instanceof ListTag list) {
			for (Tag element : list) {
				putRechecks(element, put);
			}
		}
	}
}
