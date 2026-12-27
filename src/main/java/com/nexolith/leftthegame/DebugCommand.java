package com.nexolith.leftthegame;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.fake.FakePerson;
import com.nexolith.leftthegame.fake.Schedule;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** For testing: /ltg join, die, leave, pause, who, look, omen, reset */
public final class DebugCommand {

  private static final IntegerArgumentType PERCENT =
    IntegerArgumentType.integer(0, 100);

  public static void register(RegisterCommandsEvent event) {
    event.getDispatcher().register(
      Commands.literal("ltg")
        .requires(source -> source.hasPermission(2))
        .then(Commands.literal("join").executes(DebugCommand::join))
        .then(Commands.literal("die").executes(c -> pick(c, FakePeople::die)))
        .then(
          Commands.literal("leave").executes(c -> pick(c, FakePeople::leave))
        )
        .then(Commands.literal("pause").executes(DebugCommand::pause))
        .then(Commands.literal("who").executes(DebugCommand::who))
        .then(look())
        .then(omen())
        .then(Commands.literal("reset").executes(DebugCommand::reset))
    );
  }

  private static int join(CommandContext<CommandSourceStack> context) {
    if (FakePeople.join(context.getSource().getServer()).isPresent()) return 1;
    return fail(context, "Everyone's online or dead, try /ltg reset");
  }

  /** Does it to a random fake who's online */
  private static int pick(
    CommandContext<CommandSourceStack> context,
    BiConsumer<MinecraftServer, FakePerson> action
  ) {
    MinecraftServer server = context.getSource().getServer();
    List<FakePerson> online = FakePeople.online(server)
      .stream()
      .filter(person -> !person.dead)
      .toList();
    if (online.isEmpty()) return fail(context, "Nobody's online");
    action.accept(
      server,
      Util.getRandom(online, server.overworld().getRandom())
    );
    return 1;
  }

  private static int pause(CommandContext<CommandSourceStack> context) {
    Schedule.paused = !Schedule.paused;
    return tell(
      context,
      Schedule.paused ? "Nobody comes or goes now" : "Back to normal"
    );
  }

  private static int who(CommandContext<CommandSourceStack> context) {
    WorldMemory memory = WorldMemory.get(context.getSource().getServer());
    for (FakePerson person : memory.people) {
      String state = person.dead ? "dead" : "away";
      if (person.body != null) {
        state =
          person.body.mind.doing().toLowerCase(Locale.ROOT) +
          " at " +
          person.body.blockPosition().toShortString();
      }
      tell(context, person.name() + ": " + state);
    }
    return tell(context, memory.ready.size() + " more ready to join");
  }

  /**
   * /ltg look 3 shroud 100, or how bad it is and how foggy, both in percent: /ltg look 60 100.
   * Just /ltg look goes back to the real one
   */
  private static ArgumentBuilder<CommandSourceStack, ?> look() {
    var dead = Commands.argument(
      "dead",
      IntegerArgumentType.integer(0, FakePeople.REGULARS)
    );
    for (Look.Night night : Look.Night.values()) {
      dead.then(
        Commands.literal(night.file).then(
          Commands.argument("fog", PERCENT).executes(c -> {
            return look(c, IntegerArgumentType.getInteger(c, "dead"), night);
          })
        )
      );
    }
    var strength = Commands.argument("strength", PERCENT).then(
      Commands.argument("fog", PERCENT).executes(c -> {
        int much = IntegerArgumentType.getInteger(c, "strength");
        int gone = Math.round((much * FakePeople.REGULARS) / 100F);
        return look(c, gone, Look.Night.COLD_MOON);
      })
    );
    return Commands.literal("look")
      .executes(c -> {
        Look.forced = null;
        return tell(c, "Back to normal");
      })
      .then(dead)
      .then(strength);
  }

  private static int look(
    CommandContext<CommandSourceStack> context,
    int dead,
    Look.Night night
  ) {
    int fog = IntegerArgumentType.getInteger(context, "fog");
    Look.forced = new Look(dead, night, fog / 100F);
    return tell(context, dead + " dead, " + night.file + ", fog " + fog + "%");
  }

  /** /ltg omen hole, lightning or him */
  private static ArgumentBuilder<CommandSourceStack, ?> omen() {
    var omen = Commands.literal("omen");
    for (Omen.Kind kind : Omen.Kind.values()) {
      String name = kind.name().toLowerCase(Locale.ROOT);
      omen.then(
        Commands.literal(name).executes(c -> {
          PacketDistributor.sendToAllPlayers(new Omen(kind));
          return tell(c, "Comes once the night is clear and someone's dead");
        })
      );
    }
    return omen;
  }

  private static int reset(CommandContext<CommandSourceStack> context) {
    Look.forced = null;
    FakePeople.reset(context.getSource().getServer());
    return tell(context, "Forgot everyone");
  }

  private static int tell(
    CommandContext<CommandSourceStack> context,
    String text
  ) {
    context.getSource().sendSuccess(() -> Component.literal(text), false);
    return 1;
  }

  private static int fail(
    CommandContext<CommandSourceStack> context,
    String text
  ) {
    context.getSource().sendFailure(Component.literal(text));
    return 0;
  }
}
