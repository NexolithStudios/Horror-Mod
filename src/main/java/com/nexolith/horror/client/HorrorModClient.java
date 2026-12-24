package com.nexolith.horror.client;

import com.nexolith.horror.HorrorConfig;
import com.nexolith.horror.HorrorMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = HorrorMod.MOD_ID, dist = Dist.CLIENT)
public class HorrorModClient {

  public HorrorModClient(ModContainer mod) {
    mod.registerConfig(ModConfig.Type.CLIENT, HorrorConfig.CLIENT_SPEC);
    mod.registerExtensionPoint(
      IConfigScreenFactory.class,
      ConfigurationScreen::new
    );
  }
}
