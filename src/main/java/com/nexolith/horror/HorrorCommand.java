package com.nexolith.horror;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.nexolith.horror.director.PlayerHorrorData;
import com.nexolith.horror.event.HorrorEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.server.command.EnumArgument;

/** For testing: /horror status and /horror trigger. */
public final class HorrorCommand {

  public static void register(RegisterCommandsEvent event) {
    event.getDispatcher().register(
      Commands.literal("horror")
        .requires(source -> source.hasPermission(2))
        .then(Commands.literal("status").executes(HorrorCommand::status))
        .then(
          Commands.literal("tigger").then(
            Commands.argument(
              "event",
              EnumArgument.enumArgument(HorrorEvent.class)
            ).executes(HorrorCommand::trigger)
          )
        )
    );
  }

  private static int status(
    CommandContext<CommandSourceStack> context
  ) throws CommandSyntaxException {
    PlayerHorrorData data = PlayerHorrorData.get(
      context.getSource().getPlayerOrException()
    );
    String text = "Dread %.1f, next event in %ds".formatted(
      data.dread,
      data.cooldown
    );
    context.getSource().sendSuccess(() -> Component.literal(text), false);
    return 1;
  }

  private static int trigger(
    CommandContext<CommandSourceStack> context
  ) throws CommandSyntaxException {
    HorrorEvent event = context.getArgument("event", HorrorEvent.class);
    if (event.run(context.getSource().getPlayerOrException())) return 1;
    context.getSource().sendFailure(Component.literal("That doesn't fit here"));
    return 0;
  }
}
