package com.nexolith.horror;

import com.nexolith.horror.client.ClientScares;
import com.nexolith.horror.director.HorrorDirector;
import com.nexolith.horror.director.PlayerHorrorData;
import com.nexolith.horror.network.ScarePayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(HorrorMod.MOD_ID)
public class HorrorMod {

  public static final String MOD_ID = "somethingiswrong";

  public HorrorMod(IEventBus modBus, ModContainer mod) {
    mod.registerConfig(ModConfig.Type.COMMON, HorrorConfig.COMMON_SPEC);
    PlayerHorrorData.ATTACHMENTS.register(modBus);
    modBus.addListener(HorrorMod::registerPayloads);
    NeoForge.EVENT_BUS.addListener(HorrorDirector::onPlayerTick);
    NeoForge.EVENT_BUS.addListener(HorrorCommand::register);
  }

  private static void registerPayloads(RegisterPayloadHandlersEvent event) {
    event
      .registrar("1")
      .playToClient(ScarePayload.TYPE, ScarePayload.CODEC, (payload, context) ->
        ClientScares.play(payload)
      );
  }

  public static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
  }
}
