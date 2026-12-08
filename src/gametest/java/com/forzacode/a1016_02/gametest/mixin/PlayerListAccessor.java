package com.forzacode.a1016_02.gametest.mixin;

import java.util.Map;
import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;

/** Test runs only: the player list's per-UUID advancements and stats, which a ServerPlayer's constructor fills. */
@Mixin(PlayerList.class)
public interface PlayerListAccessor {
	@Accessor("advancements")
	Map<UUID, PlayerAdvancements> a1016_02$advancements();

	@Accessor("stats")
	Map<UUID, ServerStatsCounter> a1016_02$stats();
}
