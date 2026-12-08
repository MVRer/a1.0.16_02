package com.forzacode.a1016_02.gametest.mixin;

import java.util.Collection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import it.unimi.dsi.fastutil.objects.Object2LongMap;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestSequence;

/** Test runs only: a test's scheduled callbacks (its sequences and run-at-tick lambdas). */
@Mixin(GameTestInfo.class)
public interface GameTestInfoAccessor {
	@Accessor("sequences")
	Collection<GameTestSequence> a1016_02$sequences();

	@Accessor("runAtTickTimeMap")
	Object2LongMap<Runnable> a1016_02$runAtTickTimeMap();
}
