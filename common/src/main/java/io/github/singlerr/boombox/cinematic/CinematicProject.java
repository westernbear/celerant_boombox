package io.github.singlerr.boombox.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A saved cinematic project: named camera tracks with shot cutting/blending, layered VRM
 * expression keys, subtitles, markers, an audio bed and render settings.
 *
 * <p>The root {@code cameraKeys}/{@code expressionKeys} fields remain compatible with 1.0
 * projects. The root camera track is always named {@value #MAIN_CAMERA}.</p>
 */
public final class CinematicProject {
    public static final int MAX_KEYS = 10_000;
    public static final int MAX_CAMERAS = 32;
    public static final int MAX_SHOTS = 1_000;
    public static final int MAX_SUBTITLES = 2_000;
    public static final int MAX_MARKERS = 1_000;
    public static final int MAX_EXPRESSIONS = 10_000;
    public static final int MAX_RAGDOLLS = 1_000;
    public static final int MAX_SEQUENCES = 32;
    public static final int MAX_TAKES = 256;
    public static final int MAX_NESTING_DEPTH = 4;
    public static final double DEFAULT_FPS = 60.0;
    public static final double MIN_FPS = 1.0;
    public static final double MAX_FPS = 240.0;
    public static final double MIN_TIME_SCALE = 0.1;
    public static final double MAX_TIME_SCALE = 4.0;
    public static final String MAIN_CAMERA = "main";
    public static final Pattern VALID_CAMERA_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");

    private String name;
    private double fps = DEFAULT_FPS;
    private double timeScale = 1.0;
    private String avatarPath;
    private float avatarScale = 1.0F;
    private String worldClip;
    private final CameraTrack mainCamera = new CameraTrack(MAIN_CAMERA);
    private float cameraGaze = 0.0F;
    private final Map<String, CameraTrack> extraCameras = new LinkedHashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<ExpressionKeyframe> expressionKeys = new ArrayList<>();
    private final List<PoseKeyframe> poseKeys = new ArrayList<>();
    private final List<RagdollKeyframe> ragdollKeys = new ArrayList<>();
    private final Map<String, IkTarget> ikTargets = new LinkedHashMap<>();
    private final List<FocusKeyframe> focusKeys = new ArrayList<>();
    private final List<HitKeyframe> hits = new ArrayList<>();
    private final List<SpeedKeyframe> speedKeys = new ArrayList<>();
    private final List<Subsequence> subsequences = new ArrayList<>();
    private final List<TakeCue> takes = new ArrayList<>();
    private final List<SubtitleCue> subtitles = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private AudioTrack audioTrack;
    private final RenderSettings renderSettings = new RenderSettings();

    public CinematicProject(String name) {
        this.name = name == null ? "" : name;
    }

    public static boolean isValidCameraName(String name) {
        return name != null && VALID_CAMERA_NAME.matcher(name).matches();
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public double fps() {
        return fps;
    }

    public void setFps(double fps) {
        if (!Double.isFinite(fps) || fps < MIN_FPS || fps > MAX_FPS) {
            throw new IllegalArgumentException("fps must be within 1..240");
        }
        this.fps = fps;
    }

    public double timeScale() {
        return timeScale;
    }

    public void setTimeScale(double timeScale) {
        if (!Double.isFinite(timeScale) || timeScale < MIN_TIME_SCALE || timeScale > MAX_TIME_SCALE) {
            throw new IllegalArgumentException("Time scale must be within 0.1..4.0");
        }
        this.timeScale = timeScale;
    }

    public String avatarPath() {
        return avatarPath;
    }

    public float avatarScale() {
        return avatarScale;
    }

    public void setAvatarMetadata(String avatarPath, float avatarScale) {
        this.avatarPath = avatarPath;
        this.avatarScale = Float.isFinite(avatarScale) && avatarScale > 0.0F ? avatarScale : 1.0F;
    }

    public String worldClip() {
        return worldClip;
    }

    public void setWorldClip(String worldClip) {
        this.worldClip = worldClip == null || worldClip.isBlank() ? null : worldClip.trim();
    }

    // ---- cameras ----

    public CameraTrack mainCamera() {
        return mainCamera;
    }

    public List<CameraTrack> cameras() {
        List<CameraTrack> all = new ArrayList<>();
        all.add(mainCamera);
        all.addAll(extraCameras.values());
        return Collections.unmodifiableList(all);
    }

    public List<CameraTrack> extraCameras() {
        return Collections.unmodifiableList(new ArrayList<>(extraCameras.values()));
    }

    public List<String> cameraNames() {
        List<String> names = new ArrayList<>();
        names.add(MAIN_CAMERA);
        names.addAll(extraCameras.keySet());
        return Collections.unmodifiableList(names);
    }

    public CameraTrack camera(String cameraName) {
        if (cameraName == null || MAIN_CAMERA.equals(cameraName)) {
            return mainCamera;
        }
        return extraCameras.get(cameraName);
    }

    public CameraTrack requireCamera(String cameraName) {
        CameraTrack track = camera(cameraName);
        if (track == null) {
            throw new IllegalArgumentException("Unknown camera '" + cameraName + "' (have "
                    + String.join(", ", cameraNames()) + ")");
        }
        return track;
    }

    public CameraTrack addCamera(String cameraName) {
        if (!isValidCameraName(cameraName)) {
            throw new IllegalArgumentException("Invalid camera name (use 1-32 letters, digits, '_' or '-'): "
                    + cameraName);
        }
        if (MAIN_CAMERA.equals(cameraName) || extraCameras.containsKey(cameraName)) {
            throw new IllegalArgumentException("Camera already exists: " + cameraName);
        }
        if (extraCameras.size() + 1 >= MAX_CAMERAS) {
            throw new IllegalStateException("Too many cameras (max " + MAX_CAMERAS + ")");
        }
        CameraTrack track = new CameraTrack(cameraName);
        extraCameras.put(cameraName, track);
        return track;
    }

    public CameraTrack removeCamera(String cameraName) {
        if (cameraName == null || MAIN_CAMERA.equals(cameraName)) {
            throw new IllegalArgumentException("The main camera cannot be removed");
        }
        CameraTrack track = extraCameras.get(cameraName);
        if (track == null) {
            throw new IllegalArgumentException("Unknown camera '" + cameraName + "'");
        }
        for (Shot shot : shots) {
            if (cameraName.equals(shot.camera())) {
                throw new IllegalStateException("Camera '" + cameraName + "' is used by a shot; remove the shot first");
            }
        }
        extraCameras.remove(cameraName);
        return track;
    }

    public List<CameraKeyframe> cameraKeys() {
        return mainCamera.keys();
    }

    public List<CameraKeyframe> cameraKeys(String cameraName) {
        return requireCamera(cameraName).keys();
    }

    public void addCameraKey(CameraKeyframe keyframe) {
        mainCamera.addKey(keyframe, MAX_KEYS);
    }

    public void addCameraKey(String cameraName, CameraKeyframe keyframe) {
        requireCamera(cameraName).addKey(keyframe, MAX_KEYS);
    }

    /** Replaces a main-camera key, keeps the list sorted by time, and returns its new index. */
    public int replaceCameraKey(int index, CameraKeyframe keyframe) {
        return mainCamera.replaceKey(index, keyframe);
    }

    public int replaceCameraKey(String cameraName, int index, CameraKeyframe keyframe) {
        return requireCamera(cameraName).replaceKey(index, keyframe);
    }

    public CameraKeyframe removeCameraKey(int index) {
        return mainCamera.removeKey(index);
    }

    public CameraKeyframe removeCameraKey(String cameraName, int index) {
        return requireCamera(cameraName).removeKey(index);
    }

    // ---- shots ----

    public List<Shot> shots() {
        return Collections.unmodifiableList(shots);
    }

    public void addShot(Shot shot) {
        if (shot == null) {
            throw new IllegalArgumentException("Shot must not be null");
        }
        if (shots.size() >= MAX_SHOTS) {
            throw new IllegalStateException("Too many shots (max " + MAX_SHOTS + ")");
        }
        requireCamera(shot.camera());
        shots.add(shot);
        shots.sort(Comparator.comparingDouble(Shot::start).thenComparingDouble(Shot::end));
    }

    public int replaceShot(int index, Shot shot) {
        if (shot == null) {
            throw new IllegalArgumentException("Shot must not be null");
        }
        requireCamera(shot.camera());
        shots.set(index, shot);
        shots.sort(Comparator.comparingDouble(Shot::start).thenComparingDouble(Shot::end));
        for (int i = 0; i < shots.size(); i++) {
            if (shots.get(i) == shot) {
                return i;
            }
        }
        return index;
    }

    public Shot removeShot(int index) {
        return shots.remove(index);
    }

    public void clearShots() {
        shots.clear();
    }

    /** Index of the shot that drives the camera at {@code time}, or -1 when no shots exist. */
    public int activeShotIndex(double time) {
        if (shots.isEmpty()) {
            return -1;
        }
        int active = 0;
        for (int i = 0; i < shots.size(); i++) {
            if (shots.get(i).start() <= time + 1e-9) {
                active = i;
            } else {
                break;
            }
        }
        return active;
    }

    // ---- expressions ----

    public List<ExpressionKeyframe> expressionKeys() {
        return Collections.unmodifiableList(expressionKeys);
    }

    public void addExpressionKey(ExpressionKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Expression key must not be null");
        }
        if (expressionKeys.size() >= MAX_EXPRESSIONS) {
            throw new IllegalStateException("Too many expression keys");
        }
        expressionKeys.add(keyframe);
        expressionKeys.sort(Comparator.comparingDouble(ExpressionKeyframe::time));
    }

    public void addExpressionKeys(List<ExpressionKeyframe> keys) {
        if (keys == null) {
            return;
        }
        for (ExpressionKeyframe key : keys) {
            addExpressionKey(key);
        }
    }

    /** Replaces an expression key, keeps the list sorted by time, and returns its new index. */
    public int replaceExpressionKey(int index, ExpressionKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Keyframe must not be null");
        }
        expressionKeys.set(index, keyframe);
        expressionKeys.sort(Comparator.comparingDouble(ExpressionKeyframe::time));
        for (int i = 0; i < expressionKeys.size(); i++) {
            if (expressionKeys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    public ExpressionKeyframe removeExpressionKey(int index) {
        return expressionKeys.remove(index);
    }

    // ---- body poses / depth-of-field focus ----

    public List<PoseKeyframe> poseKeys() {
        return Collections.unmodifiableList(poseKeys);
    }

    public void addPoseKey(PoseKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Pose key must not be null");
        }
        if (poseKeys.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many pose keys");
        }
        poseKeys.add(keyframe);
        poseKeys.sort(Comparator.comparingDouble(PoseKeyframe::time));
    }

    public int replacePoseKey(int index, PoseKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Pose key must not be null");
        }
        poseKeys.set(index, keyframe);
        poseKeys.sort(Comparator.comparingDouble(PoseKeyframe::time));
        for (int i = 0; i < poseKeys.size(); i++) {
            if (poseKeys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    public PoseKeyframe removePoseKey(int index) {
        return poseKeys.remove(index);
    }

    public void clearPoseKeys() {
        poseKeys.clear();
    }

    public PoseState poseStateAt(double time) {
        PoseState pose = PoseLibrary.sample(poseKeys, time);
        PoseState ragdoll = RagdollLibrary.sample(ragdollKeys, time);
        PoseState combined = mergePose(pose, ragdoll);
        for (Subsequence sequence : subsequences) {
            if (!sequence.activeAt(time)) {
                continue;
            }
            PoseState child = sequence.project().poseStateAt(sequence.localTime(time));
            combined = mergePose(combined, child);
        }
        return combined;
    }

    private static PoseState mergePose(PoseState a, PoseState b) {
        if (a == null || a.isEmpty()) {
            return b == null ? PoseState.EMPTY : b;
        }
        if (b == null || b.isEmpty()) {
            return a;
        }
        LinkedHashMap<String, float[]> mergedBones = mergeVectors(a.bones(), b.bones());
        LinkedHashMap<String, float[]> mergedTranslations = mergeVectors(a.translations(), b.translations());
        return new PoseState(mergedBones, mergedTranslations, Math.max(a.weight(), b.weight()));
    }

    private static LinkedHashMap<String, float[]> mergeVectors(Map<String, float[]> a, Map<String, float[]> b) {
        LinkedHashMap<String, float[]> merged = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> entry : a.entrySet()) {
            merged.put(entry.getKey(), entry.getValue().clone());
        }
        for (Map.Entry<String, float[]> entry : b.entrySet()) {
            float[] existing = merged.get(entry.getKey());
            if (existing == null) {
                merged.put(entry.getKey(), entry.getValue().clone());
            } else {
                existing[0] += entry.getValue()[0];
                existing[1] += entry.getValue()[1];
                existing[2] += entry.getValue()[2];
            }
        }
        return merged;
    }

    // ---- procedural ragdoll authoring ----

    public List<RagdollKeyframe> ragdollKeys() {
        return Collections.unmodifiableList(ragdollKeys);
    }

    public void addRagdollKey(RagdollKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Ragdoll key must not be null");
        }
        if (ragdollKeys.size() >= MAX_RAGDOLLS) {
            throw new IllegalStateException("Too many ragdoll keys (max " + MAX_RAGDOLLS + ")");
        }
        ragdollKeys.add(keyframe);
        ragdollKeys.sort(Comparator.comparingDouble(RagdollKeyframe::time));
    }

    public RagdollKeyframe removeRagdollKey(int index) {
        return ragdollKeys.remove(index);
    }

    public void clearRagdollKeys() {
        ragdollKeys.clear();
    }

    // ---- world-space two-bone IK targets ----

    public List<IkTarget> ikTargets() {
        return Collections.unmodifiableList(new ArrayList<>(ikTargets.values()));
    }

    public IkTarget ikTarget(String chain) {
        return ikTargets.get(chain);
    }

    public void setIkTarget(IkTarget target) {
        if (target == null) {
            throw new IllegalArgumentException("IK target must not be null");
        }
        ikTargets.put(target.chain(), target);
    }

    public IkTarget removeIkTarget(String chain) {
        return ikTargets.remove(chain);
    }

    public void clearIkTargets() {
        ikTargets.clear();
    }

    public boolean hasIkTargets() {
        return !ikTargets.isEmpty();
    }

    // ---- nested subsequences ----

    public List<Subsequence> subsequences() {
        return Collections.unmodifiableList(subsequences);
    }

    public int maxNestingDepth() {
        int depth = 0;
        for (Subsequence sequence : subsequences) {
            depth = Math.max(depth, 1 + sequence.project().maxNestingDepth());
        }
        return Math.min(depth, MAX_NESTING_DEPTH + 1);
    }

    public void addSubsequence(Subsequence sequence) {
        if (sequence == null) {
            throw new IllegalArgumentException("Subsequence must not be null");
        }
        if (subsequences.size() >= MAX_SEQUENCES) {
            throw new IllegalStateException("Too many subsequences (max " + MAX_SEQUENCES + ")");
        }
        if (sequence.project().maxNestingDepth() + 1 > MAX_NESTING_DEPTH) {
            throw new IllegalStateException("Subsequence nesting exceeds " + MAX_NESTING_DEPTH + " levels");
        }
        subsequences.add(sequence);
        subsequences.sort(Comparator.comparingDouble(Subsequence::start));
    }

    public Subsequence removeSubsequence(int index) {
        return subsequences.remove(index);
    }

    public void clearSubsequences() {
        subsequences.clear();
    }

    /** Weight of the procedural head/neck aim-IK layer that turns the avatar toward the camera. */
    public float cameraGaze() {
        return cameraGaze;
    }

    public void setCameraGaze(float weight) {
        if (!Float.isFinite(weight) || weight < 0.0F || weight > 1.0F) {
            throw new IllegalArgumentException("Camera gaze weight must be within 0..1");
        }
        this.cameraGaze = weight;
    }

    public List<FocusKeyframe> focusKeys() {
        return Collections.unmodifiableList(focusKeys);
    }

    public void addFocusKey(FocusKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Focus key must not be null");
        }
        if (focusKeys.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many focus keys");
        }
        focusKeys.add(keyframe);
        focusKeys.sort(Comparator.comparingDouble(FocusKeyframe::time));
    }

    public int replaceFocusKey(int index, FocusKeyframe keyframe) {
        if (keyframe == null) {
            throw new IllegalArgumentException("Focus key must not be null");
        }
        focusKeys.set(index, keyframe);
        focusKeys.sort(Comparator.comparingDouble(FocusKeyframe::time));
        for (int i = 0; i < focusKeys.size(); i++) {
            if (focusKeys.get(i) == keyframe) {
                return i;
            }
        }
        return index;
    }

    public FocusKeyframe removeFocusKey(int index) {
        return focusKeys.remove(index);
    }

    public void clearFocusKeys() {
        focusKeys.clear();
    }

    /**
     * Samples the focus track with per-segment easing (distance, in-focus range and blur radius).
     * Returns {@link FocusState#DISABLED} when no focus keys exist.
     */
    public FocusState focusAt(double time) {
        FocusState result = sampleOwnFocus(time);
        for (Subsequence sequence : subsequences) {
            if (!sequence.activeAt(time)) {
                continue;
            }
            CinematicProject child = sequence.project();
            if (!child.focusKeys.isEmpty() || child.hasSubsequenceFocus()) {
                FocusState childFocus = child.focusAt(sequence.localTime(time));
                if (childFocus.enabled() || !child.reachableFocusKeys().isEmpty()) {
                    result = childFocus;
                }
            }
        }
        return result;
    }

    private boolean hasSubsequenceFocus() {
        for (Subsequence sequence : subsequences) {
            if (!sequence.project().reachableFocusKeys().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private List<FocusKeyframe> reachableFocusKeys() {
        if (!focusKeys.isEmpty()) {
            return focusKeys;
        }
        for (Subsequence sequence : subsequences) {
            List<FocusKeyframe> child = sequence.project().reachableFocusKeys();
            if (!child.isEmpty()) {
                return child;
            }
        }
        return List.of();
    }

    private FocusState sampleOwnFocus(double time) {
        if (focusKeys.isEmpty()) {
            return FocusState.DISABLED;
        }
        FocusKeyframe first = focusKeys.get(0);
        if (focusKeys.size() == 1 || time <= first.time()) {
            return new FocusState(first.distance(), first.range(), first.blur());
        }
        FocusKeyframe last = focusKeys.get(focusKeys.size() - 1);
        if (time >= last.time()) {
            return new FocusState(last.distance(), last.range(), last.blur());
        }
        int index = 0;
        while (index + 1 < focusKeys.size() && focusKeys.get(index + 1).time() <= time) {
            index++;
        }
        FocusKeyframe a = focusKeys.get(index);
        FocusKeyframe b = focusKeys.get(index + 1);
        double span = b.time() - a.time();
        double u = span <= 0.0 ? 1.0 : a.easing().apply((time - a.time()) / span);
        double distance = a.distance() + (b.distance() - a.distance()) * u;
        double range = a.range() + (b.range() - a.range()) * u;
        float blur = (float) (a.blur() + (b.blur() - a.blur()) * u);
        return new FocusState(distance, range, blur);
    }

    public boolean hasDepthOfField() {
        for (FocusKeyframe key : focusKeys) {
            if (key.blur() > 0.001F) {
                return true;
            }
        }
        return false;
    }

    // ---- impact hits / world speed ----

    public List<HitKeyframe> hits() {
        return Collections.unmodifiableList(hits);
    }

    public void addHit(HitKeyframe hit) {
        if (hit == null) {
            throw new IllegalArgumentException("Hit must not be null");
        }
        if (hits.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many hits");
        }
        hits.add(hit);
        hits.sort(Comparator.comparingDouble(HitKeyframe::time));
    }

    public HitKeyframe removeHit(int index) {
        return hits.remove(index);
    }

    public void clearHits() {
        hits.clear();
    }

    /** What is left of the strongest hit of a kind. */
    public float hitAt(HitKeyframe.Kind kind, double time) {
        float strongest = 0.0F;
        for (HitKeyframe hit : hits) {
            if (hit.kind() == kind) {
                strongest = Math.max(strongest, hit.at(time));
            }
        }
        return strongest;
    }

    public List<SpeedKeyframe> speedKeys() {
        return Collections.unmodifiableList(speedKeys);
    }

    public void addSpeedKey(SpeedKeyframe key) {
        if (key == null) {
            throw new IllegalArgumentException("Speed key must not be null");
        }
        if (speedKeys.size() >= MAX_KEYS) {
            throw new IllegalStateException("Too many speed keys");
        }
        speedKeys.add(key);
        speedKeys.sort(Comparator.comparingDouble(SpeedKeyframe::time));
    }

    public void clearSpeedKeys() {
        speedKeys.clear();
    }

    /** How fast the world runs. It starts at 1 unless the first key sits at zero. */
    public double worldSpeedAt(double time) {
        double speed = 1.0;
        double from = 0.0;
        for (SpeedKeyframe key : speedKeys) {
            if (key.time() > time) {
                return speed + (key.speed() - speed) * (time - from) / (key.time() - from);
            }
            speed = key.speed();
            from = key.time();
        }
        return speed;
    }

    // ---- recorded body takes ----

    /** One moment of a take. */
    public record TakeMoment(String take, double time) {
    }

    public List<TakeCue> takes() {
        return Collections.unmodifiableList(takes);
    }

    public void addTake(TakeCue cue) {
        if (cue == null) {
            throw new IllegalArgumentException("Take must not be null");
        }
        if (takes.size() >= MAX_TAKES) {
            throw new IllegalStateException("Too many takes (max " + MAX_TAKES + ")");
        }
        takes.add(cue);
        takes.sort(Comparator.comparingDouble(TakeCue::start));
    }

    public TakeCue removeTake(int index) {
        return takes.remove(index);
    }

    public void clearTakes() {
        takes.clear();
    }

    /** Every take this project and its nested sequences play. */
    public Set<String> takeNames() {
        Set<String> names = new LinkedHashSet<>();
        takes.forEach(cue -> names.add(cue.name()));
        subsequences.forEach(sequence -> names.addAll(sequence.project().takeNames()));
        return names;
    }

    /** The take that moves the body at {@code time}, or null. The one that started last wins, and nested ones go on top. */
    public TakeMoment takeAt(double time) {
        TakeMoment found = null;
        for (TakeCue cue : takes) {
            if (time >= cue.start() && time <= cue.end()) {
                found = new TakeMoment(cue.name(), time - cue.start());
            }
        }
        for (Subsequence sequence : subsequences) {
            TakeMoment nested = sequence.activeAt(time) ? sequence.project().takeAt(sequence.localTime(time)) : null;
            found = nested == null ? found : nested;
        }
        return found;
    }

    // ---- subtitles / markers / audio / render settings ----

    public List<SubtitleCue> subtitles() {
        return Collections.unmodifiableList(subtitles);
    }

    public void addSubtitle(SubtitleCue cue) {
        if (cue == null) {
            throw new IllegalArgumentException("Subtitle cue must not be null");
        }
        if (subtitles.size() >= MAX_SUBTITLES) {
            throw new IllegalStateException("Too many subtitles (max " + MAX_SUBTITLES + ")");
        }
        subtitles.add(cue);
        subtitles.sort(Comparator.comparingDouble(SubtitleCue::start));
    }

    public SubtitleCue removeSubtitle(int index) {
        return subtitles.remove(index);
    }

    public void clearSubtitles() {
        subtitles.clear();
    }

    public List<Marker> markers() {
        return Collections.unmodifiableList(markers);
    }

    public void addMarker(Marker marker) {
        if (marker == null) {
            throw new IllegalArgumentException("Marker must not be null");
        }
        if (markers.size() >= MAX_MARKERS) {
            throw new IllegalStateException("Too many markers (max " + MAX_MARKERS + ")");
        }
        markers.add(marker);
        markers.sort(Comparator.comparingDouble(Marker::time));
    }

    public Marker removeMarker(int index) {
        return markers.remove(index);
    }

    public void clearMarkers() {
        markers.clear();
    }

    public AudioTrack audioTrack() {
        return audioTrack;
    }

    public void setAudioTrack(AudioTrack audioTrack) {
        this.audioTrack = audioTrack;
    }

    public RenderSettings renderSettings() {
        return renderSettings;
    }

    public void setRenderSettings(RenderSettings settings) {
        renderSettings.copyFrom(settings);
    }

    // ---- evaluation ----

    /** Last keyframe time of any track; zero when the project is empty. */
    public double duration() {
        double duration = 0.0;
        duration = Math.max(duration, mainCamera.duration());
        for (CameraTrack track : extraCameras.values()) {
            duration = Math.max(duration, track.duration());
        }
        for (Shot shot : shots) {
            duration = Math.max(duration, shot.end());
        }
        for (ExpressionKeyframe key : expressionKeys) {
            duration = Math.max(duration, key.endTime());
        }
        for (PoseKeyframe key : poseKeys) {
            duration = Math.max(duration, key.endTime());
        }
        for (RagdollKeyframe key : ragdollKeys) {
            duration = Math.max(duration, key.endTime());
        }
        for (FocusKeyframe key : focusKeys) {
            duration = Math.max(duration, key.time());
        }
        for (HitKeyframe hit : hits) {
            duration = Math.max(duration, hit.time());
        }
        for (SpeedKeyframe key : speedKeys) {
            duration = Math.max(duration, key.time());
        }
        for (Subsequence sequence : subsequences) {
            duration = Math.max(duration, sequence.endTime());
        }
        for (TakeCue cue : takes) {
            duration = Math.max(duration, cue.end());
        }
        for (SubtitleCue cue : subtitles) {
            duration = Math.max(duration, cue.end());
        }
        for (Marker marker : markers) {
            duration = Math.max(duration, marker.time());
        }
        // The audio bed does not extend the visual timeline; exports trim audio to the clip length.
        return duration;
    }

    public boolean hasCameraContent() {
        return sampleCamera(0.0).isPresent();
    }

    public Optional<CameraSample> sampleCamera(double time) {
        return sampleCamera(time, null);
    }

    /**
     * Samples the camera at {@code time}. Named shots select and blend camera tracks; with no
     * shots the main camera drives the whole timeline. {@code anchor} feeds follow/look-at
     * modifiers and may be null (for example in tests or when no player is in a world).
     */
    public Optional<CameraSample> sampleCamera(double time, PlayerAnchor anchor) {
        return sampleCamera(time, anchor, TargetProvider.anchored(anchor), null);
    }

    /** Samples with a target resolver (entity/nearest/type targets) and optional damping state. */
    public Optional<CameraSample> sampleCamera(double time, PlayerAnchor anchor, TargetProvider provider,
            CameraRigState rigState) {
        Optional<CameraSample> result = sampleOwnCamera(time, anchor, provider, rigState);
        for (Subsequence sequence : subsequences) {
            if (!sequence.camera() || !sequence.activeAt(time)) {
                continue;
            }
            Optional<CameraSample> child = sequence.project().sampleCamera(sequence.localTime(time), anchor,
                    provider, rigState);
            if (child.isPresent()) {
                result = child;
            }
        }
        return result;
    }

    private Optional<CameraSample> sampleOwnCamera(double time, PlayerAnchor anchor, TargetProvider provider,
            CameraRigState rigState) {
        if (shots.isEmpty()) {
            return mainCamera.sample(time, anchor, time, provider, rigState);
        }
        int active = activeShotIndex(time);
        Shot shot = shots.get(active);
        CameraTrack track = camera(shot.camera());
        if (track == null) {
            track = mainCamera;
        }
        Optional<CameraSample> activeSample = track.sample(time, anchor, Math.max(0.0, time - shot.start()),
                provider, rigState);
        if (active <= 0 || shot.blendIn() <= 0.0 || time >= shot.start() + shot.blendIn()) {
            return activeSample;
        }
        Shot previous = shots.get(active - 1);
        CameraTrack previousTrack = camera(previous.camera());
        if (previousTrack == null) {
            previousTrack = mainCamera;
        }
        Optional<CameraSample> previousSample = previousTrack.sample(time, anchor,
                Math.max(0.0, time - previous.start()), provider, rigState);
        if (activeSample.isEmpty() || previousSample.isEmpty()) {
            return activeSample.isPresent() ? activeSample : previousSample;
        }
        double u = shot.blendEasing().apply((time - shot.start()) / shot.blendIn());
        return Optional.of(blend(previousSample.get(), activeSample.get(), u));
    }

    private static CameraSample blend(CameraSample a, CameraSample b, double u) {
        double x = a.x() + (b.x() - a.x()) * u;
        double y = a.y() + (b.y() - a.y()) * u;
        double z = a.z() + (b.z() - a.z()) * u;
        float yaw = wrapDegrees((float) (a.yaw() + wrapDegrees(b.yaw() - a.yaw()) * u));
        float pitch = (float) (a.pitch() + (b.pitch() - a.pitch()) * u);
        float roll = (float) (a.roll() + (b.roll() - a.roll()) * u);
        float fov = (float) (a.fov() + (b.fov() - a.fov()) * u);
        return new CameraSample(x, y, z, yaw, pitch, roll, fov);
    }

    /** Latest expression key at or before {@code time} (legacy single-track semantics). */
    public Optional<ExpressionKeyframe> expressionAt(double time) {
        for (int i = expressionKeys.size() - 1; i >= 0; i--) {
            ExpressionKeyframe key = expressionKeys.get(i);
            if (key.time() <= time) {
                return Optional.of(key);
            }
        }
        return Optional.empty();
    }

    /**
     * Evaluates the layered expression mix at {@code time}: the latest legacy (untimed) key acts
     * as a baseline, and every timed key active at that moment contributes its faded weight.
     */
    public ExpressionState expressionStateAt(double time) {
        Map<String, Float> values = new LinkedHashMap<>();
        Map<String, Double> starts = new LinkedHashMap<>();

        ExpressionKeyframe baseline = null;
        for (int i = expressionKeys.size() - 1; i >= 0; i--) {
            ExpressionKeyframe key = expressionKeys.get(i);
            if (!key.timed() && key.time() <= time) {
                baseline = key;
                break;
            }
        }
        if (baseline != null && !baseline.clears()) {
            contribute(values, starts, baseline.name(), baseline.weight(), baseline.time());
        }
        for (ExpressionKeyframe key : expressionKeys) {
            if (!key.timed() || key.clears()) {
                continue;
            }
            if (key.time() > time + 1e-9) {
                continue;
            }
            float weight = key.effectiveWeight(time);
            if (weight > 0.0F) {
                contribute(values, starts, key.name(), weight, key.time());
            }
        }
        String dominantName = null;
        float dominantWeight = 0.0F;
        double dominantStart = -Double.MAX_VALUE;
        for (Map.Entry<String, Float> entry : values.entrySet()) {
            float weight = entry.getValue();
            double start = starts.getOrDefault(entry.getKey(), 0.0);
            if (weight > dominantWeight + 1e-6
                    || (Math.abs(weight - dominantWeight) <= 1e-6 && start >= dominantStart)) {
                dominantName = entry.getKey();
                dominantWeight = weight;
                dominantStart = start;
            }
        }
        return combineExpressionValues(time, values, starts, dominantName, dominantWeight);
    }

    private ExpressionState combineExpressionValues(double time, Map<String, Float> values, Map<String, Double> starts,
            String dominantName, float dominantWeight) {
        Map<String, Float> mergedValues = new LinkedHashMap<>(values);
        Map<String, Double> mergedStarts = new LinkedHashMap<>(starts);
        for (Subsequence sequence : subsequences) {
            if (!sequence.activeAt(time)) {
                continue;
            }
            ExpressionState child = sequence.project().expressionStateAt(sequence.localTime(time));
            for (Map.Entry<String, Float> entry : child.values().entrySet()) {
                float existing = mergedValues.getOrDefault(entry.getKey(), 0.0F);
                float next = Math.min(1.0F, existing + entry.getValue());
                mergedValues.put(entry.getKey(), next);
                mergedStarts.putIfAbsent(entry.getKey(), 0.0);
            }
        }
        String bestName = null;
        float bestWeight = 0.0F;
        for (Map.Entry<String, Float> entry : mergedValues.entrySet()) {
            if (entry.getValue() > bestWeight + 1e-6F) {
                bestName = entry.getKey();
                bestWeight = entry.getValue();
            }
        }
        if (mergedValues.size() == values.size() && mergedValues.entrySet().stream()
                .allMatch(entry -> entry.getValue().equals(values.get(entry.getKey())))) {
            return new ExpressionState(mergedValues, dominantName, dominantWeight);
        }
        return new ExpressionState(mergedValues, bestName, bestWeight);
    }

    private static void contribute(Map<String, Float> values, Map<String, Double> starts,
            String name, float weight, double start) {
        Float existing = values.get(name);
        if (existing == null) {
            values.put(name, Math.min(1.0F, weight));
            starts.put(name, start);
        } else {
            values.put(name, Math.min(1.0F, Math.max(existing, weight)));
            starts.put(name, Math.max(starts.getOrDefault(name, 0.0), start));
        }
    }

    public static float wrapDegrees(float value) {
        float wrapped = value % 360.0F;
        if (wrapped >= 180.0F) {
            wrapped -= 360.0F;
        }
        if (wrapped < -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }

    // ---- JSON ----

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("name", name);
        root.addProperty("fps", fps);
        if (Math.abs(timeScale - 1.0) > 1e-9) {
            root.addProperty("timeScale", timeScale);
        }
        if (cameraGaze > 0.001F) {
            root.addProperty("cameraGaze", cameraGaze);
        }
        if (avatarPath != null) {
            root.addProperty("avatarPath", avatarPath);
        }
        root.addProperty("avatarScale", avatarScale);
        if (worldClip != null) {
            root.addProperty("worldClip", worldClip);
        }

        JsonArray cameras = new JsonArray();
        for (CameraKeyframe key : mainCamera.keys()) {
            cameras.add(key.toJson());
        }
        root.add("cameraKeys", cameras);
        if (!mainCamera.modifiers().isDefault()) {
            root.add("cameraModifiers", mainCamera.modifiers().toJson());
        }

        if (!extraCameras.isEmpty()) {
            JsonArray extra = new JsonArray();
            for (CameraTrack track : extraCameras.values()) {
                JsonObject camera = new JsonObject();
                camera.addProperty("name", track.name());
                JsonArray keys = new JsonArray();
                for (CameraKeyframe key : track.keys()) {
                    keys.add(key.toJson());
                }
                camera.add("keys", keys);
                if (!track.modifiers().isDefault()) {
                    camera.add("modifiers", track.modifiers().toJson());
                }
                extra.add(camera);
            }
            root.add("cameras", extra);
        }

        JsonArray expressions = new JsonArray();
        for (ExpressionKeyframe key : expressionKeys) {
            expressions.add(key.toJson());
        }
        root.add("expressionKeys", expressions);

        if (!poseKeys.isEmpty()) {
            JsonArray poses = new JsonArray();
            for (PoseKeyframe key : poseKeys) {
                poses.add(key.toJson());
            }
            root.add("poseKeys", poses);
        }
        if (!ragdollKeys.isEmpty()) {
            JsonArray ragdolls = new JsonArray();
            for (RagdollKeyframe key : ragdollKeys) {
                ragdolls.add(key.toJson());
            }
            root.add("ragdollKeys", ragdolls);
        }
        if (!ikTargets.isEmpty()) {
            JsonArray ik = new JsonArray();
            for (IkTarget target : ikTargets.values()) {
                ik.add(target.toJson());
            }
            root.add("ikTargets", ik);
        }
        if (!subsequences.isEmpty()) {
            JsonArray sequences = new JsonArray();
            for (Subsequence sequence : subsequences) {
                sequences.add(sequence.toJson());
            }
            root.add("subsequences", sequences);
        }
        if (!takes.isEmpty()) {
            JsonArray takeArray = new JsonArray();
            for (TakeCue cue : takes) {
                takeArray.add(cue.toJson());
            }
            root.add("takes", takeArray);
        }
        if (!focusKeys.isEmpty()) {
            JsonArray focus = new JsonArray();
            for (FocusKeyframe key : focusKeys) {
                focus.add(key.toJson());
            }
            root.add("focusKeys", focus);
        }
        if (!hits.isEmpty()) {
            JsonArray hitArray = new JsonArray();
            for (HitKeyframe hit : hits) {
                hitArray.add(hit.toJson());
            }
            root.add("hits", hitArray);
        }
        if (!speedKeys.isEmpty()) {
            JsonArray speeds = new JsonArray();
            for (SpeedKeyframe key : speedKeys) {
                speeds.add(key.toJson());
            }
            root.add("speedKeys", speeds);
        }

        if (!shots.isEmpty()) {
            JsonArray shotArray = new JsonArray();
            for (Shot shot : shots) {
                shotArray.add(shot.toJson());
            }
            root.add("shots", shotArray);
        }
        if (!subtitles.isEmpty()) {
            JsonArray subtitleArray = new JsonArray();
            for (SubtitleCue cue : subtitles) {
                subtitleArray.add(cue.toJson());
            }
            root.add("subtitles", subtitleArray);
        }
        if (!markers.isEmpty()) {
            JsonArray markerArray = new JsonArray();
            for (Marker marker : markers) {
                markerArray.add(marker.toJson());
            }
            root.add("markers", markerArray);
        }
        if (audioTrack != null) {
            root.add("audio", audioTrack.toJson());
        }
        root.add("render", renderSettings.toJson());
        return root;
    }

    public static CinematicProject fromJson(JsonObject root) {
        return fromJson(root, 0);
    }

    static CinematicProject fromJson(JsonObject root, int depth) {
        if (root == null) {
            throw new IllegalArgumentException("Project root must be an object");
        }
        if (depth > MAX_NESTING_DEPTH) {
            throw new IllegalArgumentException("Subsequence nesting exceeds " + MAX_NESTING_DEPTH + " levels");
        }
        CinematicProject project = new CinematicProject(
                CameraKeyframe.optionalString(root, "name", "untitled"));
        double fps = CameraKeyframe.optionalNumber(root, "fps", DEFAULT_FPS);
        project.setFps(Math.max(MIN_FPS, Math.min(MAX_FPS, fps)));
        double timeScale = CameraKeyframe.optionalNumber(root, "timeScale", 1.0);
        project.setTimeScale(Math.max(MIN_TIME_SCALE, Math.min(MAX_TIME_SCALE, timeScale)));
        project.setCameraGaze((float) Math.max(0.0, Math.min(1.0,
                CameraKeyframe.optionalNumber(root, "cameraGaze", 0.0))));
        String avatarPath = root.has("avatarPath") && !root.get("avatarPath").isJsonNull()
                ? CameraKeyframe.optionalString(root, "avatarPath", null)
                : null;
        project.setAvatarMetadata(avatarPath,
                (float) CameraKeyframe.optionalNumber(root, "avatarScale", 1.0));
        if (root.has("worldClip") && !root.get("worldClip").isJsonNull()) {
            project.setWorldClip(CameraKeyframe.optionalString(root, "worldClip", null));
        }

        for (JsonElement element : optionalArray(root, "cameraKeys")) {
            project.addCameraKey(CameraKeyframe.fromJson(asObject(element, "cameraKeys")));
        }
        if (root.has("cameraModifiers") && root.get("cameraModifiers").isJsonObject()) {
            project.mainCamera.setModifiers(CameraModifiers.fromJson(root.getAsJsonObject("cameraModifiers")));
        }
        for (JsonElement element : optionalArray(root, "cameras")) {
            JsonObject cameraObject = asObject(element, "cameras");
            String cameraName = CameraKeyframe.requiredString(cameraObject, "name");
            if (!isValidCameraName(cameraName)) {
                throw new IllegalArgumentException("Invalid camera name: " + cameraName);
            }
            CameraTrack track;
            if (MAIN_CAMERA.equals(cameraName)) {
                track = project.mainCamera;
            } else {
                track = project.addCamera(cameraName);
            }
            if (cameraObject.has("modifiers") && cameraObject.get("modifiers").isJsonObject()) {
                track.setModifiers(CameraModifiers.fromJson(cameraObject.getAsJsonObject("modifiers")));
            }
            for (JsonElement keyElement : optionalArray(cameraObject, "keys")) {
                if (MAIN_CAMERA.equals(cameraName)) {
                    continue;
                }
                track.addKey(CameraKeyframe.fromJson(asObject(keyElement, "keys")), MAX_KEYS);
            }
        }
        for (JsonElement element : optionalArray(root, "shots")) {
            project.addShot(Shot.fromJson(asObject(element, "shots")));
        }
        for (JsonElement element : optionalArray(root, "expressionKeys")) {
            project.addExpressionKey(ExpressionKeyframe.fromJson(asObject(element, "expressionKeys")));
        }
        for (JsonElement element : optionalArray(root, "poseKeys")) {
            project.addPoseKey(PoseKeyframe.fromJson(asObject(element, "poseKeys")));
        }
        for (JsonElement element : optionalArray(root, "ragdollKeys")) {
            project.addRagdollKey(RagdollKeyframe.fromJson(asObject(element, "ragdollKeys")));
        }
        for (JsonElement element : optionalArray(root, "ikTargets")) {
            project.setIkTarget(IkTarget.fromJson(asObject(element, "ikTargets")));
        }
        for (JsonElement element : optionalArray(root, "subsequences")) {
            if (depth + 1 > MAX_NESTING_DEPTH) {
                throw new IllegalArgumentException("Subsequence nesting exceeds " + MAX_NESTING_DEPTH + " levels");
            }
            project.addSubsequence(Subsequence.fromJson(asObject(element, "subsequences"), depth));
        }
        for (JsonElement element : optionalArray(root, "takes")) {
            project.addTake(TakeCue.fromJson(asObject(element, "takes")));
        }
        for (JsonElement element : optionalArray(root, "focusKeys")) {
            project.addFocusKey(FocusKeyframe.fromJson(asObject(element, "focusKeys")));
        }
        for (JsonElement element : optionalArray(root, "hits")) {
            project.addHit(HitKeyframe.fromJson(asObject(element, "hits")));
        }
        for (JsonElement element : optionalArray(root, "speedKeys")) {
            project.addSpeedKey(SpeedKeyframe.fromJson(asObject(element, "speedKeys")));
        }
        for (JsonElement element : optionalArray(root, "subtitles")) {
            project.addSubtitle(SubtitleCue.fromJson(asObject(element, "subtitles")));
        }
        for (JsonElement element : optionalArray(root, "markers")) {
            project.addMarker(Marker.fromJson(asObject(element, "markers")));
        }
        if (root.has("audio") && root.get("audio").isJsonObject()) {
            project.setAudioTrack(AudioTrack.fromJson(root.getAsJsonObject("audio")));
        }
        if (root.has("render") && root.get("render").isJsonObject()) {
            project.renderSettings.copyFrom(RenderSettings.fromJson(root.getAsJsonObject("render"), null));
        }
        return project;
    }

    private static JsonArray optionalArray(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return new JsonArray();
        }
        if (!root.get(key).isJsonArray()) {
            throw new IllegalArgumentException(key + " must be an array");
        }
        JsonArray array = root.getAsJsonArray(key);
        if (array.size() > MAX_KEYS) {
            throw new IllegalArgumentException(key + " exceeds " + MAX_KEYS + " entries");
        }
        return array;
    }

    private static JsonObject asObject(JsonElement element, String key) {
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException(key + " entries must be objects");
        }
        return element.getAsJsonObject();
    }
}
