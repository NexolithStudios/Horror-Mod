package com.nexolith.leftthegame.client;

import com.nexolith.leftthegame.Config;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.client.held.Glow;
import com.nexolith.leftthegame.client.held.Held;
import com.nexolith.leftthegame.client.held.Swing;
import com.nexolith.leftthegame.client.look.Mist;
import com.nexolith.leftthegame.client.look.Shaders;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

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
    NeoForge.EVENT_BUS.addListener(Glow::onTick);
    NeoForge.EVENT_BUS.addListener(Glow::onChunk);
    NeoForge.EVENT_BUS.addListener(Swing::onTick);
    NeoForge.EVENT_BUS.addListener(Held::onHand);
    NeoForge.EVENT_BUS.addListener(Mist::onTick);
    NeoForge.EVENT_BUS.addListener(Mist::onWorld);
    NeoForge.EVENT_BUS.addListener(Mist::onHud);
  }
}
