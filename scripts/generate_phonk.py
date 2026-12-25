"""Synthesise the drift-phonk soundtrack of the "Night Shift" film. Original composition, CC0 1.0.

    python scripts/generate_phonk.py assets/mv/night_shift.wav

Everything is made from oscillators and noise: a TR-808 style cowbell (two square waves 1 : 1.48), a sliding 808 that is
driven into clipping, and noise drums. One beat lasts exactly 14 frames at 30 fps, so cuts can sit on the beat.
"""
from __future__ import annotations

import sys
import wave

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

SR = 48000
BEAT = 14 / 30.0
STEP = BEAT / 4
BAR = BEAT * 4
ROOT = 46.249  # F#1
RNG = np.random.default_rng(26)

# (first bar, bars, name)
SECTIONS = [(0, 4, "intro"), (4, 4, "build"), (8, 8, "drop"), (16, 4, "break"), (20, 8, "drop2"), (28, 1, "end")]
BARS = 29
DRIVE = 0.42
LENGTH = int((BARS * BAR + 1.0) * SR)

BASS_ROOTS = [0, 0, -4, 1]
RIFF_A = [(0, 0), (3, 0), (6, 0), (8, 3), (10, 0), (12, -2), (14, 1),
          (16, 0), (19, 0), (22, 0), (24, 3), (26, 5), (28, 3), (30, 1)]
RIFF_B = [(0, 0), (3, 0), (6, 0), (8, 3), (10, 0), (12, -2), (14, 1),
          (16, 7), (18, 6), (20, 5), (22, 3), (24, 1), (26, 3), (28, 1), (30, -2)]


def band(signal, low=None, high=None, order=2):
    if low and high:
        sos = butter(order, [low, high], "band", fs=SR, output="sos")
    elif low:
        sos = butter(order, low, "high", fs=SR, output="sos")
    else:
        sos = butter(order, high, "low", fs=SR, output="sos")
    return sosfilt(sos, signal)


def seconds(n):
    return np.arange(int(n * SR)) / SR


def noise(n):
    return RNG.uniform(-1, 1, int(n * SR))


def square(freq, t):
    out = np.zeros_like(t)
    k = 1
    while k * freq < 15000:
        out += np.sin(2 * np.pi * k * freq * t) / k
        k += 2
    return out * 4 / np.pi


_bells: dict = {}


def cowbell(semitone, length=0.34):
    key = (semitone, length)
    if key not in _bells:
        t = seconds(length)
        f = ROOT * 16 * 2 ** (semitone / 12)
        tone = 0.6 * square(f, t) + 0.55 * square(f * 1.4815, t)
        envelope = 0.65 * np.exp(-t / 0.018) + 0.5 * np.exp(-t / 0.13)
        envelope *= np.minimum(1, (length - t) / 0.02)
        body = band(tone * envelope, 500, 9000, 1)
        _bells[key] = np.tanh(2.6 * body) * 0.55
    return _bells[key]


def kick():
    t = seconds(0.30)
    phase = 2 * np.pi * np.cumsum(47 + 150 * np.exp(-t / 0.022) + 500 * np.exp(-t / 0.003)) / SR
    return np.tanh(3.2 * np.sin(phase) * np.exp(-t / 0.13)) * np.minimum(1, (0.30 - t) / 0.05)


def clap():
    t = seconds(0.28)
    hits = sum(np.exp(-np.maximum(t - d, 0) / 0.007) * (t >= d) for d in (0, 0.010, 0.021))
    tail = np.exp(-np.maximum(t - 0.03, 0) / 0.075) * (t >= 0.03)
    body = np.sin(2 * np.pi * 190 * t) * np.exp(-t / 0.045)
    return np.tanh(2.4 * (band(noise(0.28), 900, 7500, 1) * (0.7 * hits + 0.8 * tail) + 0.7 * body)) * 0.8


def hat(length):
    t = seconds(length)
    metal = sum(square(f, t) for f in (2430, 3190, 4170, 5370)) * 0.18
    return band(noise(length) + metal, 7500, None, 3) * np.exp(-t / (length * 0.3)) * 0.8


