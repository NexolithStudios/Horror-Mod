package com.nexolith.leftthegame.client.look;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.nexolith.leftthegame.LeftTheGame;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** The files in assets/leftthegame/looks. F3+T loads them again, so you can try things out */
public final class Looks extends SimpleJsonResourceReloadListener {

  private static final Gson GSON = new Gson();

  private static Map<String, Map<String, float[]>> all = Map.of();

  private Looks() {
    super(GSON, "looks");
  }

  public static void register(RegisterClientReloadListenersEvent event) {
    event.registerReloadListener(new Looks());
  }

  @Override
  protected void apply(
    Map<ResourceLocation, JsonElement> files,
    ResourceManager resources,
    ProfilerFiller profiler
  ) {
    Map<String, Map<String, float[]>> read = new HashMap<>();
    files.forEach((id, json) -> {
      if (!id.getNamespace().equals(LeftTheGame.MOD_ID)) return;
      Map<String, float[]> look = new HashMap<>();
      json
        .getAsJsonObject()
        .asMap()
        .forEach((name, value) -> look.put(name, numbers(value)));
      read.put(id.getPath(), look);
    });
    // Every look starts out as the base and changes what it wants
    Map<String, float[]> base = read.getOrDefault("base", Map.of());
    read.values().forEach(look -> base.forEach(look::putIfAbsent));
    all = read;
  }

  private static float[] numbers(JsonElement value) {
    return value.isJsonArray()
      ? GSON.fromJson(value, float[].class)
      : new float[] { value.getAsFloat() };
  }

  static boolean ready() {
    return all.containsKey("base");
  }

  static Map<String, float[]> get(String name) {
    return all.getOrDefault(name, all.get("base"));
  }

  static Map<String, float[]> mix(
    Map<String, float[]> from,
    Map<String, float[]> to,
    float part
  ) {
    if (part <= 0) return from;
    if (part >= 1) return to;
    Map<String, float[]> mixed = new HashMap<>();
    from.forEach((name, a) -> {
      float[] b = to.getOrDefault(name, a);
      float[] c = new float[a.length];
      for (int i = 0; i < c.length; i++) c[i] = Mth.lerp(part, a[i], b[i]);
      mixed.put(name, c);
    });
    return mixed;
  }
}
