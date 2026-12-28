package com.nexolith.leftthegame.client.look;

import com.nexolith.leftthegame.LeftTheGame;
import net.neoforged.fml.ModList;

/** Other mods that change how the world looks. Most people don't have them, so we go by names */
final class Others {

  private static final boolean IRIS = ModList.get().isLoaded("iris");
  /** Draws land where the normal world ends */
  private static final boolean HORIZONS = ModList.get().isLoaded(
    "distanthorizons"
  );
  private static final String API = "com.seibel.distanthorizons.api.";
  private static final String GRAPHICS = "config.client.IDhApiGraphicsConfig";

  private static boolean hidden;

  /** Whoever picked a shader pack wants to see that one */
  static boolean packInUse() {
    if (!IRIS) return false;
    try {
      Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
      Object iris = api.getMethod("getInstance").invoke(null);
      return (boolean) api.getMethod("isShaderPackInUse").invoke(iris);
    } catch (ReflectiveOperationException e) {
      return false;
    }
  }

  /** Distant Horizons has its own square clouds, and they would hang in front of ours */
  static void hideClouds(boolean hide) {
    if (!HORIZONS || hide == hidden) return;
    try {
      Object at = graphics();
      // Still loading
      if (at == null) return;
      at = ask(at, GRAPHICS, "genericRendering");
      String last = "config.client.IDhApiGenericRenderingConfig";
      at = ask(at, last, "cloudRenderingEnabled");
      Class<?> value = part("config.IDhApiConfigValue");
      if (hide) value.getMethod("setValue", Object.class).invoke(at, false);
      else value.getMethod("clearValue").invoke(at);
    } catch (ReflectiveOperationException e) {
      LeftTheGame.LOGGER.warn("Distant Horizons keeps its clouds", e);
    }
    hidden = hide;
  }

  /** The texture that knows where Distant Horizons drew land, or 0 if it doesn't draw any */
  static int land() {
    if (!HORIZONS) return 0;
    try {
      Object graphics = graphics(),
        proxy = delayed("renderProxy");
      if (graphics == null || proxy == null) return 0;
      Object on = ask(graphics, GRAPHICS, "renderingEnabled");
      on = ask(on, "config.IDhApiConfigValue", "getValue");
      if (!Boolean.TRUE.equals(on)) return 0;
      String type = "render.IDhApiRenderProxy";
      Object answer = ask(proxy, type, "getDhDepthTextureId");
      Object id = answer.getClass().getField("payload").get(answer);
      return id instanceof Integer depth && depth > 0 ? depth : 0;
    } catch (ReflectiveOperationException e) {
      return 0;
    }
  }

  private static Object graphics() throws ReflectiveOperationException {
    Object configs = delayed("configs");
    if (configs == null) return null;
    return ask(configs, "config.IDhApiConfig", "graphics");
  }

  /** These stay empty until it has loaded */
  private static Object delayed(
    String name
  ) throws ReflectiveOperationException {
    return Class.forName(API + "DhApi$Delayed")
      .getField(name)
      .get(null);
  }

  private static Object ask(
    Object from,
    String type,
    String name
  ) throws ReflectiveOperationException {
    return part(type).getMethod(name).invoke(from);
  }

  private static Class<?> part(String type) throws ClassNotFoundException {
    return Class.forName(API + "interfaces." + type);
  }
}