def crash(length=2.6):
    t = seconds(length)
    return band(noise(length), 3000, None, 2) * np.exp(-t / 0.7) * 0.7


def boom(length=1.8):
    t = seconds(length)
    phase = 2 * np.pi * np.cumsum(30 + 60 * np.exp(-t / 0.12)) / SR
    return np.tanh(3 * np.sin(phase) * np.exp(-t / 0.5))


def bass(notes, length):
    """notes: [(start s, end s, semitone)]: one voice that slides between touching notes."""
    n = int(length * SR)
    pitch, gate = np.zeros(n), np.zeros(n)
    for start, end, semitone in notes:
        a, b = int(start * SR), min(n, int(end * SR))
        pitch[a:b] = semitone
        t = np.arange(b - a) / SR
        gate[a:b] = np.exp(-t / 0.55) * np.minimum(1, (b - a - np.arange(b - a)) / (0.012 * SR))
    glide = int(0.03 * SR)
    pitch = np.convolve(pitch, np.ones(glide) / glide)[:n]
    tone = np.sin(2 * np.pi * np.cumsum(ROOT * 2 ** (pitch / 12)) / SR)
    dirt = np.tanh(9 * tone * gate) + 0.25 * np.tanh(30 * tone * gate)
    return 0.55 * band(dirt, 32, 3200, 1) + 0.45 * tone * gate


def riser(length):
    t = seconds(length)
    x = t / length
    white = noise(length)
    out = sum(band(white, low, low * 2, 2) * np.exp(-((x - c) / 0.16) ** 2)
              for c, low in ((0.15, 400), (0.4, 900), (0.65, 2000), (0.9, 4500)))
    tone = np.sin(2 * np.pi * np.cumsum(ROOT * 4 * 2 ** (x * 2)) / SR)
    return (out * 1.4 + 0.25 * np.tanh(3 * tone)) * x ** 2


def rev(length=1.8):
    """An engine that revs up."""
    t = seconds(length)
    x = t / length
    f = 48 + 150 * x ** 1.6 * (1 - 0.25 * np.exp(-((x - 0.55) / 0.05) ** 2))
    phase = np.cumsum(f) / SR
    saw = 2 * (phase % 1) - 1
    chop = 0.6 + 0.4 * np.sign(np.sin(2 * np.pi * phase / 2))
    return band(np.tanh(4 * saw * chop + 0.4 * noise(length)), 70, 2600, 1) * np.minimum(1, t / 0.2) * (0.4 + 0.6 * x)


def screech(length=0.9):
    """Tyres that lose grip."""
    t = seconds(length)
    wander = band(noise(length), None, 14, 2) * 9
    f = 1180 + 160 * wander + 220 * np.exp(-t / 0.2)
    tone = sum(np.sin(2 * np.pi * np.cumsum(f * r) / SR) * a for r, a in ((1, 1), (1.51, 0.6), (2.02, 0.35)))
    return band(np.tanh(2 * tone) + 0.5 * noise(length), 800, 6000, 1) * np.minimum(1, t / 0.04) * np.exp(-t / 0.4)


def choir(length, semitones):
    t = seconds(length)
    out = np.zeros_like(t)
    for s in semitones:
        for detune in (-0.09, 0.0, 0.08):
            phase = np.cumsum(ROOT * 4 * 2 ** ((s + detune) / 12) * (1 + 0.004 * np.sin(2 * np.pi * 5.1 * t + s))) / SR
            out += 2 * (phase % 1) - 1
    formants = sum(band(out, f / 1.12, f * 1.12, 1) * a for f, a in ((560, 1.0), (880, 0.7), (2300, 0.25)))
    return formants * np.minimum(1, t / 0.5) * np.minimum(1, (length - t) / 0.5) * 0.16


def hey():
    t = seconds(0.20)
    phase = np.cumsum(ROOT * 4 * 2 ** (-2 * t)) / SR
    out = 2 * (phase % 1) - 1 + 0.3 * noise(0.20)
    return np.tanh(5 * sum(band(out, f / 1.15, f * 1.15, 1) * a for f, a in ((620, 1.0), (1500, 0.8), (2500, 0.4)))
                   * np.exp(-t / 0.07) * np.minimum(1, t / 0.008))


