package com.nexolith.leftthegame.fake;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nexolith.leftthegame.LeftTheGame;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;

/** Makes up usernames people would really pick */
final class NameMaker {

  private static final ResourceLocation WORDS = LeftTheGame.id(
    "fakes/names.json"
  );

  static List<String> make(MinecraftServer server, int count) {
    RandomSource random = server.overworld().getRandom();
    try (Reader file = server.getResourceManager().openAsReader(WORDS)) {
      JsonObject words = GsonHelper.parse(file);
      JsonArray first = GsonHelper.getAsJsonArray(words, "first");
      JsonArray second = GsonHelper.getAsJsonArray(words, "second");
      return Stream.generate(() ->
        name(random, pick(random, first), pick(random, second))
      )
        .distinct()
        .limit(count)
        .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String name(RandomSource random, String a, String b) {
    return switch (random.nextInt(5)) {
      case 0 -> a + b;
      case 1 -> a + b + random.nextInt(100);
      case 2 -> b + random.nextInt(1000);
      case 3 -> (a + "_" + b).toLowerCase(Locale.ROOT);
      default -> a.toLowerCase(Locale.ROOT) + random.nextInt(100);
    };
  }

  private static String pick(RandomSource random, JsonArray words) {
    return words.get(random.nextInt(words.size())).getAsString();
  }
}
