package io.github.singlerr.boombox.cinematic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Tests for VMD import, two-bone IK, procedural ragdoll, nested subsequences, targeting and damping. */
class RemainingLimitsTest {
    private static final Charset MS932 = Charset.forName("MS932");

    @Test
    void vmdParserAndImporterBuildTracks() throws Exception {
        VmdImporter.VmdFile file = VmdImporter.parse(buildVmd());
        assertEquals(2, file.cameraKeys().size());
        assertEquals(2, file.boneKeys().size());
        assertEquals(3, file.morphKeys().size());
        assertEquals(1.0, file.durationSeconds(), 1e-9);

        CinematicProject project = new CinematicProject("vmd");
        VmdImporter.ImportSummary summary = VmdImporter.importInto(project, file, true, true, true,
                Set.of("happy", "blink", "a", "i", "u", "e", "o"));
        assertEquals(2, summary.cameraKeys());
        assertEquals(1, summary.importedBones());
        assertTrue(summary.poseKeys() > 20);
        assertEquals(3, summary.expressionKeys());
        assertEquals(2, project.cameraKeys().size());
        CameraKeyframe first = project.cameraKeys().get(0);
        assertEquals(1.0, first.x(), 1e-6);
        assertEquals(2.0, first.y(), 1e-6);
        assertEquals(3.0, first.z(), 1e-6);
        assertEquals(-180.0F, first.yaw(), 1e-4F);
        assertEquals(30.0F, first.fov(), 1e-4F);

        List<ExpressionKeyframe> expressions = project.expressionKeys();
        assertTrue(expressions.stream().anyMatch(key -> "a".equals(key.name())));
        assertTrue(expressions.stream().anyMatch(key -> "happy".equals(key.name())));
        PoseState pose = project.poseStateAt(0.0);
        assertNotNull(pose.bones().get("rightUpperArm"));
        assertEquals(0.5F, pose.bones().get("rightUpperArm")[2], 1e-3F);

        CinematicProject copy = CinematicProject.fromJson(project.toJson());
        assertEquals(2, copy.cameraKeys().size());
        assertEquals(project.expressionKeys().size(), copy.expressionKeys().size());
        assertEquals(project.poseKeys().size(), copy.poseKeys().size());
        assertTrue(VmdImporter.resolvePath(java.nio.file.Path.of("."), "dance.vmd").toString()
                .replace('\\', '/').endsWith("boombox/vmd/dance.vmd"));
        assertThrows(IllegalArgumentException.class, () -> VmdImporter.parse("not vmd".getBytes()));
    }

    @Test
    void vmdUsesVrm1VowelsWhenAvailable() {
        Set<String> vrm1 = Set.of("happy", "aa", "ih", "ou", "ee", "oh");
        assertEquals("aa", VmdImporter.mapMorphName("あ", vrm1));
        assertEquals("ih", VmdImporter.mapMorphName("い", vrm1));
        assertEquals("aa", VmdImporter.mapMorphName("あ", Set.of()));
        assertEquals("a", VmdImporter.mapMorphName("あ", Set.of("a", "i", "u", "e", "o")));
        assertEquals("happy", VmdImporter.mapMorphName("笑い", vrm1));
        assertEquals("blink", VmdImporter.mapMorphName("まばたき", vrm1));
        assertEquals("rightUpperArm", VmdImporter.mapBoneName("右腕"));
        assertEquals("leftLowerLeg", VmdImporter.mapBoneName("左ひざ"));
    }

