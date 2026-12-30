package com.nexolith.leftthegame;

import com.mojang.logging.LogUtils;
import com.nexolith.leftthegame.entity.ModEntities;
import com.nexolith.leftthegame.entity.Visits;
import com.nexolith.leftthegame.fake.Chat;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.fake.Reactions;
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
    NeoForge.EVENT_BUS.addListener(DebugCommand::register);
    NeoForge.EVENT_BUS.addListener(Look::onStart);
    NeoForge.EVENT_BUS.addListener(Look::onTick);
    NeoForge.EVENT_BUS.addListener(FakePeople::onTick);
    NeoForge.EVENT_BUS.addListener(FakePeople::onLogin);
    NeoForge.EVENT_BUS.register(Reactions.class);
    NeoForge.EVENT_BUS.register(Chat.class);
    ModEntities.ALL.register(modBus);
    modBus.addListener(ModEntities::attributes);
    NeoForge.EVENT_BUS.addListener(Visits::onTick);
    NeoForge.EVENT_BUS.addListener(Visits::onSleep);
  }

  public static ResourceLocation id(String path) {
    return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
  }
}
