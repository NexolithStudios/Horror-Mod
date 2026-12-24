package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;

/** Keeps a few people looked up ahead of time, so nobody waits on Mojang */
final class ProfilePool {

  private static final int WANTED = 6;
  private static CompletableFuture<List<FakePerson>> lookup =
    CompletableFuture.completedFuture(List.of());

  /** Tries 10 names every 30 seconds until enough people are ready */
  static void tick(MinecraftServer server) {
    if (server.getTickCount() % 600 != 60 || !lookup.isDone()) return;
    WorldMemory memory = WorldMemory.get(server);
    if (memory.ready.size() >= WANTED) return;

    List<String> names = NameMaker.make(server, 10);
    lookup = CompletableFuture.supplyAsync(
      () -> ProfileFinder.find(server, names),
      Util.ioPool()
    );
    lookup.thenAcceptAsync(people -> {
      memory.ready.addAll(people);
      memory.setDirty();
    }, server);
  }

  /** Someone real if we have one, otherwise a made-up name and a default skin */
  static FakePerson take(MinecraftServer server) {
    List<FakePerson> ready = WorldMemory.get(server).ready;
    if (!ready.isEmpty()) return ready.removeFirst();
    String name = NameMaker.make(server, 1).getFirst();
    return new FakePerson(new GameProfile(UUID.randomUUID(), name));
  }
}
