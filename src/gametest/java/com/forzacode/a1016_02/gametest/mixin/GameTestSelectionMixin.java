package com.forzacode.a1016_02.gametest.mixin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.GameTestServer;

/**
 * Test runs only (the game test mod, never the mod's jar): a test selection may list several globs separated by commas,
 * and selects every test any of them matches, each once. Vanilla takes one glob per server; with a list, one server can
 * run a shard of the suite (build.gradle, "shards").
 */
@Mixin(GameTestServer.class)
abstract class GameTestSelectionMixin {
	@Inject(method = "getTestsForSelection", at = @At("HEAD"), cancellable = true)
	private static void a1016_02$severalGlobs(RegistryAccess registries, String selection,
			CallbackInfoReturnable<Stream<Holder.Reference<GameTestInstance>>> cir) {
		if (selection.indexOf(',') < 0) {
			return;
		}
		Map<Object, Holder.Reference<GameTestInstance>> union = new LinkedHashMap<>();
		for (String glob : selection.split(",")) {
			if (!glob.isBlank()) {
				GameTestServer.getTestsForSelection(registries, glob.trim()).forEach(t -> union.putIfAbsent(t.key(), t));
			}
		}
		cir.setReturnValue(union.values().stream());
	}
}
