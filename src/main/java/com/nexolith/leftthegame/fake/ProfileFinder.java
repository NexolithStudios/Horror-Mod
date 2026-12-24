package com.nexolith.leftthegame.fake;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.ProfileLookupCallback;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import com.nexolith.leftthegame.LeftTheGame;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/** Asks Mojang which names exist, then gets their skins */
final class ProfileFinder {

  /** Slow, never call this on the server thread */
  static List<FakePerson> find(MinecraftServer server, List<String> names) {
    List<GameProfile> accounts = new ArrayList<>();
    server.getProfileRepository().findProfilesByNames(
      names.toArray(String[]::new),
      new ProfileLookupCallback() {
        @Override
        public void onProfileLookupSucceeded(GameProfile account) {
          accounts.add(account);
        }

        @Override
        public void onProfileLookupFailed(String name, Exception reason) {}
      }
    );

    List<FakePerson> people = new ArrayList<>();
    MinecraftSessionService mojang = server.getSessionService();
    for (GameProfile account : accounts) {
      ProfileResult result = mojang.fetchProfile(account.getId(), true);
      if (result == null) continue;
      GameProfile real = result.profile();
      if (mojang.getTextures(real).skin() == null) continue;

      // Their name and skin, but our own UUID so the real person can still join
      GameProfile copy = new GameProfile(UUID.randomUUID(), real.getName());
      copy.getProperties().putAll(real.getProperties());
      people.add(new FakePerson(copy));
    }

    LeftTheGame.LOGGER.info(
      "Tried {} names: {} exist, {} have a skin",
      names.size(),
      accounts.size(),
      people.size()
    );
    return people;
  }
}
