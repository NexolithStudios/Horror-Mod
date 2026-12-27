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
  private static CompletableFuture<?> lookup =
    CompletableFuture.completedFuture(null);

  /** Tries 10 names every 30 seconds until enough people are ready */
  static void tick(MinecraftServer server) {
    if (server.getTickCount() % 600 != 60 || !lookup.isDone()) return;
    WorldMemory memory = WorldMemory.get(server);
    if (memory.ready.size() >= WANTED) return;

    List<String> names = NameMaker.make(server, 10);
    lookup = CompletableFuture.supplyAsync(
      () -> ProfileFinder.find(server, names),
      Util.ioPool()
    ).thenAcceptAsync(people -> {
      memory.ready.addAll(people);
      memory.setDirty();
    }, server);
  }

  /** Someone real if we have one, or a made-up name with a default skin */
  static FakePerson take(MinecraftServer server) {
    WorldMemory memory = WorldMemory.get(server);
    memory.ready.removeIf(person -> taken(server, person.name()));
    if (!memory.ready.isEmpty()) return memory.ready.removeFirst();
    String name = NameMaker.make(server, 20)
      .stream()
      .filter(made -> !taken(server, made))
      .findFirst()
      .orElseThrow();
    return new FakePerson(new GameProfile(UUID.randomUUID(), name));
  }

  /** Two people with one name would only confuse everybody */
  private static boolean taken(MinecraftServer server, String name) {
    for (FakePerson person : WorldMemory.get(server).people) {
      if (person.name().equalsIgnoreCase(name)) return true;
    }
    return FakePeople.taken(server, name);
  }
}
