package com.forzacode.a1016_02.testing;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;

/**
 * Minecraft for unit tests (layer 2, docs/DEV_WORKFLOW.md "Test layers"): the built-in registries (blocks, items, entity
 * types...) and the vanilla data registries (biomes, dimension types...), with no server and no world. Paid once per test
 * JVM (a few seconds). A test that only needs the mod's own logic doesn't call this at all.
 */
public final class Mc {
	private static HolderLookup.Provider lookup;

	private Mc() {
	}

	/** Bootstraps the built-in registries (Blocks.STONE, Items..., BlockState codecs). Idempotent. */
	public static synchronized void boot() {
		if (lookup == null) {
			SharedConstants.tryDetectVersion();
			Bootstrap.bootStrap();
			lookup = VanillaRegistries.createWorldLookup();
		}
	}

	/** Every vanilla registry, built-in and data-driven, as a server would have them before any datapack. */
	public static HolderLookup.Provider registries() {
		boot();
		return lookup;
	}

	/** NBT ops with the registries: what level.registryAccess().createSerializationContext(NbtOps.INSTANCE) gives. */
	public static RegistryOps<Tag> nbtOps() {
		return registries().createSerializationContext(NbtOps.INSTANCE);
	}
}
