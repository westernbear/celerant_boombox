#!/usr/bin/env python3
"""Synthesises the original CC0 instrumental bed for the Magic MV recreation.

202s at 126 BPM, structure mapped to the reference AMV's beat grid:
intro / verse / pre-hook / hook / break / verse 2 / pre-hook / hook 2 / break 2 /
final chorus A (stripped) / final chorus B (full) / outro. Pure stdlib, deterministic.
"""
import array
import math
import random
import struct
import sys
import wave
from pathlib import Path

SR = 44100
BPM = 126.0
BEAT = 60.0 / BPM
DURATION = 202.0
N = int(SR * DURATION)
TAU = 2.0 * math.pi


def hz(midi):
    return 440.0 * (2.0 ** ((midi - 69) / 12.0))


# I - V - vi - IV in A major (per 4-beat bar).
CHORDS = [
    (57, 61, 64),  # A  (A3 C#4 E4)
    (52, 56, 59),  # E  (E3 G#3 B3)
    (54, 57, 61),  # F#m(F#3 A3 C#4)
    (50, 54, 57),  # D  (D3 F#3 A3)
]
ROOTS = [45, 40, 42, 38]  # bass roots one octave below

# Section boundaries in beats (aligned to the reference cut structure).
INTRO = 34
VERSE1 = 67
PRE1 = 97
HOOK1 = 141
BREAK1 = 164
VERSE2 = 194
PRE2 = 225
HOOK2 = 253
BREAK2 = 289
FINAL_A = 322
FINAL_B = 419
OUTRO = 424

SECTIONS = [
    ("intro", 0, INTRO),
    ("verse1", INTRO, VERSE1),
    ("pre1", VERSE1, PRE1),
    ("hook1", PRE1, HOOK1),
    ("break1", HOOK1, BREAK1),
    ("verse2", BREAK1, VERSE2),
    ("pre2", VERSE2, PRE2),
    ("hook2", PRE2, HOOK2),
    ("break2", HOOK2, BREAK2),
    ("finalA", BREAK2, FINAL_A),
    ("finalB", FINAL_A, FINAL_B),
    ("outro", FINAL_B, OUTRO),
]

# Original lead melody: (beat offset in 16-beat phrase, midi, length in beats).
MELODY = [
    (0.0, 76, 1.5), (1.5, 73, 0.5), (2.0, 76, 1.0), (3.0, 81, 1.0),
    (4.0, 78, 1.5), (5.5, 76, 0.5), (6.0, 73, 2.0),
    (8.0, 74, 1.0), (9.0, 78, 1.0), (10.0, 81, 1.5), (11.5, 78, 0.5),
    (12.0, 76, 1.0), (13.0, 74, 1.0), (14.0, 73, 2.0),
]
MELODY_B = [
    (0.0, 81, 1.0), (1.0, 78, 1.0), (2.0, 76, 1.5), (3.5, 78, 0.5),
    (4.0, 81, 1.0), (5.0, 85, 1.0), (6.0, 83, 1.5), (7.5, 81, 0.5),
    (8.0, 78, 1.0), (9.0, 81, 1.0), (10.0, 78, 1.5), (11.5, 76, 0.5),
    (12.0, 74, 1.0), (13.0, 76, 1.0), (14.0, 73, 2.0),
]

master = array.array("f", [0.0]) * N


def mix(start_sec, samples):
    start = int(start_sec * SR)
    if start >= N:
        return
    end = min(N, start + len(samples))
    for i in range(start, end):
        master[i] += samples[i - start]


def env_ar(t, dur, attack, release):
    if t < attack:
        return t / attack
    if t > dur - release:
        return max(0.0, (dur - t) / release)
    return 1.0


def pad_note(midi, dur, amp):
    length = int(dur * SR)
    f = hz(midi)
    buf = [0.0] * length
    attack = min(0.45, dur * 0.4)
    release = min(0.6, dur * 0.5)
    for i in range(length):
        t = i / SR
        e = env_ar(t, dur, attack, release)
        # Soft detuned triangle/sine blend, slow chorus.
        detune = 1.0 + 0.0025 * math.sin(TAU * 0.23 * t)
        phase = TAU * f * t
        s = math.sin(phase * detune) + 0.35 * math.sin(phase * 2.0) + 0.18 * math.sin(phase * 0.5)
        buf[i] = s * e * amp * 0.25
    return buf