    @Test
    void twoBoneIkReachesTargetsAndBlends() {
        TwoBoneIk.Solution hand = TwoBoneIk.solveLocal(true, true, 0.45, 1.15, 0.30, 1.0F);
        assertTrue(hand.reach() < 0.01F, "hand reach error " + hand.reach());
        float[] handEnd = TwoBoneIk.forwardKinematics(true, true, hand);
        assertEquals(0.45F, handEnd[0], 0.02F);
        assertEquals(1.15F, handEnd[1], 0.02F);
        assertEquals(0.30F, handEnd[2], 0.02F);

        TwoBoneIk.Solution foot = TwoBoneIk.solveLocal(false, false, -0.25, 0.12, 0.32, 1.0F);
        assertTrue(foot.reach() < 0.01F, "foot reach error " + foot.reach());

        TwoBoneIk.Solution rest = TwoBoneIk.solveLocal(true, true, 0.45, 1.15, 0.30, 0.0F);
        assertEquals(0.0F, rest.upperX(), 1e-4F);
        assertEquals(0.0F, rest.upperY(), 1e-4F);
        assertEquals(0.0F, rest.upperZ(), 1e-4F);

        PlayerAnchor anchor = new PlayerAnchor(10.0, 64.0, 5.0);
        // Minecraft yaw 0 faces +Z with local right = -X. Local target (0.4, 1.2, 0.3).
        double targetX = anchor.x() + (-0.4);
        double targetY = anchor.y() + 1.2;
        double targetZ = anchor.z() + 0.3;
        IkTarget target = new IkTarget("rightHand", targetX, targetY, targetZ, 1.0F);
        Map<String, float[]> bones = new LinkedHashMap<>();
        bones.put("head", new float[]{0.1F, 0.0F, 0.0F});
        Map<String, float[]> applied = TwoBoneIk.applyAll(bones, List.of(target), anchor, 0.0F);
        assertTrue(applied.containsKey("rightUpperArm"));
        assertTrue(applied.containsKey("rightLowerArm"));
        TwoBoneIk.Solution expected = TwoBoneIk.solveLocal(true, true, 0.4, 1.2, 0.3, 1.0F);
        assertEquals(expected.upperX(), applied.get("rightUpperArm")[0], 1e-4F);
        assertEquals(expected.lowerZ(), applied.get("rightLowerArm")[2], 1e-4F);
        assertEquals(0.1F, applied.get("head")[0], 1e-6F);
    }

    @Test
    void ragdollSettlesDeterministicallyAndRoundTrips() {
        CinematicProject project = new CinematicProject("ragdoll");
        project.addRagdollKey(new RagdollKeyframe(1.0, 2.0, 1.0F, 0.4F, 0.0F, -0.8F, 7));
        assertTrue(project.poseStateAt(0.5).isEmpty());
        PoseState early = project.poseStateAt(1.08);
        PoseState late = project.poseStateAt(2.6);
        assertFalse(early.isEmpty());
        assertFalse(late.isEmpty());
        PoseState lateAgain = project.poseStateAt(2.6);
        assertEquals(new PoseState(late.bones(), late.weight()).key(), lateAgain.key());
        assertTrue(Math.abs(late.bones().get("spine")[0]) > Math.abs(early.bones().get("spine")[0]));
        assertTrue(project.poseStateAt(3.5).isEmpty());
        assertEquals(3.0, project.duration(), 1e-9);

        project.addPoseKey(PoseKeyframe.ofPreset(2.0, "wave", 1.0F, 1.0, 0.0, 0.0));
        PoseState combined = project.poseStateAt(2.5);
        assertTrue(combined.bones().containsKey("rightUpperArm"));
        assertTrue(combined.bones().containsKey("spine"));

        CinematicProject copy = CinematicProject.fromJson(project.toJson());
        assertEquals(1, copy.ragdollKeys().size());
        assertEquals(7, copy.ragdollKeys().get(0).seed());
        assertEquals(combined.key(), copy.poseStateAt(2.5).key());
    }

