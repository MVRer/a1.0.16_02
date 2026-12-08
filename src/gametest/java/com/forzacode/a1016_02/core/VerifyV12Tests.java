package com.forzacode.a1016_02.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;

/**
 * VERIFY (v1.2): old worlds load. The fixtures are a real v1.0 dev world's {@code data/a1016_02} files (user Dev,
 * written by the v1.0 jar). Each loads through v1.2's own codecs (what {@code DataStorage} does with them); then the
 * same data in v1.1's shape (v1.2's output without the keys only v1.2 writes, which v1.1 never knew) loads and keeps
 * every value, with v1.2's new parts at their "never" defaults.
 */
public class VerifyV12Tests {
	/** Keys only v1.2 writes in these six files (none of them existed in v1.1's code). */
	private static final Set<String> V12_KEYS = Set.of("fogSpell", "rulesVersion", "unfitLooks", "parkedUntil", "firstHourFires", "ladder", "dugUnder",
			"fogWeather", "lastGlimpseDay", "glimpses");

	static CompoundTag fixture(String name) {
		Path path = FabricLoader.getInstance().getModContainer("a1016_02_gametest").orElseThrow().findPath("review/v10world/" + name + ".dat").orElseThrow();
		try {
			return NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getCompoundOrEmpty("data");
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** {@code tag} without any v1.2-only key, at any depth: what v1.1 would have written for the same data. */
	static Tag v11(Tag tag) {
		if (tag instanceof CompoundTag compound) {
			CompoundTag out = new CompoundTag();
			for (String key : compound.keySet()) {
				if (!V12_KEYS.contains(key)) {
					out.put(key, v11(compound.get(key)));
				}
			}
			return out;
		}
		if (tag instanceof ListTag list) {
			ListTag out = new ListTag();
			for (Tag element : list) {
				out.add(v11(element));
			}
			return out;
		}
		return tag.copy();
	}

	static List<Long> sorted(long[] values) {
		return java.util.Arrays.stream(values).sorted().boxed().toList();
	}

	/** Loads {@code saved} (v1.1's shape) and checks it writes back the same v1.1 values. */
	static <T> T roundTripV11(RegistryOps<Tag> ops, Codec<T> codec, Tag v11Shape, String what, List<String> wrong) {
		T loaded = codec.parse(ops, v11Shape).getOrThrow(message -> new IllegalStateException(what + ": " + message));
		Tag again = v11(codec.encodeStart(ops, loaded).getOrThrow());
		if (!again.equals(v11Shape)) {
			wrong.add(what + " lost or changed a value: " + v11Shape + " -> " + again);
		}
		return loaded;
	}

}
