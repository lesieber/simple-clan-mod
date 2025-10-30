package com.bamboo078.simpleclan;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public class ClanCommand {
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher, SimpleClan mod) {
        dispatcher.register(literal("clan")
            .executes(context -> {
                ServerPlayerEntity player = context.getSource().getPlayer();
                if (player != null) {
                    player.sendMessage(Text.literal("Commands: /clan create <name> <color>, /clan invite <player>, /clan accept [player], /clan deny [player], /clan kick <player>, /clan leave, /clan disband, /clan transfer <player>, /clan join <name>, /clan message <message>, /clan list, /clan list all").formatted(Formatting.YELLOW));
                }
                return Command.SINGLE_SUCCESS;
            })
            .then(literal("create")
                .then(argument("name", StringArgumentType.string())
                .then(argument("color", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String name = StringArgumentType.getString(context, "name");
                            String colorStr = StringArgumentType.getString(context, "color");
                            Formatting color = mod.getColorFromString(colorStr);
                            if (color == null) {
                                player.sendMessage(Text.literal("Invalid color. Example: RED, BLUE, GREEN").formatted(Formatting.RED));
                                return 0;
                            }
                            if (mod.createClan(player, name, color)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    }))))
            .then(literal("invite")
                .then(argument("player", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String targetName = StringArgumentType.getString(context, "player");
                            if (mod.invitePlayer(player, targetName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("accept")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayer();
                    if (player != null && mod.acceptInvite(player)) {
                        return Command.SINGLE_SUCCESS;
                    }
                    return 0;
                })
                .then(argument("player", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String targetName = StringArgumentType.getString(context, "player");
                            if (mod.acceptJoinRequest(player, targetName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("deny")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayer();
                    if (player != null && mod.denyInvite(player)) {
                        return Command.SINGLE_SUCCESS;
                    }
                    return 0;
                })
                .then(argument("player", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String targetName = StringArgumentType.getString(context, "player");
                            if (mod.denyJoinRequest(player, targetName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("kick")
                .then(argument("player", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String targetName = StringArgumentType.getString(context, "player");
                            if (mod.kickPlayer(player, targetName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("leave")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayer();
                    if (player != null && mod.leaveClan(player)) {
                        return Command.SINGLE_SUCCESS;
                    }
                    return 0;
                }))
            .then(literal("disband")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayer();
                    if (player != null && mod.disbandClan(player)) {
                        return Command.SINGLE_SUCCESS;
                    }
                    return 0;
                }))
            .then(literal("transfer")
                .then(argument("player", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String targetName = StringArgumentType.getString(context, "player");
                            if (mod.transferOwnership(player, targetName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("join")
                .then(argument("name", StringArgumentType.string())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String clanName = StringArgumentType.getString(context, "name");
                            if (mod.joinClan(player, clanName)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("message")
                .then(argument("message", StringArgumentType.greedyString())
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null) {
                            String message = StringArgumentType.getString(context, "message");
                            if (mod.clanMessage(player, message)) {
                                return Command.SINGLE_SUCCESS;
                            }
                        }
                        return 0;
                    })))
            .then(literal("list")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayer();
                    if (player != null && mod.listClans(player, false)) {
                        return Command.SINGLE_SUCCESS;
                    }
                    return 0;
                })
                .then(literal("all")
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayer();
                        if (player != null && mod.listClans(player, true)) {
                            return Command.SINGLE_SUCCESS;
                        }
                        return 0;
                    }))));
    }
}