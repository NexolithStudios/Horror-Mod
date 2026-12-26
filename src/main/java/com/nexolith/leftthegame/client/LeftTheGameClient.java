package com.nexolith.leftthegame.client;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.client.held.Glow;
import com.nexolith.leftthegame.client.held.Held;
import com.nexolith.leftthegame.client.held.Swing;
import com.nexolith.leftthegame.client.look.Creatures;
import com.nexolith.leftthegame.client.look.Light;
import com.nexolith.leftthegame.client.look.Looks;
import com.nexolith.leftthegame.client.look.Mood;
import com.nexolith.leftthegame.client.look.Shaders;
import com.nexolith.leftthegame.client.look.Sky;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** The half of the mod that dedicated servers never load */
@Mod(value = LeftTheGame.MOD_ID, dist = Dist.CLIENT)
public final class LeftTheGameClient {

  public LeftTheGameClient(IEventBus modBus, ModContainer container) {
    container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
    container.registerExtensionPoint(
      IConfigScreenFactory.class,
      ConfigurationScreen::new
    );
    modBus.addListener(Shaders::register);
    modBus.addListener(Looks::register);
    modBus.addListener(Light::onTextures);
    NeoForge.EVENT_BUS.addListener(Glow::onTick);
    NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, Glow::onChunk);
    NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, Glow::onChunk);
    NeoForge.EVENT_BUS.addListener(Swing::onTick);
    NeoForge.EVENT_BUS.addListener(Held::onHand);
    NeoForge.EVENT_BUS.addListener(Mood::onTick);
    // Before any other mod, so what they add to the sky ends up on top of ours
    NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Sky::onStage);
    // After all other mods, even if one of them already made its own fog
    NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, Sky::onFog);
    NeoForge.EVENT_BUS.addListener(Sky::onFogColor);
    // After the sky, because that's where a frame starts
    NeoForge.EVENT_BUS.addListener(Light::onTick);
    NeoForge.EVENT_BUS.addListener(Light::onStage);
    // Before what other mods add
    NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Creatures::onDrawn);
  }
}
