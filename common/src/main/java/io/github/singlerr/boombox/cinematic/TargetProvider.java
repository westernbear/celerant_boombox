package io.github.singlerr.boombox.cinematic;

/** Resolves a camera modifier target specification (player, entity UUID, nearest, entity type). */
@FunctionalInterface
public interface TargetProvider {
    PlayerAnchor resolve(String target);

    static TargetProvider anchored(PlayerAnchor anchor) {
        return target -> {
            if (target == null || target.isBlank() || "player".equalsIgnoreCase(target.trim())) {
                return anchor;
            }
            return null;
        };
    }
}