    @Test
    void nestedSubsequencesRemapTracksAndRespectDepthLimit() {
        CinematicProject child = new CinematicProject("child");
        child.addCameraKey(new CameraKeyframe(0.0, 0, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        child.addCameraKey(new CameraKeyframe(2.0, 20, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        child.addExpressionKey(new ExpressionKeyframe(0.0, "happy", 0.8F, 2.0, 0.0, 0.0));
        child.addPoseKey(PoseKeyframe.ofPreset(0.0, "wave", 1.0F, 2.0, 0.0, 0.0));
        child.addFocusKey(new FocusKeyframe(0.0, 8.0, 2.0, 4.0F));

        CinematicProject parent = new CinematicProject("parent");
        parent.addCameraKey(new CameraKeyframe(0.0, 5, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        parent.addCameraKey(new CameraKeyframe(1.0, 6, 0, 0, 0, 0, 0, 70, Easing.LINEAR));
        parent.addSubsequence(new Subsequence("cut", 5.0, 2.0, true, child));
        assertEquals(6.0, parent.duration(), 1e-9);
        assertEquals(6.0, parent.sampleCamera(4.0).orElseThrow().x(), 1e-6);
        CameraSample atStart = parent.sampleCamera(5.0).orElseThrow();
        assertEquals(0.0, atStart.x(), 1e-6);
        CameraSample atMiddle = parent.sampleCamera(5.5).orElseThrow();
        assertEquals(10.0, atMiddle.x(), 1e-4);
        CameraSample atEnd = parent.sampleCamera(6.0).orElseThrow();
        assertEquals(20.0, atEnd.x(), 1e-4);
        ExpressionState expr = parent.expressionStateAt(5.9);
        assertEquals(0.8F, expr.values().get("happy"), 1e-4F);
        assertTrue(parent.poseStateAt(5.4).bones().containsKey("rightUpperArm"));
        FocusState focus = parent.focusAt(5.2);
        assertTrue(focus.enabled());
        assertEquals(8.0, focus.distance(), 1e-6);

        CinematicProject animationsOnly = new CinematicProject("anim");
        animationsOnly.addCameraKey(parent.cameraKeys().get(0));
        animationsOnly.addCameraKey(parent.cameraKeys().get(1));
        animationsOnly.addSubsequence(new Subsequence("anim", 0.0, 1.0, false, child));
        assertEquals(6.0, animationsOnly.sampleCamera(1.0).orElseThrow().x(), 1e-6);
        assertEquals(0.8F, animationsOnly.expressionStateAt(1.0).values().get("happy"), 1e-4F);

        CinematicProject roundTrip = CinematicProject.fromJson(parent.toJson());
        assertEquals(1, roundTrip.subsequences().size());
        assertEquals(10.0, roundTrip.sampleCamera(5.5).orElseThrow().x(), 1e-4);

        CinematicProject p4 = new CinematicProject("p4");
        CinematicProject p3 = new CinematicProject("p3");
        p3.addSubsequence(new Subsequence("n", 0, 1, false, p4));
        CinematicProject p2 = new CinematicProject("p2");
        p2.addSubsequence(new Subsequence("n", 0, 1, false, p3));
        CinematicProject p1 = new CinematicProject("p1");
        p1.addSubsequence(new Subsequence("n", 0, 1, false, p2));
        CinematicProject p0 = new CinematicProject("p0");
        p0.addSubsequence(new Subsequence("n", 0, 1, false, p1));
        assertEquals(4, p0.maxNestingDepth());
        CinematicProject root = new CinematicProject("root");
        assertThrows(IllegalStateException.class, () -> root.addSubsequence(new Subsequence("deep", 0, 1, false, p0)));

        JsonObject deepRoot = new JsonObject();
        deepRoot.addProperty("name", "deep");
        JsonArray sequences = new JsonArray();
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("name", "wrapped");
        wrapper.addProperty("start", 0);
        wrapper.addProperty("speed", 1);
        wrapper.addProperty("camera", false);
        wrapper.add("project", p0.toJson());
        sequences.add(wrapper);
        deepRoot.add("subsequences", sequences);
        assertThrows(IllegalArgumentException.class, () -> CinematicProject.fromJson(deepRoot));
    }

    @Test
    void cameraTargetsAndStatefulDampingWork() {
        PlayerAnchor firstTarget = new PlayerAnchor(10, 64, 0);
        PlayerAnchor[] moving = {firstTarget};
        TargetProvider provider = spec -> {
            if ("entity:123".equals(spec)) {
                return moving[0];
            }
            if ("type:minecraft:zombie".equals(spec)) {
                return new PlayerAnchor(10, 64, 0);
            }
            return null;
        };
        CameraModifiers modifiers = new CameraModifiers();
        modifiers.setFollow(true, 0, 0, 0, 1.0F);
        modifiers.setFollowTarget("entity:123");
        modifiers.setFollowDamping(0.5);
        CameraModifierState state = new CameraModifierState();
        CameraSample base = new CameraSample(0, 0, 0, 0, 0, 0, 70);

        CameraSample s0 = modifiers.apply(base, 0.0, null, 0.0, provider, state);
        assertEquals(10.0, s0.x(), 1e-6);
        moving[0] = new PlayerAnchor(20, 64, 0);
        CameraSample s1 = modifiers.apply(base, 0.1, null, 0.0, provider, state);
        assertTrue(s1.x() > 10.0 && s1.x() < 20.0, "damped x " + s1.x());
        double expected = 10.0 + 10.0 * (1.0 - Math.exp(-0.1 / 0.5));
        assertEquals(expected, s1.x(), 1e-4);
        CameraSample s2 = modifiers.apply(base, 0.1 + 0.1, null, 0.0, provider, state);
        assertTrue(s2.x() > s1.x() && s2.x() < 20.0);

        // Moving time backwards resets the damping state.
        moving[0] = new PlayerAnchor(30, 64, 0);
        CameraSample reset = modifiers.apply(base, 0.05, null, 0.0, provider, state);
        assertEquals(30.0, reset.x(), 1e-6);

        // Pure sampling (no state) snaps to the current target.
        CameraSample pure = modifiers.apply(base, 0.0, null, 0.0, provider, null);
        assertEquals(30.0, pure.x(), 1e-6);

        CameraModifiers lookAt = new CameraModifiers();
        lookAt.setLookAt(true, 0, 0, 0, 1.0F);
        lookAt.setLookAtTarget("type:minecraft:zombie");
        CameraSample aimed = lookAt.apply(base, 0.0, null, 0.0, provider, null);
        assertEquals(-90.0F, aimed.yaw(), 1e-3F);

        CameraModifiers missing = new CameraModifiers();
        missing.setFollow(true, 0, 0, 0, 1.0F);
        missing.setFollowTarget("entity:missing");
        CameraSample unchanged = missing.apply(base, 0.0, null, 0.0, provider, null);
        assertEquals(0.0, unchanged.x(), 1e-6);

        CameraModifiers copy = CameraModifiers.fromJson(modifiers.toJson());
        assertEquals("entity:123", copy.followTarget());
        assertEquals(0.5, copy.followDamping(), 1e-9);
        CameraTrack track = new CameraTrack("main");
        track.setModifiers(modifiers);
        assertEquals("entity:123", track.modifiers().followTarget());
        assertEquals(0.5, track.modifiers().followDamping(), 1e-9);
        assertFalse(track.modifiers().isDefault());

        CameraModifiers targetCopy = modifiers.copy();
        assertEquals("entity:123", targetCopy.followTarget());
        assertEquals(0.5, targetCopy.followDamping(), 1e-9);
        modifiers.clear();
        assertEquals("player", modifiers.followTarget());
        assertEquals(0.0, modifiers.followDamping(), 1e-9);
    }

    @Test
    void rayTracingSettingDefaultsAndValidates() {
        RenderSettings settings = new RenderSettings();
        assertEquals(0.2F, settings.rayTracing(), 1e-6F);
        settings.setRayTracing(0.7F);
        assertEquals(0.7F, settings.rayTracing(), 1e-6F);
        assertThrows(IllegalArgumentException.class, () -> settings.setRayTracing(1.5F));
        assertThrows(IllegalArgumentException.class, () -> settings.setRayTracing(-0.1F));
        RenderSettings copy = RenderSettings.fromJson(settings.toJson(), null);
        assertEquals(0.7F, copy.rayTracing(), 1e-6F);
        settings.setRayTracing(0.0F);
        settings.setAmbientOcclusion(0.0F);
        settings.setAntiAliasing(false);
        assertFalse(settings.screenSpaceEffectsEnabled());
        settings.setRayTracing(0.1F);
        assertTrue(settings.screenSpaceEffectsEnabled());
    }

    @Test
    void vmdImportsBezierTranslationAndTranslationRoundTrips() {
        ByteBuffer buffer = ByteBuffer.allocate(30 + 20 + 4 + (15 + 4 + 12 + 16 + 64) * 2 + 4 + 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        writeFixed(buffer, "Vocaloid Motion Data 0002", 30);
        writeFixed(buffer, "test", 20);
        buffer.putInt(2);
        byte[] curve = new byte[64];
        // x translation curve: x1=100/127, y1=0, x2=120/127, y2=0 (ease-in style)
        curve[0] = 100;
        curve[8] = 120;
        writeBone(buffer, "センター", 0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, curve);
        writeBone(buffer, "センター", 30, 10.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, new byte[64]);
        buffer.putInt(0);
        buffer.putInt(0);
        byte[] bytes = new byte[buffer.position()];
        buffer.flip();
        buffer.get(bytes);

        VmdImporter.VmdFile file = VmdImporter.parse(bytes);
        assertEquals(2, file.boneKeys().size());
        VmdImporter.Interpolation interpolation = file.boneKeys().get(0).interpolation();
        assertTrue(interpolation.x().apply(0.5F) < 0.5F,
                "bezier curve should ease before midpoint: " + interpolation.x().apply(0.5F));
        assertTrue(interpolation.x().apply(0.5F) > 0.0F);
        assertTrue(interpolation.rotation().apply(0.5F) == 0.5F);

        CinematicProject project = new CinematicProject("vmd_center");
        VmdImporter.VmdFile motionOnly = new VmdImporter.VmdFile(List.of(), file.boneKeys(), List.of());
        VmdImporter.ImportSummary summary = VmdImporter.importInto(project, motionOnly,
                false, true, false, Set.of());
        assertTrue(summary.poseKeys() > 0);
        double sampleTime = 0.5 + 1.0 / 120.0;
        PoseState mid = project.poseStateAt(sampleTime);
        assertNotNull(mid.translations().get("hips"));
        float expectedX = (float) (10.0 * interpolation.x().apply(0.5F)) * VmdImporter.VMD_POSITION_SCALE;
        assertEquals(expectedX, mid.translations().get("hips")[0], 1e-4F);
        assertTrue(mid.key().contains("|T|"));

        CinematicProject copy = CinematicProject.fromJson(project.toJson());
        PoseState copied = copy.poseStateAt(sampleTime);
        assertEquals(mid.key(), copied.key());
        assertEquals(expectedX, copied.translations().get("hips")[0], 1e-4F);
    }

    @Test
    void worldClipSamplesEntitiesBlocksAndRoundTrips() throws Exception {
        UUID uuid = UUID.fromString("11111111-2222-3333-4444-555555555555");
        WorldClip clip = new WorldClip("clip_a");
        assertTrue(clip.recordEntity(0, uuid, "minecraft:zombie",
                new WorldClip.EntitySample(0, 64, 0, 0, 0)));
        assertTrue(clip.recordEntity(10, uuid, "minecraft:zombie",
                new WorldClip.EntitySample(10, 65, 5, 90, 10)));
        assertFalse(clip.recordEntity(5, uuid, "minecraft:zombie",
                new WorldClip.EntitySample(5, 65, 5, 90, 10)));
        WorldClip.EntitySample mid = clip.sampleEntity(uuid, 5.0);
        assertNotNull(mid);
        assertEquals(5.0, mid.x(), 1e-6);
        assertEquals(64.5, mid.y(), 1e-6);
        assertEquals(2.5, mid.z(), 1e-6);
        assertEquals(45.0F, mid.yaw(), 1e-4F);
        assertEquals(5.0F, mid.pitch(), 1e-4F);
        assertNull(clip.sampleEntity(uuid, -1.0));
        assertEquals(10, clip.durationTicks());
        assertEquals(0.5, clip.durationSeconds(), 1e-9);

        assertTrue(clip.recordBlockChange(0, 1, 2, 3, 10, 20));
        assertFalse(clip.recordBlockChange(1, 1, 2, 3, 20, 20));
        assertTrue(clip.recordBlockChange(6, 1, 2, 3, 20, 30));
        assertTrue(clip.recordBlockChange(8, 1, 2, 3, 30, 40));
        assertEquals(10, clip.blockStateAt(1, 2, 3, -1));
        assertEquals(20, clip.blockStateAt(1, 2, 3, 0));
        assertEquals(20, clip.blockStateAt(1, 2, 3, 5.5));
        assertEquals(30, clip.blockStateAt(1, 2, 3, 6));
        assertEquals(40, clip.blockStateAt(1, 2, 3, 100));
        assertEquals(-1, clip.blockStateAt(9, 9, 9, 100));
        Map<WorldClip.BlockPosKey, Integer> initial = clip.initialBlockStates();
        assertEquals(10, initial.get(new WorldClip.BlockPosKey(1, 2, 3)));
        assertEquals(1, clip.trackedBlockPositions().size());

        WorldClip copy = WorldClip.fromJson(clip.toJson());
        assertEquals(clip.name(), copy.name());
        assertEquals(clip.durationTicks(), copy.durationTicks());
        assertEquals(mid.x(), copy.sampleEntity(uuid, 5.0).x(), 1e-6);
        assertEquals(40, copy.blockStateAt(1, 2, 3, 100));
        WorldClip renamed = copy.withName("clip_b");
        assertEquals("clip_b", renamed.name());
        assertEquals(40, renamed.blockStateAt(1, 2, 3, 100));

        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("boombox-world-test");
        WorldClipStore.save(dir, clip);
        assertTrue(WorldClipStore.list(dir).contains("clip_a"));
        WorldClip loaded = WorldClipStore.load(dir, "clip_a");
        assertEquals(40, loaded.blockStateAt(1, 2, 3, 100));
        java.nio.file.Path renamedPath = WorldClipStore.pathFor(dir, "clip_b");
        java.nio.file.Files.copy(dir.resolve("boombox/world/clip_a.json"), renamedPath);
        WorldClip loadedRenamed = WorldClipStore.load(dir, "clip_b");
        assertEquals("clip_b", loadedRenamed.name());
        JsonObject malformed = new JsonObject();
        malformed.addProperty("name", "bad");
        JsonArray badBlocks = new JsonArray();
        badBlocks.add(new JsonArray());
        malformed.add("blocks", badBlocks);
        assertThrows(IllegalArgumentException.class, () -> WorldClip.fromJson(malformed));
    }

    @Test
    void twoBoneIkUsesAvatarSpecificSkeletonProfile() {
        Map<String, float[]> joints = new LinkedHashMap<>();
        // Non-default proportions and a horizontal rest arm (T-pose-like) to prove rest geometry is used.
        joints.put("rightUpperArm", new float[]{0.20F, 1.40F, 0.00F});
        joints.put("rightLowerArm", new float[]{0.45F, 1.40F, 0.00F});
        joints.put("rightHand", new float[]{0.45F, 1.15F, 0.00F});
        joints.put("leftUpperArm", new float[]{-0.20F, 1.40F, 0.00F});
        joints.put("leftLowerArm", new float[]{-0.45F, 1.40F, 0.00F});
        joints.put("leftHand", new float[]{-0.45F, 1.15F, 0.00F});
        TwoBoneIk.SkeletonProfile profile = TwoBoneIk.SkeletonProfile.fromJoints(joints, 1.0F);
        TwoBoneIk.ChainRest hand = profile.chain("rightHand");
        assertEquals(0.20F, hand.rootX(), 1e-5F);
        assertEquals(1.40F, hand.rootY(), 1e-5F);
        assertEquals(0.25F, hand.upperLength(), 1e-5F);
        assertEquals(0.25F, hand.lowerLength(), 1e-5F);
        assertEquals(1.0F, hand.upperDirX(), 1e-5F);
        assertEquals(-1.0F, hand.lowerDirY(), 1e-5F);

        TwoBoneIk.Solution solution = TwoBoneIk.solveLocal(true, true, 0.35, 1.20, 0.15, 1.0F, hand);
        assertTrue(solution.reach() < 0.01F, "profile IK reach error " + solution.reach());
        float[] reached = TwoBoneIk.forwardKinematics(true, true, solution, hand);
        assertEquals(0.35F, reached[0], 0.02F);
        assertEquals(1.20F, reached[1], 0.02F);
        assertEquals(0.15F, reached[2], 0.02F);

        // Scaling applies to profile positions and lengths.
        TwoBoneIk.SkeletonProfile scaled = TwoBoneIk.SkeletonProfile.fromJoints(joints, 1.5F);
        assertEquals(0.375F, scaled.chain("rightHand").upperLength(), 1e-5F);
        assertTrue(TwoBoneIk.SkeletonProfile.fromJoints(Map.of(), 1.0F).chain("rightHand").upperLength()
                == TwoBoneIk.UPPER_ARM_LENGTH);

        PlayerAnchor anchor = new PlayerAnchor(0, 64, 0);
        IkTarget target = new IkTarget("rightHand", -0.35, 65.20, 0.15, 1.0F);
        Map<String, float[]> bones = new LinkedHashMap<>();
        TwoBoneIk.apply(bones, target, anchor, 0.0F, profile);
        assertTrue(bones.containsKey("rightUpperArm"));
        TwoBoneIk.Solution expected = TwoBoneIk.solveLocal(true, true, 0.35, 1.20, 0.15, 1.0F, hand);
        assertEquals(expected.upperX(), bones.get("rightUpperArm")[0], 1e-5F);
    }

    private static void writeBone(ByteBuffer buffer, String name, int frame, float px, float py, float pz,
            float qx, float qy, float qz, float qw, byte[] interpolation) {
        writeFixed(buffer, name, 15);
        buffer.putInt(frame);
        buffer.putFloat(px);
        buffer.putFloat(py);
        buffer.putFloat(pz);
        buffer.putFloat(qx);
        buffer.putFloat(qy);
        buffer.putFloat(qz);
        buffer.putFloat(qw);
        for (int i = 0; i < 64; i++) {
            buffer.put(i < interpolation.length ? interpolation[i] : 0);
        }
    }

    private static byte[] buildVmd() {
        int size = 30 + 20 + 4 + (15 + 4 + 12 + 16 + 64) * 2 + 4 + (15 + 4 + 4) * 3
                + 4 + (4 + 4 + 12 + 12 + 24 + 4 + 1) * 2;
        ByteBuffer buffer = ByteBuffer.allocate(size + 64).order(ByteOrder.LITTLE_ENDIAN);
        writeFixed(buffer, "Vocaloid Motion Data 0002", 30);
        writeFixed(buffer, "test", 20);
        buffer.putInt(2);
        writeBone(buffer, "右腕", 0, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.2474F, 0.9689F);
        writeBone(buffer, "右腕", 30, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.3830F, 0.9239F);
        buffer.putInt(3);
        writeMorph(buffer, "あ", 0, 0.8F);
        writeMorph(buffer, "あ", 15, 0.4F);
        writeMorph(buffer, "笑い", 0, 0.5F);
        buffer.putInt(2);
        writeCamera(buffer, 0, 10.0F, 1.0F, 2.0F, 3.0F, 0.0F, 0.0F, 0.0F, 30, true);
        writeCamera(buffer, 30, 12.0F, 4.0F, 5.0F, 6.0F, 0.0F, 0.5F, 0.0F, 40, true);
        byte[] bytes = new byte[buffer.position()];
        buffer.flip();
        buffer.get(bytes);
        return bytes;
    }

    private static void writeFixed(ByteBuffer buffer, String value, int length) {
        byte[] bytes = value.getBytes(MS932);
        int copy = Math.min(bytes.length, length);
        buffer.put(bytes, 0, copy);
        for (int i = copy; i < length; i++) {
            buffer.put((byte) 0);
        }
    }

    private static void writeBone(ByteBuffer buffer, String name, int frame, float px, float py, float pz,
            float qx, float qy, float qz, float qw) {
        writeFixed(buffer, name, 15);
        buffer.putInt(frame);
        buffer.putFloat(px);
        buffer.putFloat(py);
        buffer.putFloat(pz);
        buffer.putFloat(qx);
        buffer.putFloat(qy);
        buffer.putFloat(qz);
        buffer.putFloat(qw);
        for (int i = 0; i < 64; i++) {
            buffer.put((byte) 0);
        }
    }

    private static void writeMorph(ByteBuffer buffer, String name, int frame, float weight) {
        writeFixed(buffer, name, 15);
        buffer.putInt(frame);
        buffer.putFloat(weight);
    }

    private static void writeCamera(ByteBuffer buffer, int frame, float distance, float px, float py, float pz,
            float rx, float ry, float rz, int fov, boolean perspective) {
        buffer.putInt(frame);
        buffer.putFloat(distance);
        buffer.putFloat(px);
        buffer.putFloat(py);
        buffer.putFloat(pz);
        buffer.putFloat(rx);
        buffer.putFloat(ry);
        buffer.putFloat(rz);
        for (int i = 0; i < 24; i++) {
            buffer.put((byte) 0);
        }
        buffer.putInt(fov);
        buffer.put((byte) (perspective ? 1 : 0));
    }
}
