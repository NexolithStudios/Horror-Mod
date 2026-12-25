package com.nexolith.leftthegame;

import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import net.neoforged.neoforge.network.PacketDistributor;

/** For testing: /ltg join, die, leave, who, look, reset */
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
        .then(Commands.literal("who").executes(DebugCommand::who))
        .then(
          Commands.literal("look").then(
            Commands.argument("strength", PERCENT).then(
              Commands.argument("fog", PERCENT).executes(DebugCommand::look)
            )
          )
        )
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

  private static int who(CommandContext<CommandSourceStack> context) {
    WorldMemory memory = WorldMemory.get(context.getSource().getServer());
    for (FakePerson person : memory.people) {
      String state = person.dead ? "dead" : person.online ? "online" : "away";
      tell(context, person.name() + " is " + state);
    }
    return tell(context, memory.ready.size() + " more ready to join");
  }

  /** Until the next death or login puts it back */
  private static int look(CommandContext<CommandSourceStack> context) {
    int strength = IntegerArgumentType.getInteger(context, "strength");
    int fog = IntegerArgumentType.getInteger(context, "fog");
    PacketDistributor.sendToAllPlayers(new Look(strength / 100F, fog / 100F));
    return tell(context, "Look " + strength + "%, fog " + fog + "%");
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