def pluck_note(midi, dur, amp, bright=1.0):
    length = int(dur * SR)
    f = hz(midi)
    buf = [0.0] * length
    decay = 4.5 / max(dur, 0.08)
    for i in range(length):
        t = i / SR
        e = math.exp(-decay * t)
        phase = TAU * f * t
        s = math.sin(phase) + 0.45 * bright * math.sin(2.0 * phase) + 0.2 * bright * math.sin(3.0 * phase)
        attack = min(1.0, t / 0.004)
        buf[i] = s * e * attack * amp * 0.32
    return buf


def bell_note(midi, dur, amp):
    length = int(dur * SR)
    f = hz(midi)
    buf = [0.0] * length
    for i in range(length):
        t = i / SR
        e = math.exp(-3.2 * t / max(dur, 0.1)) * min(1.0, t / 0.003)
        phase = TAU * f * t
        s = math.sin(phase) + 0.5 * math.sin(phase * 2.76) * math.exp(-6.0 * t)
        buf[i] = s * e * amp * 0.24
    return buf


def bass_note(midi, dur, amp):
    length = int(dur * SR)
    f = hz(midi)
    buf = [0.0] * length
    for i in range(length):
        t = i / SR
        e = env_ar(t, dur, 0.008, min(0.08, dur * 0.4))
        phase = TAU * f * t
        s = math.sin(phase) + 0.4 * math.sin(phase * 2.0) + 0.12 * math.sin(phase * 3.0)
        buf[i] = s * e * amp * 0.34
    return buf


def lead_note(midi, dur, amp, vibrato=0.006):
    length = int(dur * SR)
    f = hz(midi)
    buf = [0.0] * length
    for i in range(length):
        t = i / SR
        e = env_ar(t, dur, 0.02, min(0.12, dur * 0.35))
        vib = 1.0 + vibrato * math.sin(TAU * 5.2 * t) * min(1.0, t / 0.18)
        phase = TAU * f * vib * t
        s = math.sin(phase) + 0.3 * math.sin(phase * 2.0) + 0.12 * math.sin(phase * 3.0)
        buf[i] = s * e * amp * 0.26
    return buf


def noise_burst(dur, amp, decay, highpass=0.0):
    length = int(dur * SR)
    buf = [0.0] * length
    rng = random.Random(7 + length)
    prev = 0.0
    for i in range(length):
        t = i / SR
        raw = rng.uniform(-1.0, 1.0)
        if highpass > 0.0:
            hp = raw - prev
            prev = raw
            raw = hp * highpass
        e = math.exp(-decay * t) * min(1.0, t / 0.002)
        buf[i] = raw * e * amp
    return buf


def kick(amp=1.0):
    length = int(0.24 * SR)
    buf = [0.0] * length
    phase = 0.0
    for i in range(length):
        t = i / SR
        freq = 46.0 + 90.0 * math.exp(-28.0 * t)
        phase += TAU * freq / SR
        e = math.exp(-15.0 * t)
        buf[i] = (math.sin(phase) * e + 0.25 * math.exp(-120.0 * t) * math.sin(phase * 4.0)) * amp * 0.55
    return buf


def snare(amp=1.0):
    length = int(0.2 * SR)
    buf = [0.0] * length
    rng = random.Random(21)
    prev = 0.0
    phase = 0.0
    for i in range(length):
        t = i / SR
        raw = rng.uniform(-1.0, 1.0)
        hp = (raw - prev) * 0.7
        prev = raw
        phase += TAU * 185.0 / SR
        e = math.exp(-20.0 * t)
        buf[i] = (hp * 0.6 + math.sin(phase) * 0.35) * e * amp * 0.34
    return buf


def hat(amp=1.0, open_hat=False):
    dur = 0.22 if open_hat else 0.06
    length = int(dur * SR)
    buf = [0.0] * length
    rng = random.Random(33)
    prev = 0.0
    decay = 14.0 if open_hat else 70.0
    for i in range(length):
        t = i / SR
        raw = rng.uniform(-1.0, 1.0)
        hp = raw - prev
        prev = raw
        buf[i] = hp * math.exp(-decay * t) * amp * 0.16
    return buf


def crash(amp=1.0):
    return noise_burst(1.6, amp * 0.3, 2.6, highpass=0.85)


