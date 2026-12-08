package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifySc2SideTests} (no world needed). */
class VerifySc2SideTestsUnit {
	@Test
	void noClassOutsideTheClientPackagesNamesAClientClass() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		// The rule catches what it should (and not a comment).
		assertTrue(VerifySc2SideTests.clientNamed("import net.minecraft.client.Minecraft;\nclass A {}").equals(List.of("net.minecraft.client.")), "an import");
		assertTrue(VerifySc2SideTests.clientNamed("class A { Object m = net.minecraft.client.Minecraft.getInstance(); }").size() == 1, "a name written out");
		assertTrue(VerifySc2SideTests.clientNamed("/** {@link net.minecraft.client.Minecraft} */ class A { String s = \"//\"; } // net.minecraft.client.X").isEmpty(),
				"a comment counted");
		assertTrue(VerifySc2SideTests.clientNamed("import com.forzacode.a1016_02.entity.client.sc2.s27.S27Client;\nclass A {}").equals(List.of(VerifySc2SideTests.MOD_CLIENT_NAME)),
				"the mod's own client class");
		assertTrue(VerifySc2SideTests.clientNamed("import com.mojang.renderpearl.X;\nclass A {}").equals(List.of("com.mojang.renderpearl.")), "a client package of 26.3");
		assertTrue(VerifySc2SideTests.clientNamed("import com.forzacode.a1016_02.entity.sc2.s27.Sc27;\nclass A {}").isEmpty(), "a common class of the mod");
		assertTrue(VerifySc2SideTests.isClientPackage("com/forzacode/a1016_02/entity/client/sc2/EntitySc2Client.java")
				&& VerifySc2SideTests.isClientPackage("com/forzacode/a1016_02/atmosphere/mixin/client/FogRendererMixin.java")
				&& !VerifySc2SideTests.isClientPackage("com/forzacode/a1016_02/atmosphere/mob/MobTamperImpl.java")
				&& !VerifySc2SideTests.isClientPackage("com/forzacode/a1016_02/debug/gallery/clientish/Shot.java"), "the client packages");

		List<String> found = new ArrayList<>();
		int files = 0;
		try (Stream<Path> walk = Files.walk(sources)) {
			for (Path file : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String rel = VerifySc2SideTests.rel(sources, file);
				files++;
				if (VerifySc2SideTests.isClientPackage(rel)) {
					continue;
				}
				for (String name : VerifySc2SideTests.clientNamed(Files.readString(file))) {
					found.add(rel + " names " + name);
				}
			}
		}
		assertTrue(files > 300, "only " + files + " source files under " + sources);
		assertTrue(found.isEmpty(), found.size() + " classes outside the client packages name a client class (a dedicated server would crash): " + found);
	}

	@Test
	void everyClientMixinAndEntrypointIsOnTheClientSide() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		Path resources = sources.getParent().resolve("resources");
		List<String> wrong = new ArrayList<>();
		int configs = 0;
		try (Stream<Path> walk = Files.list(resources)) {
			for (Path json : walk.filter(p -> p.getFileName().toString().endsWith(".mixins.json")).sorted().toList()) {
				configs++;
				JsonObject config = JsonParser.parseString(Files.readString(json)).getAsJsonObject();
				String pkg = config.get("package").getAsString();
				Set<String> client = VerifySc2SideTests.names(config, "client");
				Set<String> common = VerifySc2SideTests.names(config, "mixins");
				common.addAll(VerifySc2SideTests.names(config, "server"));
				for (String mixin : common) {
					if (VerifySc2SideTests.isClientPackage((pkg + "." + mixin).replace('.', '/') + ".java")) {
						wrong.add(json.getFileName() + ": " + mixin + " is in a client package but not on the client side");
					}
				}
				for (String mixin : client) {
					if (!VerifySc2SideTests.isClientPackage((pkg + "." + mixin).replace('.', '/') + ".java")) {
						wrong.add(json.getFileName() + ": client mixin " + mixin + " is not in a client package");
					}
				}
			}
		}
		assertTrue(configs >= 10, "only " + configs + " mixin configs in " + resources);

		JsonObject mod = JsonParser.parseString(Files.readString(resources.resolve("fabric.mod.json"))).getAsJsonObject();
		JsonObject entrypoints = mod.getAsJsonObject("entrypoints");
		for (String entry : VerifySc2SideTests.names(entrypoints, "client")) {
			if (!VerifySc2SideTests.isClientPackage(entry.replace('.', '/') + ".java")) {
				wrong.add("fabric.mod.json: client entrypoint " + entry + " is not in a client package");
			}
		}
		for (String entry : VerifySc2SideTests.names(entrypoints, "main")) {
			if (VerifySc2SideTests.isClientPackage(entry.replace('.', '/') + ".java")) {
				wrong.add("fabric.mod.json: main entrypoint " + entry + " is in a client package");
			}
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " wrong: " + wrong);
	}

	/**
	 * R12-43: a mixin that serves only the dev gallery never applies in a release (entity's config plugin), so a release
	 * client neither carries it nor breaks on it; every other mixin applies as listed.
	 */
	@Test
	void theGallerysOwnMixinsApplyOnlyInDevelopment() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		JsonObject config = JsonParser.parseString(Files.readString(sources.getParent().resolve("resources/a1016_02.entity.mixins.json"))).getAsJsonObject();
		String plugin = com.forzacode.a1016_02.entity.EntityMixinPlugin.class.getName();
		assertTrue(config.has("plugin") && config.get("plugin").getAsString().equals(plugin), "no plugin: " + config.get("plugin"));
		Set<String> listed = VerifySc2SideTests.names(config, "client");
		listed.addAll(VerifySc2SideTests.names(config, "mixins"));
		for (String devOnly : com.forzacode.a1016_02.entity.EntityMixinPlugin.DEV_ONLY) {
			assertTrue(listed.stream().anyMatch(m -> m.endsWith(devOnly)), "not listed: " + devOnly);
		}
		for (String mixin : listed) {
			String name = config.get("package").getAsString() + "." + mixin;
			boolean devOnly = mixin.contains("StandIn");
			assertTrue(com.forzacode.a1016_02.entity.EntityMixinPlugin.applies(name, false) == !devOnly, name + " in a release");
			assertTrue(com.forzacode.a1016_02.entity.EntityMixinPlugin.applies(name, true), name + " in development");
		}
	}

	@Test
	void onlyTheHuntsCallHunt() throws IOException {
		Path sources = VerifyScSpoilerTests.sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found");
		assertTrue(VerifySc2SideTests.huntCalls("x.hunt(mob, p, 20); y.hunter(1); hunted(); /* tamper.hunt(a) */").size() == 1, "the rule's own check");
		List<String> found = new ArrayList<>();
		int declared = 0;
		try (Stream<Path> walk = Files.walk(sources)) {
			for (Path file : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
				String rel = VerifySc2SideTests.rel(sources, file);
				List<Integer> lines = VerifySc2SideTests.huntCalls(Files.readString(file));
				if (VerifySc2SideTests.HUNT_DECLARED.contains(rel)) {
					declared += lines.size();
				} else if (!rel.startsWith(VerifySc2SideTests.HUNT_CALLERS)) {
					lines.forEach(line -> found.add(rel + ":" + line));
				}
			}
		}
		assertTrue(declared >= 2, "MobTamper.hunt was not found where it is declared (" + declared + ")");
		assertTrue(found.isEmpty(), "hunt is called outside accident.sc2 (D-096): " + found);
	}
}
