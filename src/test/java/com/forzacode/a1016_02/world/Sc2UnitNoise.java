package com.forzacode.a1016_02.world;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * {@link Sc2RealNoise}'s worlds for the unit layer: the same vanilla overworld noise (a preset's generator and random
 * state for any seed and height), built from {@link Mc#registries()} instead of a server's. The mod's data pack adds no
 * noise, so this is the noise the game test server reads. No structure state (the mod's structure sets are data pack
 * content): {@link Sc2RealNoise.World#structures()} is null.
 */
final class Sc2UnitNoise {
	private Sc2UnitNoise() {
	}

	private static boolean tagged;

	/**
	 * The vanilla tags of the built-in registries (blocks, fluids...), read from the game's own data as a server reads
	 * them at start: the heightmaps' and the kit's block checks ask them. Idempotent.
	 */
	static synchronized void tags() {
		Mc.mod();
		if (!tagged) {
			tagged = true;
			// The game's jar (its data/ folder) and the mod's resources as packs: what the server reads at start.
			net.minecraft.server.packs.resources.ResourceManager resources = new net.minecraft.server.packs.resources.MultiPackResourceManager(
					net.minecraft.server.packs.PackType.SERVER_DATA, java.util.List.of(pack("vanilla", "data/minecraft/tags/block/all_signs.json"),
							pack("a1016_02", "data/a1016_02/tags/worldgen/biome/world/s16.json")));
			// The built-in registries are still open here (the mod's registration): their tags are bound as a data
			// registry's are while it loads.
			for (net.minecraft.core.Registry<?> registry : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
				bind(resources, registry);
			}
			// The biomes' tags (the kinds' sitings ask them), on the data registries' biomes the unit layer reads.
			bind(resources, Registries.BIOME, Mc.registries().lookupOrThrow(Registries.BIOME));
			// The items' components (a fill's chests make item stacks), as the server binds them at start.
			for (net.minecraft.core.component.DataComponentInitializers.PendingComponents<?> pending : net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS
					.build(Mc.registries())) {
				pending.apply();
			}
		}
	}

	/** The classpath root holding {@code resource}, as a pack. */
	private static net.minecraft.server.packs.PackResources pack(String id, String resource) {
		java.net.URL url = Sc2UnitNoise.class.getClassLoader().getResource(resource);
		java.nio.file.Path root;
		try {
			java.net.URI uri = url.toURI();
			if (uri.getScheme().equals("jar")) {
				java.nio.file.FileSystem fs;
				try {
					fs = java.nio.file.FileSystems.newFileSystem(uri, java.util.Map.of());
				} catch (java.nio.file.FileSystemAlreadyExistsException e) {
					fs = java.nio.file.FileSystems.getFileSystem(uri);
				}
				root = fs.getPath("/");
			} else {
				root = java.nio.file.Path.of(uri);
				for (int i = resource.split("/").length; i > 0; i--) {
					root = root.getParent();
				}
			}
		} catch (java.io.IOException | java.net.URISyntaxException e) {
			throw new IllegalStateException(e);
		}
		return new net.minecraft.server.packs.PathPackResources(new net.minecraft.server.packs.PackLocationInfo(id, net.minecraft.network.chat.Component.literal(id),
				net.minecraft.server.packs.repository.PackSource.BUILT_IN, java.util.Optional.empty()), root);
	}

	/** Binds a data registry's tags on its holders, as a server does once its data pack is read. */
	private static <T> void bind(net.minecraft.server.packs.resources.ResourceManager resources, ResourceKey<? extends net.minecraft.core.Registry<T>> key,
			HolderLookup.RegistryLookup<T> lookup) {
		java.util.Map<net.minecraft.tags.TagKey<T>, java.util.List<net.minecraft.core.Holder<T>>> tags = net.minecraft.tags.TagLoader.loadTagsForRegistry(resources,
				key, net.minecraft.tags.TagLoader.ElementLookup.fromGetters(key, lookup, lookup));
		java.util.Map<net.minecraft.core.Holder.Reference<T>, java.util.List<net.minecraft.tags.TagKey<T>>> byHolder = new java.util.IdentityHashMap<>();
		lookup.listElements().forEach(h -> byHolder.put(h, new java.util.ArrayList<>()));
		tags.forEach((tag, holders) -> holders.forEach(h -> byHolder.get((net.minecraft.core.Holder.Reference<T>) h).add(tag)));
		bindHolders(byHolder);
	}

	private static <T> void bindHolders(java.util.Map<net.minecraft.core.Holder.Reference<T>, java.util.List<net.minecraft.tags.TagKey<T>>> byHolder) {
		try {
			java.lang.reflect.Method bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
			bind.setAccessible(true);
			for (java.util.Map.Entry<net.minecraft.core.Holder.Reference<T>, java.util.List<net.minecraft.tags.TagKey<T>>> e : byHolder.entrySet()) {
				bind.invoke(e.getKey(), e.getValue());
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static <T> void bind(net.minecraft.server.packs.resources.ResourceManager resources, net.minecraft.core.Registry<T> registry) {
		if (!(registry instanceof net.minecraft.core.MappedRegistry<T> mapped)) {
			return;
		}
		java.util.Map<net.minecraft.tags.TagKey<T>, java.util.List<net.minecraft.core.Holder<T>>> tags = net.minecraft.tags.TagLoader.loadTagsForRegistry(resources,
				mapped.key(), net.minecraft.tags.TagLoader.ElementLookup.fromWritableRegistry(mapped));
		mapped.bindTags(tags);
		// What freezing the registry does for its holders (MappedRegistry.refreshTagsInHolders), the registry left open for
		// the rest of the unit tests.
		java.util.Map<net.minecraft.core.Holder.Reference<T>, java.util.List<net.minecraft.tags.TagKey<T>>> byHolder = new java.util.IdentityHashMap<>();
		mapped.listElements().forEach(h -> byHolder.put(h, new java.util.ArrayList<>()));
		tags.forEach((tag, holders) -> holders.forEach(h -> byHolder.get((net.minecraft.core.Holder.Reference<T>) h).add(tag)));
		bindHolders(byHolder);
	}

	/** A preset by its name in {@link Sc2RealNoise#PRESETS} (normal, amplified, large), after the registries are up. */
	static Sc2RealNoise.World of(String preset, long seed, int minY, int height) {
		Mc.mod();
		return of(preset, Sc2RealNoise.PRESETS.get(preset), seed, minY, height);
	}

	/** The noise of {@code preset} for {@code seed}, as a level from {@code minY} with {@code height} blocks would read it. */
	static Sc2RealNoise.World of(String name, ResourceKey<NoiseGeneratorSettings> preset, long seed, int minY, int height) {
		tags();
		HolderLookup.Provider registries = Mc.registries();
		Holder<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(preset);
		HolderGetter<MultiNoiseBiomeSourceParameterList> lists = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
		MultiNoiseBiomeSource biomes = MultiNoiseBiomeSource.createFromPreset(lists.getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomes, settings);
		HolderGetter<NormalNoise> noises = registries.lookupOrThrow(Registries.NOISE);
		RandomState random = RandomState.create(noises, seed, settings.value());
		LevelHeightAccessor accessor = LevelHeightAccessor.create(minY, height);
		return new Sc2RealNoise.World(name, seed, generator, random, accessor, Terrains.noise(generator, random, accessor), null);
	}

	/** The default overworld's noise and height (-64 to 319). */
	static Sc2RealNoise.World normal(long seed) {
		Mc.mod();
		return of("normal", NoiseGeneratorSettings.OVERWORLD, seed, -64, 384);
	}

	/** The same noise with another height (a data pack's). */
	static Sc2RealNoise.World withHeight(Sc2RealNoise.World world, int minY, int height) {
		Mc.mod();
		return of(world.name(), world.generator().generatorSettings().unwrapKey().orElseThrow(), world.seed(), minY, height);
	}
}
