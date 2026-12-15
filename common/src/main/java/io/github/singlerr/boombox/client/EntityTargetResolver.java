package io.github.singlerr.boombox.client;

import java.util.UUID;

import io.github.singlerr.boombox.cinematic.PlayerAnchor;
import io.github.singlerr.boombox.cinematic.TargetProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

/**
 * Resolves camera modifier targets in the live client world:
 * {@code player}, {@code entity:<uuid>}, {@code nearest[:radius]} and {@code type:<id>[:radius]}.
 */
public final class EntityTargetResolver {
    private static final double DEFAULT_RADIUS = 32.0;
    private static final double MAX_RADIUS = 256.0;

    private EntityTargetResolver() {
    }

    public static TargetProvider forClient(Minecraft client, PlayerAnchor fallback) {
        return target -> resolve(client, target, fallback);
    }

    public static PlayerAnchor resolve(Minecraft client, String spec, PlayerAnchor fallback) {
        if (spec == null || spec.isBlank() || "player".equalsIgnoreCase(spec.trim())) {
            return fallback;
        }
        if (client == null || client.player == null || client.level == null) {
            return null;
        }
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        String normalized = spec.trim();
        String lower = normalized.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("entity:")) {
            String raw = normalized.substring("entity:".length()).trim();
            UUID uuid;
            try {
                uuid = UUID.fromString(raw);
            } catch (IllegalArgumentException exception) {
                return null;
            }
            Entity found = findEntity(level, player, entity -> uuid.equals(entity.getUUID()));
            return found == null ? null : new PlayerAnchor(found.getX(), found.getY(), found.getZ());
        }
        if (lower.equals("nearest") || lower.startsWith("nearest:")) {
            double radius = lower.equals("nearest") ? DEFAULT_RADIUS : parseRadius(normalized.substring(8));
            if (radius <= 0.0) {
                return null;
            }
            Entity found = findEntity(level, player, entity -> entity != player
                    && entity.distanceToSqr(player) <= radius * radius);
            return found == null ? null : new PlayerAnchor(found.getX(), found.getY(), found.getZ());
        }
        if (lower.startsWith("type:")) {
            String rest = normalized.substring(5).trim();
            double radius = DEFAULT_RADIUS;
            int split = rest.lastIndexOf(':');
            if (split > 0) {
                String maybeRadius = rest.substring(split + 1);
                if (maybeRadius.matches("[0-9]+(\\.[0-9]+)?")) {
                    radius = parseRadius(maybeRadius);
                    rest = rest.substring(0, split);
                }
            }
            if (radius <= 0.0) {
                return null;
            }
            Identifier id = Identifier.tryParse(rest);
            if (id == null) {
                return null;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            if (type == null) {
                return null;
            }
            double maxDistanceSqr = radius * radius;
            Entity found = findEntity(level, player, entity -> entity != player
                    && entity.getType() == type && entity.distanceToSqr(player) <= maxDistanceSqr);
            return found == null ? null : new PlayerAnchor(found.getX(), found.getY(), found.getZ());
        }
        return null;
    }

    private static double parseRadius(String value) {
        try {
            double radius = Double.parseDouble(value.trim());
            return Double.isFinite(radius) ? Math.max(0.0, Math.min(MAX_RADIUS, radius)) : 0.0;
        } catch (NumberFormatException exception) {
            return 0.0;
        }
    }

    private static Entity findEntity(ClientLevel level, LocalPlayer player,
            java.util.function.Predicate<Entity> filter) {
        AABB searchBox = player.getBoundingBox().inflate(MAX_RADIUS);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : level.getEntitiesOfClass(Entity.class, searchBox)) {
            if (!entity.isAlive() || !filter.test(entity)) {
                continue;
            }
            double distance = entity.distanceToSqr(player);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = entity;
            }
        }
        return best;
    }
}
