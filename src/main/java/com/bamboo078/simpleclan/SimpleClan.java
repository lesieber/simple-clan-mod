package com.bamboo078.simpleclan;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

public class SimpleClan implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("SimpleClan");
    
    private final Map<String, Clan> clans = new HashMap<>();
    private final Map<UUID, String> playerClans = new HashMap<>();
    private final Map<UUID, UUID> pendingInvites = new HashMap<>();
    private final Map<String, List<UUID>> joinRequests = new HashMap<>();
    
    private MinecraftServer server;

    @Override
    public void onInitialize() {
        LOGGER.info("SimpleClan initialized.");
        
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            this.server = server;
        });
        
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            this.server = null;
        });
        
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            ClanCommand.register(dispatcher, this);
        });
        
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
            return handlePlayerChat(sender, message.getContent().getString());
        });
    }
    
    private boolean handlePlayerChat(ServerPlayerEntity player, String message) {
        String clanName = playerClans.get(player.getUuid());
        if (clanName != null) {
            Clan clan = clans.get(clanName);
            if (clan != null) {
                String prefix = clan.color + "[" + clan.name + "] " + Formatting.RESET;
                String formattedMessage = prefix + player.getName().getString() + ": " + message;
                
                // Send to all online clan members
                for (UUID memberId : clan.members) {
                    ServerPlayerEntity member = server.getPlayerManager().getPlayer(memberId);
                    if (member != null) {
                        member.sendMessage(Text.literal(formattedMessage), false);
                    }
                }
                return false; // Cancel original message
            }
        }
        return true; // Allow original message
    }
    
    /* Clan management methods - same logic as original plugin */
    
    public boolean createClan(ServerPlayerEntity player, String name, Formatting color) {
        UUID playerId = player.getUuid();
        if (playerClans.containsKey(playerId)) {
            player.sendMessage(Text.literal("You are already in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        if (name.length() > 16) {
            player.sendMessage(Text.literal("Clan name too long (max 16 chars).").formatted(Formatting.RED));
            return false;
        }
        
        String key = name.toLowerCase(Locale.ROOT);
        if (clans.containsKey(key)) {
            player.sendMessage(Text.literal("A clan with that name already exists.").formatted(Formatting.RED));
            return false;
        }

        Clan clan = new Clan(name, color, playerId);
        clan.members.add(playerId);
        clans.put(key, clan);
        playerClans.put(playerId, key);

        applyTeamForClan(clan);
        player.sendMessage(Text.literal("Clan created: ").formatted(Formatting.GREEN)
                .append(Text.literal(name).formatted(color)));
        return true;
    }
    
    public boolean invitePlayer(ServerPlayerEntity player, String targetName) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can invite players.").formatted(Formatting.RED));
            return false;
        }
        
        ServerPlayerEntity target = server.getPlayerManager().getPlayer(targetName);
        if (target == null) {
            player.sendMessage(Text.literal("Player not found.").formatted(Formatting.RED));
            return false;
        }
        
        if (playerClans.containsKey(target.getUuid())) {
            player.sendMessage(Text.literal("That player is already in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        pendingInvites.put(target.getUuid(), playerId);
        target.sendMessage(Text.literal(player.getName().getString() + " invited you to join clan ")
                .formatted(Formatting.YELLOW)
                .append(Text.literal(clan.name).formatted(clan.color))
                .append(Text.literal(". Type /clan accept to join or /clan deny to decline.").formatted(Formatting.YELLOW)));
        player.sendMessage(Text.literal("Invite sent to " + target.getName().getString()).formatted(Formatting.GREEN));
        return true;
    }
    
    public boolean acceptInvite(ServerPlayerEntity player) {
        UUID playerId = player.getUuid();
        if (!pendingInvites.containsKey(playerId)) {
            player.sendMessage(Text.literal("You have no pending invites.").formatted(Formatting.RED));
            return false;
        }
        
        UUID inviterId = pendingInvites.remove(playerId);
        String inviterClan = playerClans.get(inviterId);
        if (inviterClan == null || !clans.containsKey(inviterClan)) {
            player.sendMessage(Text.literal("The inviting clan no longer exists.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(inviterClan);
        if (clan.members.contains(playerId)) {
            player.sendMessage(Text.literal("You are already in that clan.").formatted(Formatting.RED));
            return false;
        }
        
        clan.members.add(playerId);
        playerClans.put(playerId, inviterClan);
        applyTeamForClan(clan);
        
        player.sendMessage(Text.literal("You joined clan ").formatted(Formatting.GREEN)
                .append(Text.literal(clan.name).formatted(clan.color)));
        
        ServerPlayerEntity inviter = server.getPlayerManager().getPlayer(inviterId);
        if (inviter != null) {
            inviter.sendMessage(Text.literal(player.getName().getString() + " joined your clan.").formatted(Formatting.GREEN));
        }
        return true;
    }
    
    public boolean acceptJoinRequest(ServerPlayerEntity player, String targetName) {
        UUID playerId = player.getUuid();
        String ownerClanKey = playerClans.get(playerId);
        if (ownerClanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(ownerClanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can accept join requests.").formatted(Formatting.RED));
            return false;
        }
        
        List<UUID> requests = joinRequests.getOrDefault(ownerClanKey, Collections.emptyList());
        UUID found = null;
        for (UUID u : new ArrayList<>(requests)) {
            ServerPlayerEntity possible = server.getPlayerManager().getPlayer(u);
            if (possible != null && possible.getName().getString().equalsIgnoreCase(targetName)) {
                found = u;
                break;
            }
        }
        
        if (found == null) {
            player.sendMessage(Text.literal("No join request from that player (or they are offline).").formatted(Formatting.RED));
            return false;
        }
        
        requests.remove(found);
        joinRequests.put(ownerClanKey, requests);
        
        if (clan.members.contains(found)) {
            player.sendMessage(Text.literal("That player is already in the clan.").formatted(Formatting.RED));
            return false;
        }
        
        clan.members.add(found);
        playerClans.put(found, ownerClanKey);
        applyTeamForClan(clan);
        
        ServerPlayerEntity newly = server.getPlayerManager().getPlayer(found);
        if (newly != null) {
            newly.sendMessage(Text.literal("Your request to join clan ").formatted(Formatting.GREEN)
                    .append(Text.literal(clan.name).formatted(clan.color))
                    .append(Text.literal(" was accepted.").formatted(Formatting.GREEN)));
        }
        player.sendMessage(Text.literal("Player accepted into the clan.").formatted(Formatting.GREEN));
        return true;
    }
    
    // Additional methods (deny, kick, leave, disband, transfer, join, message, list) follow same pattern...
    // Due to length, I'll show the structure for the remaining methods:
    
    public boolean denyInvite(ServerPlayerEntity player) {
        UUID playerId = player.getUuid();
        if (pendingInvites.remove(playerId) != null) {
            player.sendMessage(Text.literal("Invite declined.").formatted(Formatting.YELLOW));
            return true;
        } else {
            player.sendMessage(Text.literal("You have no pending invites.").formatted(Formatting.RED));
            return false;
        }
    }
    
    public boolean denyJoinRequest(ServerPlayerEntity player, String targetName) {
        // Implementation similar to acceptJoinRequest but with deny logic
        UUID playerId = player.getUuid();
        String ownerClanKey = playerClans.get(playerId);
        if (ownerClanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(ownerClanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can deny join requests.").formatted(Formatting.RED));
            return false;
        }
        
        List<UUID> requests = joinRequests.getOrDefault(ownerClanKey, Collections.emptyList());
        UUID found = null;
        for (UUID u : new ArrayList<>(requests)) {
            ServerPlayerEntity possible = server.getPlayerManager().getPlayer(u);
            if (possible != null && possible.getName().getString().equalsIgnoreCase(targetName)) {
                found = u;
                break;
            }
        }
        
        if (found == null) {
            player.sendMessage(Text.literal("No join request from that player (or they are offline).").formatted(Formatting.RED));
            return false;
        }
        
        requests.remove(found);
        joinRequests.put(ownerClanKey, requests);
        
        ServerPlayerEntity denied = server.getPlayerManager().getPlayer(found);
        if (denied != null) {
            denied.sendMessage(Text.literal("Your request to join ").formatted(Formatting.YELLOW)
                    .append(Text.literal(clan.name).formatted(clan.color))
                    .append(Text.literal(" was denied.").formatted(Formatting.YELLOW)));
        }
        player.sendMessage(Text.literal("Join request denied.").formatted(Formatting.GREEN));
        return true;
    }
    
    public boolean kickPlayer(ServerPlayerEntity player, String targetName) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can kick members.").formatted(Formatting.RED));
            return false;
        }
        
        ServerPlayerEntity target = server.getPlayerManager().getPlayer(targetName);
        if (target == null) {
            player.sendMessage(Text.literal("Player not found.").formatted(Formatting.RED));
            return false;
        }
        
        if (!clan.members.contains(target.getUuid())) {
            player.sendMessage(Text.literal("That player is not in your clan.").formatted(Formatting.RED));
            return false;
        }
        
        clan.members.remove(target.getUuid());
        playerClans.remove(target.getUuid());
        removeFromTeam(target);
        
        player.sendMessage(Text.literal(target.getName().getString() + " kicked from clan.").formatted(Formatting.GREEN));
        target.sendMessage(Text.literal("You were kicked from clan ").formatted(Formatting.RED)
                .append(Text.literal(clan.name).formatted(clan.color)));
        return true;
    }
    
    public boolean leaveClan(ServerPlayerEntity player) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        if (clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("You are the owner. Use /clan disband or /clan transfer.").formatted(Formatting.RED));
            return false;
        }
        
        clan.members.remove(playerId);
        playerClans.remove(playerId);
        removeFromTeam(player);
        
        player.sendMessage(Text.literal("You left the clan ").formatted(Formatting.GREEN)
                .append(Text.literal(clan.name).formatted(clan.color)));
        return true;
    }
    
    public boolean disbandClan(ServerPlayerEntity player) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can disband.").formatted(Formatting.RED));
            return false;
        }
        
        for (UUID m : new ArrayList<>(clan.members)) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(m);
            if (p != null) {
                p.sendMessage(Text.literal("Your clan was disbanded.").formatted(Formatting.RED));
                removeFromTeam(p);
            }
            playerClans.remove(m);
        }
        clans.remove(clanKey);
        player.sendMessage(Text.literal("Clan disbanded.").formatted(Formatting.GREEN));
        return true;
    }
    
    public boolean transferOwnership(ServerPlayerEntity player, String targetName) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        if (!clan.owner.equals(playerId)) {
            player.sendMessage(Text.literal("Only the owner can transfer ownership.").formatted(Formatting.RED));
            return false;
        }
        
        ServerPlayerEntity newOwner = server.getPlayerManager().getPlayer(targetName);
        if (newOwner == null || !clan.members.contains(newOwner.getUuid())) {
            player.sendMessage(Text.literal("Player not found or not in your clan.").formatted(Formatting.RED));
            return false;
        }
        
        clan.owner = newOwner.getUuid();
        player.sendMessage(Text.literal("Ownership transferred to " + newOwner.getName().getString()).formatted(Formatting.GREEN));
        newOwner.sendMessage(Text.literal("You are now the clan owner.").formatted(Formatting.GREEN));
        
        clan.members.add(newOwner.getUuid());
        applyTeamForClan(clan);
        return true;
    }
    
    public boolean joinClan(ServerPlayerEntity player, String clanName) {
        UUID playerId = player.getUuid();
        String targetClanName = clanName.toLowerCase(Locale.ROOT);
        if (!clans.containsKey(targetClanName)) {
            player.sendMessage(Text.literal("Clan not found.").formatted(Formatting.RED));
            return false;
        }
        
        if (playerClans.containsKey(playerId)) {
            player.sendMessage(Text.literal("You are already in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        joinRequests.putIfAbsent(targetClanName, new ArrayList<>());
        List<UUID> reqs = joinRequests.get(targetClanName);
        if (!reqs.contains(playerId)) reqs.add(playerId);
        
        Clan requestClan = clans.get(targetClanName);
        ServerPlayerEntity owner = server.getPlayerManager().getPlayer(requestClan.owner);
        if (owner != null) {
            owner.sendMessage(Text.literal(player.getName().getString() + " requested to join your clan. Type /clan accept " + player.getName().getString() + " or /clan deny " + player.getName().getString()).formatted(Formatting.YELLOW));
        }
        
        player.sendMessage(Text.literal("Join request sent to clan ").formatted(Formatting.GREEN)
                .append(Text.literal(requestClan.name).formatted(requestClan.color)));
        return true;
    }
    
    public boolean clanMessage(ServerPlayerEntity player, String message) {
        UUID playerId = player.getUuid();
        String clanKey = playerClans.get(playerId);
        if (clanKey == null) {
            player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
            return false;
        }
        
        Clan clan = clans.get(clanKey);
        for (UUID memberId : clan.members) {
            ServerPlayerEntity member = server.getPlayerManager().getPlayer(memberId);
            if (member != null) {
                member.sendMessage(Text.literal("[" + clan.name + "] ").formatted(clan.color)
                        .append(Text.literal(player.getName().getString() + ": " + message).formatted(Formatting.RESET)));
            }
        }
        return true;
    }
    
    public boolean listClans(ServerPlayerEntity player, boolean listAll) {
        if (listAll) {
            if (clans.isEmpty()) {
                player.sendMessage(Text.literal("No clans exist.").formatted(Formatting.YELLOW));
                return true;
            }
            
            player.sendMessage(Text.literal("All clans:").formatted(Formatting.AQUA));
            for (Clan c : clans.values()) {
                String members = c.members.stream()
                        .map(uuid -> {
                            ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
                            return (p != null) ? p.getName().getString() : uuid.toString();
                        })
                        .collect(Collectors.joining(", "));
                
                player.sendMessage(Text.literal(c.name).formatted(c.color)
                        .append(Text.literal(" - Owner: " + getNameIfOnline(c.owner) + " Members: " + members).formatted(Formatting.RESET)));
            }
        } else {
            UUID playerId = player.getUuid();
            String clanKey = playerClans.get(playerId);
            if (clanKey == null) {
                player.sendMessage(Text.literal("You are not in a clan.").formatted(Formatting.RED));
                return false;
            }
            
            Clan clan = clans.get(clanKey);
            player.sendMessage(Text.literal("Clan ").formatted(Formatting.AQUA)
                    .append(Text.literal(clan.name).formatted(clan.color))
                    .append(Text.literal(" members:").formatted(Formatting.RESET)));
            
            for (UUID m : clan.members) {
                ServerPlayerEntity member = server.getPlayerManager().getPlayer(m);
                player.sendMessage(Text.literal(member != null ? member.getName().getString() : m.toString()));
            }
        }
        return true;
    }
    
    /* Team management methods */
    
    private void applyTeamForClan(Clan clan) {
        // In Fabric, we use the server's team system directly
        var teamManager = server.getScoreboard();
        String teamId = teamIdFromClanName(clan.name);
        
        var team = teamManager.getTeam(teamId);
        if (team == null) {
            team = teamManager.addTeam(teamId);
        }
        
        // Set team display name and color
        team.setDisplayName(Text.literal(clan.name));
        team.setColor(clan.color);
        
        // Update team members
        for (UUID mem : clan.members) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(mem);
            if (player != null) {
                teamManager.addPlayerToTeam(player.getEntityName(), team);
            }
        }
    }
    
    private void removeFromTeam(ServerPlayerEntity player) {
        var teamManager = server.getScoreboard();
        teamManager.getTeams().forEach(team -> {
            if (team.getPlayerList().contains(player.getEntityName())) {
                team.removePlayer(player.getEntityName());
            }
        });
    }
    
    private String teamIdFromClanName(String clanName) {
        String id = "clan_" + clanName.replaceAll("[^A-Za-z0-9]", "");
        if (id.length() > 16) id = id.substring(0, 16);
        return id;
    }
    
    private String getNameIfOnline(UUID uuid) {
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
        return (p != null) ? p.getName().getString() : uuid.toString();
    }
    
    public Formatting getColorFromString(String colorStr) {
        try {
            return Formatting.valueOf(colorStr.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
    
    private static class Clan {
        String name;
        Formatting color;
        UUID owner;
        Set<UUID> members = new HashSet<>();

        Clan(String name, Formatting color, UUID owner) {
            this.name = name;
            this.color = color;
            this.owner = owner;
        }
    }
}