def room(signal, decay, seed):
    n = int(decay * 3 * SR)
    t = np.arange(n) / SR
    tail = np.random.default_rng(seed).normal(0, 1, n) * np.exp(-t / decay)
    return fftconvolve(signal, band(tail, 250, 6500, 1))[:len(signal)] / 38


def level():
    """How loud each section goes into the last clipper, in steps of 10 ms: the drops only hit when the rest holds back."""
    out = np.ones(LENGTH // (SR // 100) + 1)
    for first, count, name in SECTIONS:
        a, b = int(first * BAR * 100), int((first + count) * BAR * 100)
        start, stop = {"intro": (0.35, 0.5), "build": (0.5, 0.75), "break": (0.4, 0.55)}.get(name, (1, 1))
        out[a:b] = np.linspace(start, stop, b - a)
    return out


def compose():
    lead, low, drums, air, wash = (np.zeros(LENGTH) for _ in range(5))
    duck = np.ones(LENGTH)
    section = {bar: (name, bar - first) for first, count, name in SECTIONS for bar in range(first, first + count)}

    def put(bus, sound, at, gain=1.0):
        a = int(round(at * SR))
        b = min(LENGTH, a + len(sound))
        if b > a:
            bus[a:b] += sound[:b - a] * gain

    k, c, short, long = kick(), clap(), hat(0.05), hat(0.22)
    notes = []
    for bar in range(BARS):
        name, local = section[bar]
        at = bar * BAR
        drop = name in ("drop", "drop2")
        hot = name == "drop2"
        riff = (RIFF_B if local % 4 >= 2 else RIFF_A)
        last = {"build": local == 3, "break": local == 3}.get(name, False)
        # cowbell
        if name != "end":
            for step, semitone in riff:
                if step // 16 != local % 2:
                    continue
                s = step % 16
                if last and s >= 12:
                    continue
                gain = {"intro": 0.45, "build": 0.6, "drop": 0.8, "break": 0.4, "drop2": 0.8}[name]
                put(lead, cowbell(semitone), at + s * STEP, gain)
                if hot or (name == "drop" and local >= 4):
                    put(lead, cowbell(semitone + 12, 0.2), at + s * STEP, 0.28)
        # drums
        if drop:
            fill = local == 7
            for beat in range(4):
                if not (fill and beat == 3):
                    put(drums, k, at + beat * BEAT, 1.0)
                    a = int((at + beat * BEAT) * SR)
                    t = np.arange(int(BEAT * SR)) / SR
                    duck[a:a + len(t)] = np.minimum(duck[a:a + len(t)], 1 - 0.75 * np.exp(-t / 0.085))
                put(drums, long, at + (beat + 0.5) * BEAT, 0.30)
            put(drums, k, at + 14 * STEP, 0.7)
            for beat in (1, 3):
                put(drums, c, at + beat * BEAT, 0.85)
            for s in range(16):
                put(drums, short, at + s * STEP, 0.10 + 0.10 * (s % 4 == 2) + 0.05 * hot)
            if local % 4 == 3:
                for i in range(6):
                    put(drums, short, at + 14 * STEP + i * STEP / 3, 0.22)
            if hot:
                put(wash, hey(), at + 3 * BEAT, 0.5)
                put(wash, hey(), at + 1.5 * BEAT, 0.3)
            if fill:
                for i in range(8):
                    put(drums, c, at + 3 * BEAT + i * STEP / 2, 0.25 + 0.06 * i)
        elif name == "build":
            rolls = {0: 1, 1: 1, 2: 2, 3: 4}[local]
            for i in range(4 * rolls):
                if not (last and i >= 3 * rolls):
                    put(drums, c, at + i * BEAT / rolls, 0.22 + 0.07 * local)
            for s in range(0, 16 if not last else 12, 2):
                put(drums, short, at + s * STEP, 0.22)
        elif name == "break":
            if not last:
                put(drums, k, at, 0.7)
                put(drums, c, at + 2 * BEAT, 0.55)
            for s in range(0, 16 if not last else 12, 4):
                put(drums, short, at + s * STEP, 0.16)
        # bass
        root = BASS_ROOTS[local % 4]
        if drop:
            spots = [(0, 3, 0), (3, 6, 0), (6, 8, 12), (8, 11, 0), (11, 12, 0), (12, 14, 0), (14, 16, 7 if local % 2 else 12)]
            notes += [(at + a * STEP, at + b * STEP, root + s) for a, b, s in spots]
        elif name == "break" and not last:
            notes.append((at, at + 3.5 * BEAT, root))
        if name in ("intro", "build", "break") and not last:
            put(air, choir(BAR + 0.5, {0: (0, 7, 15), -4: (-4, 3, 12), 1: (1, 8, 13)}[root]), at, 0.8)
    low += bass(notes, LENGTH / SR)[:LENGTH]

    for first, _, name in SECTIONS:
        at = first * BAR
        if name in ("drop", "drop2", "end"):
            put(wash, crash(), at, 0.55)
            put(low, boom(), at, 0.5 if name != "end" else 0.9)
        if name in ("drop", "drop2"):
            put(wash, screech(), at - 0.05, 0.28)
            put(wash, riser(2 * BAR), at - 2 * BAR - BEAT, 0.55)
            put(wash, rev(BAR), at - BAR - BEAT * 0.5, 0.42)
    put(low, boom(), 0, 0.5)

    crackle = np.where(RNG.random(LENGTH) > 0.9997, RNG.uniform(-1, 1, LENGTH), 0)
    air += band(crackle, 900, 9000, 1) * 0.5 + band(RNG.normal(0, 1, LENGTH), 400, 9000, 1) * 0.004

    # The intro and the break hear the cowbell through a closed filter.
    dark = band(lead, 300, 1300, 1) * 1.6
    mask = np.zeros(LENGTH)
    for first, count, name in SECTIONS:
        a, b = int(first * BAR * SR), int((first + count) * BAR * SR)
        if name == "intro":
            mask[a:b] = np.linspace(1, 0.55, b - a)
        elif name == "break":
            mask[a:b] = np.linspace(1, 0.3, b - a)
        elif name == "build":
            mask[a:b] = np.linspace(0.55, 0, b - a)
    lead = dark * mask + lead * (1 - mask)
    # lo-fi: 24 kHz, 11 bit
    lead = np.repeat(lead[::2], 2)[:LENGTH]
    lead = np.round(lead * 1024) / 1024

    left, right = [], []
    for side, seed in ((left, 1), (right, 2)):
        wet = room(lead, 0.22, seed) * 0.8 + room(wash + 0.25 * drums, 0.35, seed + 4) * 0.55 + room(air, 0.7, seed + 8) * 1.1
        mix = drums * 0.95 + (low * 0.9 + lead * 0.85 + air * 0.8 + wash * 0.75 + wet) * duck
        side.append(band(mix, 28, None, 2))
    out = np.stack([left[0], right[0]], 1)
    out *= np.repeat(level(), SR // 100)[:LENGTH, None]
    out = np.tanh(DRIVE * out / np.sqrt(np.mean(out[int(8 * BAR * SR):int(16 * BAR * SR)] ** 2)))
    end = int(BARS * BAR * SR)
    fade = np.ones(LENGTH)
    fade[end:] = np.linspace(1, 0, LENGTH - end) ** 2
    out *= fade[:, None]
    return out / np.abs(out).max() * 0.84


def main():
    path = sys.argv[1] if len(sys.argv) > 1 else "assets/mv/night_shift.wav"
    audio = compose()
    with wave.open(path, "wb") as file:
        file.setnchannels(2)
        file.setsampwidth(2)
        file.setframerate(SR)
        file.writeframes((audio * 32767).astype("<i2").tobytes())
    print(f"{path}: {len(audio) / SR:.2f} s, {60 / BEAT:.2f} BPM, {BARS} bars")


if __name__ == "__main__":
    main()
