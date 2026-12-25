#!/usr/bin/env python3
"""Turns NVIDIA Kimodo takes (SOMA skeleton) into Boombox pose keys for a VRM 0.x avatar.

    bake_motion.py <avatar.vrm> <out.json> <name>=<take.npz>[@from-to][~seconds] ... <name>=drive

Every take becomes a list of 30 fps frames {"b": {bone: [x, y, z]}, "h": [x, y, z]}: Euler angles in radians that
the pose track adds to hanging arms, and the hips offset in model units. ``@from-to`` cuts the take (seconds) and
``~seconds`` stretches the cut to a length, which is how a dance lands on the beat. ``<name>=drive`` is no take but 21
poses of a driver, from a steering wheel turned fully left to one turned fully right.
"""
import json
import struct
import sys

import numpy as np

SOMA = ("Hips Spine1 Spine2 Chest Neck1 Neck2 Head HeadEnd Jaw LeftEye RightEye LeftShoulder LeftArm LeftForeArm "
        "LeftHand").split()
JOINTS = {name: index for index, name in enumerate(SOMA)}
JOINTS.update({"RightShoulder": 39, "RightArm": 40, "RightForeArm": 41, "RightHand": 42,
               "LeftLeg": 67, "LeftShin": 68, "LeftFoot": 69, "LeftToeBase": 70,
               "RightLeg": 72, "RightShin": 73, "RightFoot": 74, "RightToeBase": 75})
# bone, joint, parent joint
BONES = [("hips", "Hips", None), ("spine", "Spine1", "Hips"), ("chest", "Spine2", "Spine1"),
         ("upperChest", "Chest", "Spine2"), ("neck", "Neck1", "Chest"), ("head", "Head", "Neck1")]
for side, soma in (("left", "Left"), ("right", "Right")):
    BONES += [(side + bone, soma + joint, parent if parent in ("Chest", "Hips") else soma + parent)
              for bone, joint, parent in (
                  ("Shoulder", "Shoulder", "Chest"), ("UpperArm", "Arm", "Shoulder"), ("LowerArm", "ForeArm", "Arm"),
                  ("Hand", "Hand", "ForeArm"), ("UpperLeg", "Leg", "Hips"), ("LowerLeg", "Shin", "Leg"),
                  ("Foot", "Foot", "Shin"), ("Toes", "ToeBase", "Foot"))]
FLIP = np.diag([-1.0, 1.0, -1.0])  # VRM 0.x avatars look along -z


def avatar(path):
    """Rest position of every bone of the avatar and how far its arms are lowered before a pose is added."""
    with open(path, "rb") as file:
        file.read(12)
        length, _ = struct.unpack("<II", file.read(8))
        gltf = json.loads(file.read(length))
    nodes = gltf["nodes"]
    parents = {child: index for index, node in enumerate(nodes) for child in node.get("children", ())}

    def world(index):
        position = np.zeros(3)
        while index is not None:  # VRM 0.x nodes carry no rotation
            position = position + nodes[index].get("translation", (0, 0, 0))
            index = parents.get(index)
        return position

    bones = {bone["bone"]: world(bone["node"]) for bone in gltf["extensions"]["VRM"]["humanoid"]["humanBones"]}
    down = {}
    for side in ("left", "right"):
        delta = bones[side + "LowerArm"] - bones[side + "UpperArm"]
        down[side + "UpperArm"] = -np.arctan2(delta[0], -delta[1])
    return bones, down


def euler(matrices):
    """Continuous x, y, z angles of R = Rx Ry Rz."""
    result = []
    for m in matrices:
        y = np.arcsin(np.clip(m[0, 2], -1, 1))
        angles = np.array([np.arctan2(-m[1, 2], m[2, 2]), y, np.arctan2(-m[0, 1], m[0, 0])])
        other = np.array([angles[0] + np.pi, np.pi - y, angles[2] + np.pi])
        last = result[-1] if result else np.zeros(3)
        near = [a + 2 * np.pi * np.round((last - a) / (2 * np.pi)) for a in (angles, other)]
        result.append(min(near, key=lambda a: np.abs(a - last).sum()))
    return np.array(result)


def turn(axis, angle):
    c, s = np.cos(angle), np.sin(angle)
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


def frame(first, second):
    """An orthonormal basis along ``first`` that leans towards ``second``."""
    first = first / np.linalg.norm(first)
    second = second - first * (first @ second)
    second = second / np.linalg.norm(second)
    return np.stack([first, second, np.cross(first, second)], 1)


def keys(bone, local, down):
    """The angles that are left to add once the pose track has lowered the arm."""
    if bone in down:
        local = turn("z", -down[bone]) @ local
    return np.round(euler(local), 3)


