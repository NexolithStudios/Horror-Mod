package com.nexolith.leftthegame.fake.mind;

import com.google.gson.JsonArray;
import com.nexolith.leftthegame.LeftTheGame;
import com.nexolith.leftthegame.fake.Schedule;
import com.nexolith.leftthegame.fake.body.Body;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

/** Short lines in chat. Whoever types stands still, like everyone does */
public final class Talk {

  private static final ResourceLocation LINES = LeftTheGame.id(
    "fakes/lines.json"
  );

  /** Nobody comments on the same thing all the time */
  private static final int AGAIN = 5 * 60 * 20;
  /** The last lines of everyone, two people never write the same */
  private static final Deque<String> RECENT = new ArrayDeque<>();

  private final Body me;

  @Nullable
  private String line;
  private int wait;
  private boolean typing;
  private final Map<String, Integer> said = new HashMap<>();

  Talk(Body me) {
    this.me = me;
  }

  /** Says something about this as soon as there's a calm moment */
  public void say(String topic) {
    if (line != null || !Schedule.someoneReal(me.server)) return;
    var random = me.getRandom();
    List<String> lines = lines(topic);
    if (lines.isEmpty()) return;
    line = Util.getRandom(lines, random);
    RECENT.addLast(line);
    if (RECENT.size() > 12) RECENT.removeFirst();
    wait = 15 + random.nextInt(60);
  }

  /** Everything there is to say about it, without what chat just had */
  private List<String> lines(String topic) {
    try (Reader file = me.server.getResourceManager().openAsReader(LINES)) {
      List<String> lines = new ArrayList<>();
      var all = GsonHelper.parse(file);
      var some = GsonHelper.getAsJsonArray(all, topic, new JsonArray());
      // Some lines only make sense in the evening
      String dusk = topic + "_dusk";
      if (dusk() && all.has(dusk)) {
        some.addAll(GsonHelper.getAsJsonArray(all, dusk));
      }
      for (var line : some) {
        String text = line.getAsString();
        if (!RECENT.contains(text)) lines.add(text);
      }
      return lines;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private boolean dusk() {
    long time = me.level().getDayTime() % 24000;
    return time > 11500 && time < 13800;
  }

  /** Only sometimes, nobody comments on everything */
  public void maybe(String topic, float chance) {
    int now = me.person.notes.played;
    Integer before = said.get(topic);
    if (before != null && now - before < AGAIN) return;
    if (me.getRandom().nextFloat() >= chance) return;
    said.put(topic, now);
    say(topic);
  }

  /** News, the second time it isn't any */
  void once(String topic, float chance) {
    if (me.person.notes.told.add(topic)) maybe(topic, chance);
  }

  public boolean busy() {
    return line != null;
  }

  /** Too late to say that now */
  void forget() {
    line = null;
    typing = false;
  }

  void tick() {
    if (line == null) return;
    if (typing) {
      send(line);
      line = null;
      typing = false;
    } else if (--wait <= 0 && !me.afloat()) {
      typing = true;
      float key = Mth.lerp(me.habits.skill(), 7, 3.2F);
      me.screen(8 + Math.round(line.length() * key));
    }
  }

  private void send(String text) {
    // Real servers want a signature, and that takes a real account
    var message = me.server.enforceSecureProfile()
      ? PlayerChatMessage.system(text)
      : PlayerChatMessage.unsigned(me.getUUID(), text);
    me.server
      .getPlayerList()
      .broadcastChatMessage(message, me, ChatType.bind(ChatType.CHAT, me));
  }
}
