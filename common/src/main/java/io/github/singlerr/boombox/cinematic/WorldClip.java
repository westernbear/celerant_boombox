package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Recorded world state clip: entity transform tracks and block changes sampled at 20 Hz. Used
 * by the world replay engine to reconstruct blocks/entities during preview and export.
 */
public final class WorldClip {
    public static final double TICK_RATE = 20.0;
    public static final int MAX_ENTITIES = 1_024;
    public static final int MAX_ENTITY_KEYS = 200_000;
    public static final int MAX_BLOCK_CHANGES = 100_000;

    public record EntitySample(double x, double y, double z, float yaw, float pitch) {
        public EntitySample {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                throw new IllegalArgumentException("Entity position must be finite");
            }
            if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
                throw new IllegalArgumentException("Entity rotation must be finite");
            }
        }
    }

    public record EntityKey(int tick, double x, double y, double z, float yaw, float pitch) {
        public EntityKey {
            if (tick < 0) {
                throw new IllegalArgumentException("Entity key tick must be >= 0");
            }
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
                throw new IllegalArgumentException("Entity key values must be finite");
            }
        }

        public EntitySample sample() {
            return new EntitySample(x, y, z, yaw, pitch);
        }
    }

    public static final class EntityTrack {
        private final UUID uuid;
        private final String type;
        private final List<EntityKey> keys = new ArrayList<>();

        public EntityTrack(UUID uuid, String type) {
            if (uuid == null) {
                throw new IllegalArgumentException("Entity UUID is required");
            }
            this.uuid = uuid;
            this.type = type == null ? "" : type;
        }

        public UUID uuid() {
            return uuid;
        }

        public String type() {
            return type;
        }

        public List<EntityKey> keys() {
            return Collections.unmodifiableList(keys);
        }

        public boolean addKey(int tick, EntitySample sample) {
            if (sample == null || tick < 0) {
                return false;
            }
            if (!keys.isEmpty()) {
                EntityKey last = keys.get(keys.size() - 1);
                if (tick < last.tick()) {
                    return false;
                }
                if (tick == last.tick()) {
                    keys.set(keys.size() - 1, new EntityKey(tick, sample.x(), sample.y(), sample.z(),
                            sample.yaw(), sample.pitch()));
                    return true;
                }
                boolean unchanged = Math.abs(last.x() - sample.x()) < 1e-4
                        && Math.abs(last.y() - sample.y()) < 1e-4
                        && Math.abs(last.z() - sample.z()) < 1e-4
                        && Math.abs(last.yaw() - sample.yaw()) < 1e-3F
                        && Math.abs(last.pitch() - sample.pitch()) < 1e-3F;
                if (unchanged) {
                    return false;
                }
            }
            keys.add(new EntityKey(tick, sample.x(), sample.y(), sample.z(), sample.yaw(), sample.pitch()));
            return true;
        }

        public EntitySample sampleAt(double tick) {
            if (keys.isEmpty()) {
                return null;
            }
            EntityKey first = keys.get(0);
            if (tick < first.tick()) {
                return null;
            }
            EntityKey last = keys.get(keys.size() - 1);
            if (tick >= last.tick() || keys.size() == 1) {
                return last.sample();
            }
            int lo = 0;
            int hi = keys.size() - 1;
            while (lo + 1 < hi) {
                int mid = (lo + hi) >>> 1;
                if (keys.get(mid).tick() <= tick) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            EntityKey a = keys.get(lo);
            EntityKey b = keys.get(hi);
            double span = b.tick() - a.tick();
            double u = span <= 0.0 ? 1.0 : (tick - a.tick()) / span;
            return new EntitySample(
                    a.x() + (b.x() - a.x()) * u,
                    a.y() + (b.y() - a.y()) * u,
                    a.z() + (b.z() - a.z()) * u,
                    (float) (a.yaw() + (b.yaw() - a.yaw()) * u),
                    (float) (a.pitch() + (b.pitch() - a.pitch()) * u));
        }

        public JsonObject toJson() {
            JsonObject object = new JsonObject();
            object.addProperty("uuid", uuid.toString());
            object.addProperty("type", type);
            JsonArray keyArray = new JsonArray();
            for (EntityKey key : keys) {
                JsonArray values = new JsonArray();
                values.add(key.tick());
                values.add(key.x());
                values.add(key.y());
                values.add(key.z());
                values.add(key.yaw());
                values.add(key.pitch());
                keyArray.add(values);
            }
            object.add("keys", keyArray);
            return object;
        }

        public static EntityTrack fromJson(JsonObject object) {
            UUID uuid;
            try {
                uuid = UUID.fromString(CameraKeyframe.requiredString(object, "uuid"));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Invalid world clip entity UUID", exception);
            }
            EntityTrack track = new EntityTrack(uuid, CameraKeyframe.optionalString(object, "type", ""));
            for (JsonElement element : optionalArray(object, "keys")) {
                if (!element.isJsonArray()) {
                    throw new IllegalArgumentException("Entity key must be an array");
                }
                JsonArray values = element.getAsJsonArray();
                if (values.size() < 6) {
                    throw new IllegalArgumentException("Entity key must have 6 values");
                }
                EntityKey key = new EntityKey(values.get(0).getAsInt(), values.get(1).getAsDouble(),
                        values.get(2).getAsDouble(), values.get(3).getAsDouble(),
                        values.get(4).getAsFloat(), values.get(5).getAsFloat());
                track.addKey(key.tick(), key.sample());
            }
            return track;
        }
    }

    public record BlockChange(int tick, int x, int y, int z, int oldStateId, int newStateId) {
        public BlockChange {
            if (tick < 0) {
                throw new IllegalArgumentException("Block change tick must be >= 0");
            }
        }
    }

    public record BlockPosKey(int x, int y, int z) {
    }

    private final String name;
    private int durationTicks;
    private final Map<UUID, EntityTrack> entities = new LinkedHashMap<>();
    private final List<BlockChange> blocks = new ArrayList<>();
    private int entityKeyCount;

    public WorldClip(String name) {
        this.name = name == null ? "" : name;
    }

    public String name() {
        return name;
    }

    public WorldClip withName(String newName) {
        WorldClip copy = new WorldClip(newName);
        copy.durationTicks = durationTicks;
        copy.entities.putAll(entities);
        copy.blocks.addAll(blocks);
        copy.entityKeyCount = entityKeyCount;
        return copy;
    }

    public int durationTicks() {
        return durationTicks;
    }

    public double durationSeconds() {
        return durationTicks / TICK_RATE;
    }

    public void setDurationTicks(int durationTicks) {
        this.durationTicks = Math.max(0, durationTicks);
    }

    public List<EntityTrack> entities() {
        return Collections.unmodifiableList(new ArrayList<>(entities.values()));
    }

    public EntityTrack entity(UUID uuid) {
        return entities.get(uuid);
    }

    public List<BlockChange> blockChanges() {
        return Collections.unmodifiableList(blocks);
    }

    public boolean recordEntity(int tick, UUID uuid, String type, EntitySample sample) {
        if (uuid == null || sample == null || tick < 0) {
            return false;
        }
        EntityTrack track = entities.get(uuid);
        if (track == null) {
            if (entities.size() >= MAX_ENTITIES) {
                return false;
            }
            track = new EntityTrack(uuid, type);
            entities.put(uuid, track);
        }
        int before = track.keys().size();
        if (!track.addKey(tick, sample)) {
            return false;
        }
        entityKeyCount += track.keys().size() - before;
        durationTicks = Math.max(durationTicks, tick);
        return true;
    }

    public boolean recordBlockChange(int tick, int x, int y, int z, int oldStateId, int newStateId) {
        if (tick < 0 || oldStateId == newStateId || blocks.size() >= MAX_BLOCK_CHANGES) {
            return false;
        }
        blocks.add(new BlockChange(tick, x, y, z, oldStateId, newStateId));
        durationTicks = Math.max(durationTicks, tick);
        return true;
    }

    public EntitySample sampleEntity(UUID uuid, double tick) {
        EntityTrack track = entities.get(uuid);
        return track == null ? null : track.sampleAt(tick);
    }

    public int entityKeyCount() {
        return entityKeyCount;
    }

    public int blockChangeCount() {
        return blocks.size();
    }

    /** Latest block state id at a position at {@code tick}, or -1 when the position is untracked. */
    public int blockStateAt(int x, int y, int z, double tick) {
        BlockChange first = null;
        BlockChange latest = null;
        for (BlockChange change : blocks) {
            if (change.x() != x || change.y() != y || change.z() != z) {
                continue;
            }
            if (first == null) {
                first = change;
            }
            if (change.tick() <= tick + 1e-9) {
                latest = change;
            }
        }
        if (first == null) {
            return -1;
        }
        return latest == null ? first.oldStateId() : latest.newStateId();
    }

    /** Initial (pre-timeline) state id of every block position touched by a block change. */
    public Map<BlockPosKey, Integer> initialBlockStates() {
        LinkedHashMap<BlockPosKey, Integer> initial = new LinkedHashMap<>();
        List<BlockChange> sorted = new ArrayList<>(blocks);
        sorted.sort(Comparator.comparingInt(BlockChange::tick));
        for (BlockChange change : sorted) {
            BlockPosKey key = new BlockPosKey(change.x(), change.y(), change.z());
            initial.putIfAbsent(key, change.oldStateId());
        }
        return initial;
    }

    public List<BlockPosKey> trackedBlockPositions() {
        LinkedHashMap<BlockPosKey, Boolean> positions = new LinkedHashMap<>();
        for (BlockChange change : blocks) {
            positions.put(new BlockPosKey(change.x(), change.y(), change.z()), Boolean.TRUE);
        }
        return new ArrayList<>(positions.keySet());
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("name", name);
        root.addProperty("tickRate", TICK_RATE);
        root.addProperty("durationTicks", durationTicks);
        JsonArray entityArray = new JsonArray();
        for (EntityTrack track : entities.values()) {
            entityArray.add(track.toJson());
        }
        root.add("entities", entityArray);
        JsonArray blockArray = new JsonArray();
        for (BlockChange change : blocks) {
            JsonArray values = new JsonArray();
            values.add(change.tick());
            values.add(change.x());
            values.add(change.y());
            values.add(change.z());
            values.add(change.oldStateId());
            values.add(change.newStateId());
            blockArray.add(values);
        }
        root.add("blocks", blockArray);
        return root;
    }

    public static WorldClip fromJson(JsonObject root) {
        if (root == null) {
            throw new IllegalArgumentException("World clip root must be an object");
        }
        WorldClip clip = new WorldClip(CameraKeyframe.optionalString(root, "name", "clip"));
        clip.durationTicks = Math.max(0, (int) CameraKeyframe.optionalNumber(root, "durationTicks", 0.0));
        for (JsonElement element : optionalArray(root, "entities")) {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("World clip entity track must be an object");
            }
            EntityTrack track = EntityTrack.fromJson(element.getAsJsonObject());
            if (clip.entities.size() >= MAX_ENTITIES) {
                throw new IllegalArgumentException("World clip exceeds " + MAX_ENTITIES + " entities");
            }
            clip.entities.put(track.uuid(), track);
            clip.entityKeyCount += track.keys().size();
            if (clip.entityKeyCount > MAX_ENTITY_KEYS) {
                throw new IllegalArgumentException("World clip exceeds " + MAX_ENTITY_KEYS + " entity keys");
            }
        }
        for (JsonElement element : optionalArray(root, "blocks")) {
            if (!element.isJsonArray()) {
                throw new IllegalArgumentException("World clip block change must be an array");
            }
            JsonArray values = element.getAsJsonArray();
            if (values.size() < 6) {
                throw new IllegalArgumentException("World clip block change must have 6 values");
            }
            if (clip.blocks.size() >= MAX_BLOCK_CHANGES) {
                throw new IllegalArgumentException("World clip exceeds " + MAX_BLOCK_CHANGES + " block changes");
            }
            clip.blocks.add(new BlockChange(values.get(0).getAsInt(), values.get(1).getAsInt(),
                    values.get(2).getAsInt(), values.get(3).getAsInt(), values.get(4).getAsInt(),
                    values.get(5).getAsInt()));
        }
        clip.blocks.sort(Comparator.comparingInt(BlockChange::tick));
        return clip;
    }

    private static JsonArray optionalArray(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return new JsonArray();
        }
        if (!root.get(key).isJsonArray()) {
            throw new IllegalArgumentException(key + " must be an array");
        }
        return root.getAsJsonArray(key);
    }
}
