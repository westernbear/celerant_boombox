package io.github.singlerr.boombox.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import io.github.singlerr.boombox.CelerantBoombox;
import io.github.singlerr.boombox.cinematic.CinematicProject;
import io.github.singlerr.boombox.cinematic.WorldClip;
import io.github.singlerr.boombox.cinematic.WorldClipStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Records and replays client-observed world state (entity transforms + block changes at 20 Hz)
 * and reconstructs it on the live client world during preview/export. Blocks changed during
 * replay are restored on stop; recorded entity transforms are restored too.
 */
public final class WorldReplay {
    private static final double RECORD_RADIUS = 64.0;
    private static final double ENTITY_SEARCH_RADIUS = 160.0;
    private static final int MAX_RECORD_TICKS = 20 * 60 * 10;
    private static boolean applying;

    private static boolean recording;
    private static WorldClip recordingClip;
    private static int recordTick;

    private static boolean playing;
    private static String playingName;
    private static WorldClip playbackClip;
    private static Map<WorldClip.BlockPosKey, Integer> initialBlocks = new LinkedHashMap<>();
    private static final Map<WorldClip.BlockPosKey, Integer> appliedBlockStates = new LinkedHashMap<>();
    private static final Map<UUID, Entity> entityCache = new LinkedHashMap<>();
    private static final Map<UUID, EntityPreState> preEntityStates = new LinkedHashMap<>();
    private static double lastAppliedTick = Double.NaN;
    private static Path activeGameDir;

    private record EntityPreState(double x, double y, double z, float yaw, float pitch,
            double dx, double dy, double dz) {
    }

    private WorldReplay() {
    }

    public static boolean isApplying() {
        return applying;
    }

    public static boolean isRecording() {
        return recording;
    }

    public static int recordingTicks() {
        return recordTick;
    }

    // ---- recording ----

    public static void startRecording(Minecraft client, String name) {
        if (client == null || client.player == null || client.level == null) {
            throw new IllegalStateException("Join a world first");
        }
        if (recording) {
            throw new IllegalStateException("World recording is already active");
        }
        recordingClip = new WorldClip(name);
        recordTick = 0;
        recording = true;
        snapshotEntities(client, recordTick);
    }

    public static WorldClip stopRecording(Path gameDir) {
        if (!recording || recordingClip == null) {
            throw new IllegalStateException("World recording is not active");
        }
        recording = false;
        recordingClip.setDurationTicks(recordTick);
        WorldClip finished = recordingClip;
        recordingClip = null;
        try {
            WorldClipStore.save(gameDir, finished);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save world clip: " + exception.getMessage());
        }
        return finished;
    }

    public static void cancelRecording() {
        recording = false;
        recordingClip = null;
        recordTick = 0;
    }

    public static void tickRecording(Minecraft client) {
        if (!recording || recordingClip == null) {
            return;
        }
        if (client == null || client.player == null || client.level == null) {
            cancelRecording();
            return;
        }
        recordTick = Math.min(MAX_RECORD_TICKS, recordTick + 1);
        recordingClip.setDurationTicks(recordTick);
        if (recordTick >= MAX_RECORD_TICKS) {
            return;
        }
        snapshotEntities(client, recordTick);
    }

    private static void snapshotEntities(Minecraft client, int tick) {
        LocalPlayer player = client.player;
        AABB box = player.getBoundingBox().inflate(RECORD_RADIUS);
        for (Entity entity : client.level.getEntitiesOfClass(Entity.class, box)) {
            if (entity == player || !entity.isAlive()) {
                continue;
            }
            String type = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
            recordingClip.recordEntity(tick, entity.getUUID(), type,
                    new WorldClip.EntitySample(entity.getX(), entity.getY(), entity.getZ(),
                            entity.getYRot(), entity.getXRot()));
        }
    }

