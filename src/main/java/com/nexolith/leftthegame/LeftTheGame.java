package com.nexolith.leftthegame;

import com.mojang.logging.LogUtils;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.memory.Built;
import com.nexolith.leftthegame.memory.Yours;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(LeftTheGame.MOD_ID)
public final class LeftTheGame {

  public static final String MOD_ID = "leftthegame";
  public static final Logger LOGGER = LogUtils.getLogger();

  public LeftTheGame(IEventBus modBus) {
    modBus.addListener(Look::register);
    Built.MARKS.register(modBus);
    NeoForge.EVENT_BUS.addListener(DebugCommand::register);
    NeoForge.EVENT_BUS.addListener(Look::onStart);
    NeoForge.EVENT_BUS.addListener(Look::onTick);
    NeoForge.EVENT_BUS.addListener(FakePeople::onTick);
    NeoForge.EVENT_BUS.addListener(FakePeople::onLogin);
    NeoForge.EVENT_BUS.addListener(FakePeople::onStart);
    NeoForge.EVENT_BUS.addListener(FakePeople::onStop);
    NeoForge.EVENT_BUS.addListener(Built::onPlace);
    NeoForge.EVENT_BUS.addListener(Built::onLoad);
    NeoForge.EVENT_BUS.addListener(Built::onTrample);
    NeoForge.EVENT_BUS.addListener(Yours::onDig);
    NeoForge.EVENT_BUS.addListener(Yours::onBlast);
    NeoForge.EVENT_BUS.addListener(Yours::onSpill);
    NeoForge.EVENT_BUS.addListener(Yours::onBreak);
    NeoForge.EVENT_BUS.addListener(Yours::onDeath);
    NeoForge.EVENT_BUS.addListener(Yours::onPickup);
  }

  public static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
  }
}