def resample(values, count):
    """Rotations are close together at 30 fps, so blending the matrices and squaring them up again is enough."""
    at = np.linspace(0, len(values) - 1, count)
    low = np.floor(at).astype(int)
    high = np.minimum(low + 1, len(values) - 1)
    part = (at - low).reshape((-1,) + (1,) * (values.ndim - 1))
    mixed = values[low] * (1 - part) + values[high] * part
    if values.ndim == 4:
        u, _, vt = np.linalg.svd(mixed)
        mixed = u @ vt
    return mixed


def drive(bones, down, hips=0.72, wheel=(0.0, 0.24, 0.34), radius=0.16, tilt=0.45, lock=0.95):
    """A driver whose hips sit ``hips`` above the road; the wheel stands up and in front of them."""
    seat = np.array([bones["hips"][0], hips, bones["hips"][2]])
    poses = []
    for step in range(21):
        steer = (step - 10) / 10
        pose = {"hips": turn("x", 0.16), "spine": turn("x", -0.05), "chest": turn("z", 0.06 * steer),
                "neck": turn("x", -0.08), "head": turn("y", 0.35 * steer) @ turn("z", 0.08 * steer)}
        body = pose["hips"] @ pose["spine"] @ pose["chest"]
        for side, s in (("left", -1), ("right", 1)):
            pose[side + "UpperLeg"] = turn("x", 1.2) @ turn("z", s * 0.08)
            pose[side + "LowerLeg"] = turn("x", -0.62)
            pose[side + "Foot"] = turn("x", -0.2)
            shoulder = seat + body @ (bones[side + "UpperArm"] - bones["hips"])
            # Hands at a quarter to three, carried along by the wheel.
            angle = np.pi / 2 * (1 - s) + steer * lock
            rim = turn("x", -tilt) @ np.array([np.cos(angle), np.sin(angle), 0]) * radius
            target = seat + [wheel[0], wheel[1], -wheel[2]] + rim
            upper = np.linalg.norm(bones[side + "LowerArm"] - bones[side + "UpperArm"])
            fore = np.linalg.norm(bones[side + "Hand"] - bones[side + "LowerArm"])
            reach = target - shoulder
            length = min(np.linalg.norm(reach), (upper + fore) * 0.995)
            along = frame(reach, np.array([s * 0.8, -1.0, 0.0]))  # elbows out and down
            bend = np.arccos((upper ** 2 + length ** 2 - fore ** 2) / (2 * upper * length))
            first = along @ [np.cos(bend), np.sin(bend), 0]
            second = along[:, 0] * length - first * upper
            rest = frame(np.array([s, 0.0, 0.0]), np.array([0.0, 0.0, -1.0]))
            arm = frame(first, second) @ rest.T
            hand = frame(second, np.cross(np.cross(first, second), second)) @ rest.T
            pose[side + "UpperArm"] = body.T @ arm
            pose[side + "LowerArm"] = arm.T @ hand
        poses.append(pose)
    tracks = {bone: keys(bone, [pose[bone] for pose in poses], down) for bone in poses[0]}
    offset = np.round(seat - bones["hips"], 4).tolist()
    return [{"b": {bone: track[i].tolist() for bone, track in tracks.items()}, "h": offset} for i in range(21)]


def bake(take, cut, seconds, bones, down):
    data = np.load(take)
    positions, rotations = data["p"].astype(float), data["r"].astype(float)
    standing = np.percentile(positions[:, 0, 1], 95)
    if cut:
        first, last = (int(round(float(value) * 30)) for value in cut.split("-"))
        positions, rotations = positions[first:last + 1], rotations[first:last + 1]
    count = int(round(seconds * 30)) + 1 if seconds else len(positions)
    hips, rotations = resample(positions[:, 0], count), resample(rotations, count)
    offset = (hips - [hips[:, 0].mean(), standing, hips[:, 2].mean()]) * (bones["hips"][1] / standing) @ FLIP
    tracks = {}
    for bone, joint, parent in BONES:
        if bone in bones:
            local = rotations[:, JOINTS[joint]]
            if parent:
                local = np.swapaxes(rotations[:, JOINTS[parent]], 1, 2) @ local
            tracks[bone] = keys(bone, FLIP @ local @ FLIP, down)
    return [{"b": {bone: track[i].tolist() for bone, track in tracks.items()}, "h": np.round(offset[i], 4).tolist()}
            for i in range(count)]


def main():
    bones, down = avatar(sys.argv[1])
    moves = {}
    for argument in sys.argv[3:]:
        name, _, take = argument.partition("=")
        if take == "drive":
            moves[name] = drive(bones, down)
        else:
            take, _, seconds = take.partition("~")
            take, _, cut = take.partition("@")
            moves[name] = bake(take, cut, float(seconds) if seconds else 0, bones, down)
        print(f"{name}: {len(moves[name])} frames")
    with open(sys.argv[2], "w", encoding="utf-8", newline="\n") as file:
        json.dump(moves, file, separators=(",", ":"))


if __name__ == "__main__":
    main()