def riser(dur, amp):
    length = int(dur * SR)
    buf = [0.0] * length
    rng = random.Random(41)
    prev = 0.0
    for i in range(length):
        t = i / SR
        raw = rng.uniform(-1.0, 1.0)
        hp = (raw - prev) * 0.8
        prev = raw
        e = (t / dur) ** 2.2
        buf[i] = hp * e * amp * 0.22
    return buf


def chord_at(beat):
    return int(beat // 4) % 4


def section_at(beat):
    for name, a, b in SECTIONS:
        if a <= beat < b:
            return name
    return "outro"


def main():
    out_path = Path(sys.argv[1] if len(sys.argv) > 1 else "assets/mv/magic_dawn.wav")
    rng = random.Random(126)
    beat_count = int(DURATION / BEAT) + 1

    # ---- pads and arps per bar ----
    for bar in range(int(DURATION / (4 * BEAT)) + 1):
        bar_beat = bar * 4.0
        if bar_beat >= OUTRO:
            break
        name = section_at(bar_beat)
        chord = CHORDS[chord_at(bar_beat)]
        bar_sec = bar_beat * BEAT
        bar_len = 4.0 * BEAT
        pad_amp = {
            "intro": 0.85, "verse1": 0.55, "pre1": 0.62, "hook1": 0.72, "break1": 0.9,
            "verse2": 0.6, "pre2": 0.66, "hook2": 0.74, "break2": 0.9, "finalA": 0.8,
            "finalB": 0.95, "outro": 0.9,
        }.get(name, 0.6)
        for note in chord:
            mix(bar_sec, pad_note(note, bar_len * 1.02, pad_amp))
        # High shimmer pad an octave up in soft sections.
        if name in ("intro", "break1", "break2", "finalA", "outro"):
            for note in chord:
                mix(bar_sec, pad_note(note + 12, bar_len * 1.02, pad_amp * 0.35))

        # Arpeggio pattern (8th notes) in groove sections, 16th bells in soft sections.
        if name in ("intro", "break1", "break2", "outro"):
            arp = [chord[0] + 24, chord[1] + 24, chord[2] + 24, chord[1] + 24]
            for step in range(8):
                if step % 2 == 0 and (name != "intro" or bar >= 1):
                    note = arp[(step // 2) % len(arp)]
                    mix(bar_sec + step * BEAT * 0.5, bell_note(note, 0.9, 0.55))
            if name == "break2" and bar_beat >= BREAK2 + 8:
                for step in range(16):
                    mix(bar_sec + step * BEAT * 0.25,
                        bell_note(chord[step % 3] + 24, 0.45, 0.3 + 0.25 * step / 16.0))
        elif name != "finalA":
            arp = [chord[0] + 12, chord[1] + 12, chord[2] + 12, chord[1] + 12,
                   chord[0] + 24, chord[1] + 24, chord[2] + 24, chord[1] + 24]
            for step in range(8):
                note = arp[step % len(arp)]
                amp = 0.5 if name in ("verse1", "verse2") else 0.62
                mix(bar_sec + step * BEAT * 0.5, pluck_note(note, 0.42, amp, bright=0.8))
        else:
            for step in range(8):
                note = [chord[0] + 12, chord[2] + 12][step % 2]
                mix(bar_sec + step * BEAT * 0.5, pluck_note(note, 0.5, 0.45, bright=0.6))

        # Bass.
        if name in ("pre1", "hook1", "verse2", "pre2", "hook2", "finalB"):
            root = ROOTS[chord_at(bar_beat)]
            pattern = [(0.0, 1.4), (1.5, 0.5), (2.0, 1.0), (3.0, 0.5), (3.5, 0.5)]
            for off, length in pattern:
                mix(bar_sec + off * BEAT, bass_note(root, length * BEAT * 0.95, 0.9))
        elif name in ("verse1", "finalA"):
            root = ROOTS[chord_at(bar_beat)]
            mix(bar_sec, bass_note(root, BEAT * 1.8, 0.6))
            mix(bar_sec + 2 * BEAT, bass_note(root, BEAT * 1.8, 0.55))

        # Drums.
        if name in ("pre1", "pre2"):
            mix(bar_sec, kick(0.8))
            mix(bar_sec + 2 * BEAT, kick(0.8))
            for step in range(8):
                mix(bar_sec + step * BEAT * 0.5, hat(0.55 if step % 2 == 0 else 0.35))
            if bar_beat >= (VERSE1 if name == "pre1" else VERSE2) + 16:
                mix(bar_sec + 1 * BEAT, snare(0.55))
                mix(bar_sec + 3 * BEAT, snare(0.55))
        elif name in ("hook1", "hook2", "finalB"):
            for b in range(4):
                mix(bar_sec + b * BEAT, kick(1.0 if b in (0, 2) else 0.8))
            mix(bar_sec + 1 * BEAT, snare(0.95))
            mix(bar_sec + 3 * BEAT, snare(0.95))
            for step in range(16):
                amp = 0.6 if step % 4 == 0 else (0.42 if step % 2 == 0 else 0.3)
                mix(bar_sec + step * BEAT * 0.25, hat(amp, open_hat=(step == 14 and bar % 2 == 1)))
            if bar % 4 == 0:
                mix(bar_sec, crash(0.9))
        elif name == "verse2":
            mix(bar_sec, kick(0.85))
            mix(bar_sec + 2.5 * BEAT, kick(0.7))
            mix(bar_sec + 2 * BEAT, snare(0.6))
            for step in range(16):
                mix(bar_sec + step * BEAT * 0.25, hat(0.35 if step % 4 == 0 else 0.2))
        elif name == "verse1":
            mix(bar_sec, kick(0.6))
            mix(bar_sec + 2 * BEAT, kick(0.55))
            for step in range(8):
                mix(bar_sec + step * BEAT * 0.5, hat(0.22))
        elif name == "finalA":
            mix(bar_sec, kick(0.7))
            mix(bar_sec + 2 * BEAT, snare(0.5))
            for step in range(8):
                mix(bar_sec + step * BEAT * 0.5, hat(0.3))
        elif name == "break1" and bar_beat >= HOOK1 + 12:
            mix(bar_sec, kick(0.5))
            mix(bar_sec + 2 * BEAT, kick(0.45))

    # ---- lead melody in hooks and final chorus ----
    def render_melody(start_beat, end_beat, phrase, amp, octave=0):
        phrase_len = 16.0
        b = start_beat
        while b + phrase_len <= end_beat + 0.01:
            for off, midi, length in phrase:
                mix((b + off) * BEAT, lead_note(midi + octave, length * BEAT * 0.96, amp))
            b += phrase_len

    render_melody(PRE1, HOOK1, MELODY, 0.85)
    render_melody(PRE2, HOOK2, MELODY, 0.85)
    render_melody(BREAK2, FINAL_A, MELODY, 0.6)
    render_melody(FINAL_A, FINAL_B, MELODY_B, 0.95)
    render_melody(FINAL_A, FINAL_B, MELODY_B, 0.42, octave=12)
    # Soft bell counter-melody in the intro.
    for off, midi, length in MELODY[:8]:
        mix((4 + off) * BEAT, bell_note(midi + 12, length * BEAT, 0.45))

    # ---- risers into section downbeats ----
    for boundary, length_beats in ((INTRO, 4), (PRE1, 4), (HOOK1, 4), (BREAK1, 2),
                                   (VERSE2, 2), (PRE2, 4), (HOOK2, 4), (FINAL_A, 4),
                                   (FINAL_B, 4)):
        dur = length_beats * BEAT
        mix(boundary * BEAT - dur, riser(dur, 1.0))
        mix(boundary * BEAT, crash(1.0))

    # ---- master fade in/out and normalise ----
    fade_in = int(0.9 * SR)
    fade_out = int(2.4 * SR)
    for i in range(fade_in):
        master[i] *= i / fade_in
    for i in range(fade_out):
        master[N - 1 - i] *= i / fade_out
    peak = max(1e-6, max(abs(v) for v in master))
    gain = 0.86 / peak
    pcm = array.array("h", [0] * N)
    for i in range(N):
        v = max(-1.0, min(1.0, master[i] * gain))
        pcm[i] = int(v * 32767)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    with wave.open(str(out_path), "wb") as wav:
        wav_n = 2
        wav.setnchannels(wav_n)
        wav.setsampwidth(2)
        wav.setframerate(SR)
        stereo = array.array("h", [0]) * (N * 2)
        stereo[0::2] = pcm
        stereo[1::2] = pcm
        wav.writeframes(stereo.tobytes())
    print(f"wrote {out_path} ({out_path.stat().st_size} bytes, {DURATION:.1f}s, {BPM:.0f} BPM)")


if __name__ == "__main__":
    main()
