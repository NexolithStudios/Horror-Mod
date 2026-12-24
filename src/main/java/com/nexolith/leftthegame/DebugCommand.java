package com.nexolith.leftthegame;

import com.mojang.brigadier.context.CommandContext;
import com.nexolith.leftthegame.fake.FakePeople;
import com.nexolith.leftthegame.fake.FakePerson;
import com.nexolith.leftthegame.memory.WorldMemory;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** For testing: /ltg join, die, leave, who, reset */
public final class DebugCommand {

  public static void register(RegisterCommandsEvent event) {
    event.getDispatcher().register(
      Commands.literal("ltg")
        .requires(source -> source.hasPermission(2))
        .then(Commands.literal("join").executes(DebugCommand::join))
        .then(Commands.literal("die").executes(c -> pick(c, FakePeople::die)))
        .then(
          Commands.literal("leave").executes(c -> pick(c, FakePeople::leave))
        )
        .then(Commands.literal("who").executes(DebugCommand::who))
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
    List<FakePerson> online = FakePeople.online(server);
    if (online.isEmpty()) return fail(context, "Nobody's online");
    action.accept(
      server,
      Util.getRandom(online, server.overworld().getRandom())
    );
    return 1;
  }

  private static int who(CommandContext<CommandSourceStack> context) {
    WorldMemory memory = WorldMemory.get(context.getSource().getServer());
    for (FakePerson person : memory.people) {
      String state = person.dead ? "dead" : person.online ? "online" : "away";
      tell(context, person.name() + " is " + state);
    }
    return tell(context, memory.ready.size() + " more ready to join");
  }

  private static int reset(CommandContext<CommandSourceStack> context) {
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