    /** Called from the ClientLevel mixin before a client block update is applied. */
    public static void onBlockChange(ClientLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
        if (!recording || applying || recordingClip == null || level == null || pos == null
                || oldState == null || newState == null || oldState == newState) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level != level) {
            return;
        }
        int oldId = Block.getId(oldState);
        int newId = Block.getId(newState);
        recordingClip.recordBlockChange(recordTick, pos.getX(), pos.getY(), pos.getZ(), oldId, newId);
    }

    // ---- playback ----

    public static boolean isPlaying() {
        return playing;
    }

    public static String playingName() {
        return playingName;
    }

    public static WorldClip playbackClip() {
        return playbackClip;
    }

    /** Starts (or switches) playback for the project's attached world clip, if any. */
    public static void syncProject(Minecraft client, CinematicProject project, double timelineSeconds) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        String clipName = project == null ? null : project.worldClip();
        if (clipName == null || clipName.isBlank()) {
            if (playing) {
                endPlayback(client);
            }
            return;
        }
        if (!playing || !clipName.equals(playingName)) {
            try {
                WorldClip clip = WorldClipStore.load(client.gameDirectory.toPath(), clipName);
                beginPlayback(client, clip, client.gameDirectory.toPath());
            } catch (IOException exception) {
                CelerantBoombox.LOGGER.warn("[Boombox] Could not load world clip '{}': {}", clipName,
                        exception.getMessage());
                return;
            }
        }
        applyAt(client, timelineSeconds);
    }

    public static void beginPlayback(Minecraft client, WorldClip clip, Path gameDir) {
        if (client == null || client.player == null || client.level == null || clip == null) {
            return;
        }
        if (playing) {
            endPlayback(client);
        }
        playbackClip = clip;
        playingName = clip.name();
        activeGameDir = gameDir;
        playing = true;
        lastAppliedTick = Double.NaN;
        initialBlocks = clip.initialBlockStates();
        appliedBlockStates.clear();
        preEntityStates.clear();
        entityCache.clear();
        AABB box = client.player.getBoundingBox().inflate(ENTITY_SEARCH_RADIUS);
        for (Entity entity : client.level.getEntitiesOfClass(Entity.class, box)) {
            entityCache.put(entity.getUUID(), entity);
        }
        for (WorldClip.EntityTrack track : clip.entities()) {
            Entity entity = entityCache.get(track.uuid());
            if (entity != null) {
                Vec3 delta = entity.getDeltaMovement();
                preEntityStates.put(track.uuid(), new EntityPreState(entity.getX(), entity.getY(),
                        entity.getZ(), entity.getYRot(), entity.getXRot(), delta.x, delta.y, delta.z));
            }
        }
    }

    public static void applyAt(Minecraft client, double timelineSeconds) {
        if (!playing || playbackClip == null || client == null || client.level == null || client.player == null) {
            return;
        }
        applying = true;
        try {
            double tick = Math.max(0.0, timelineSeconds) * WorldClip.TICK_RATE;
            boolean seek = Double.isNaN(lastAppliedTick) || tick < lastAppliedTick - 1e-6
                    || tick - lastAppliedTick > 20.0;
            ClientLevel level = client.level;
            if (seek) {
                for (WorldClip.BlockPosKey key : playbackClip.trackedBlockPositions()) {
                    int stateId = playbackClip.blockStateAt(key.x(), key.y(), key.z(), tick);
                    if (stateId >= 0) {
                        setClientBlock(level, key, stateId);
                    }
                }
            } else {
                for (WorldClip.BlockChange change : playbackClip.blockChanges()) {
                    if (change.tick() > lastAppliedTick + 1e-6 && change.tick() <= tick + 1e-6) {
                        BlockPos pos = new BlockPos(change.x(), change.y(), change.z());
                        if (level.getBlockState(pos) != Block.stateById(change.newStateId())) {
                            level.setBlock(pos, Block.stateById(change.newStateId()), 2, 0);
                        }
                    }
                }
                // Keep tracked block positions consistent even if events were skipped by a forward scan.
                for (WorldClip.BlockPosKey key : playbackClip.trackedBlockPositions()) {
                    int stateId = playbackClip.blockStateAt(key.x(), key.y(), key.z(), tick);
                    if (stateId >= 0) {
                        setClientBlock(level, key, stateId);
                    }
                }
            }
            for (WorldClip.EntityTrack track : playbackClip.entities()) {
                Entity entity = entityCache.get(track.uuid());
                if (entity == null || !entity.isAlive()) {
                    continue;
                }
                WorldClip.EntitySample sample = track.sampleAt(tick);
                if (sample == null) {
                    continue;
                }
                entity.setPos(sample.x(), sample.y(), sample.z());
                entity.setYRot(sample.yaw());
                entity.setXRot(sample.pitch());
                entity.setDeltaMovement(0.0, 0.0, 0.0);
                entity.setOldPosAndRot();
            }
            lastAppliedTick = tick;
        } finally {
            applying = false;
        }
    }

    private static void setClientBlock(ClientLevel level, WorldClip.BlockPosKey key, int stateId) {
        Integer current = appliedBlockStates.get(key);
        if (current != null && current == stateId) {
            return;
        }
        BlockPos pos = new BlockPos(key.x(), key.y(), key.z());
        BlockState target = Block.stateById(stateId);
        if (level.getBlockState(pos) != target) {
            level.setBlock(pos, target, 2, 0);
        }
        appliedBlockStates.put(key, stateId);
    }

    public static void endPlayback(Minecraft client) {
        if (!playing) {
            return;
        }
        applying = true;
        try {
            if (client != null && client.level != null) {
                for (Map.Entry<WorldClip.BlockPosKey, Integer> entry : initialBlocks.entrySet()) {
                    WorldClip.BlockPosKey key = entry.getKey();
                    BlockState target = Block.stateById(entry.getValue());
                    BlockPos pos = new BlockPos(key.x(), key.y(), key.z());
                    if (client.level.getBlockState(pos) != target) {
                        client.level.setBlock(pos, target, 2, 0);
                    }
                }
                for (Map.Entry<UUID, EntityPreState> entry : preEntityStates.entrySet()) {
                    Entity entity = entityCache.get(entry.getKey());
                    if (entity == null) {
                        continue;
                    }
                    EntityPreState state = entry.getValue();
                    entity.setPos(state.x(), state.y(), state.z());
                    entity.setYRot(state.yaw());
                    entity.setXRot(state.pitch());
                    entity.setDeltaMovement(state.dx(), state.dy(), state.dz());
                    entity.setOldPosAndRot();
                }
            }
        } finally {
            applying = false;
        }
        playing = false;
        playingName = null;
        playbackClip = null;
        initialBlocks = new LinkedHashMap<>();
        appliedBlockStates.clear();
        preEntityStates.clear();
        entityCache.clear();
        lastAppliedTick = Double.NaN;
        activeGameDir = null;
    }
}
