"""Original 120 BPM cue. All oscillators and percussion synthesized locally."""

import wave
import numpy as np


def score(extended=False):
    length = 34 if extended else 18
    sr = 48000
    rng = np.random.default_rng(14)
    mix = np.zeros((sr * length, 2))

    def add(start, duration, vol, voice, n=60, pan=0):
        i = round(start * sr)
        t = np.arange(min(round(duration * sr), len(mix) - i)) / sr
        f = 440 * 2 ** ((n - 69) / 12)
        p = 2 * np.pi * t * f
        if voice == "pluck":
            a = (
                np.sin(p + 1.7 * np.sin(2 * p) * np.exp(-16 * t))
                + 0.24 * np.sin(2.002 * p)
                + 0.12 * np.sin(3 * p)
            )
            a *= np.exp(-5 * t)
        if voice == "bass":
            a = (np.sin(p) + 0.32 * np.sin(2 * p) + 0.13 * np.sin(3 * p)) * np.exp(
                -2.3 * t
            )
        if voice == "keys":
            a = (np.sin(p) + 0.45 * np.sin(p * 1.004) + 0.17 * np.sin(2 * p)) * np.exp(
                -1.9 * t
            )
        if voice == "kick":
            a = np.sin(2 * np.pi * (52 * t + 3.8 * (1 - np.exp(-39 * t)))) * np.exp(
                -10 * t
            )
        if voice in ("hat", "snap", "sweep"):
            a = rng.standard_normal(len(t))
            if voice == "hat":
                a = np.diff(a, prepend=0) * np.exp(-46 * t)
            elif voice == "snap":
                a = (
                    np.convolve(a, np.ones(7) / 3, "same") + 0.6 * np.sin(1140 * t)
                ) * np.exp(-21 * t)
            else:
                a = (
                    np.convolve(a, np.ones(34) / 6, "same")
                    * np.sin(np.pi * t / duration) ** 4
                )
        if voice == "pop":
            a = np.sin(p * (1 + 0.25 * np.exp(-35 * t))) * np.exp(-24 * t)
        a *= np.minimum(1, t / (0.022 if voice == "keys" else 0.002)) * np.minimum(
            1, (duration - t) / 0.043
        )
        mix[i : i + len(t)] += vol * a[:, None] * np.sqrt([1 - pan, 1 + pan])

    harmony = [
        (38, [57, 61, 64, 66]),
        (35, [54, 57, 61, 62]),
        (31, [54, 57, 59, 62]),
        (33, [52, 55, 59, 61]),
        (38, [57, 61, 64, 66]),
        (35, [54, 57, 61, 62]),
        (31, [54, 57, 59, 62]),
        (33, [52, 55, 59, 61]),
        (38, [54, 57, 61, 64]),
    ]
    order = list(range(9))
    if extended:
        order[4:4] = [4, 5, 2, 3]
        order[-1:-1] = [0, 1, 6, 7]
    for position, bar in enumerate(order):
        root, chord = harmony[bar]
        b = position * 2
        for j, n in enumerate(chord):
            add(b + 0.013 * j, 1.95, 0.078, "keys", n, (j - 1.5) * 0.36)
        for v in [0, 0.75, 1.5] if bar < 8 else [0]:
            add(b + v, 0.44, 0.245, "bass", root + (12 if v == 1.5 else 0))
        if bar < 8 and not (extended and position in [5, 12]):
            for v in [0, 1, 1.75] if bar % 2 else [0, 0.75, 1.25]:
                add(b + v, 0.42, 0.39, "kick")
            for v in [0.5, 1.5]:
                add(b + v, 0.21, 0.145, "snap")
            for v in [0.25, 0.625, 0.875, 1.25, 1.75]:
                add(
                    b + v,
                    0.13,
                    0.042 if v % 1 == 0.25 else 0.022,
                    "hat",
                    pan=rng.uniform(-0.5, 0.5),
                )
        for j, v in enumerate(
            [
                [0, 0.5, 1, 1.5],
                [0.25, 0.75, 1.5],
                [0.25, 0.5, 1.25],
                [0.5, 0.875, 1.25, 1.625],
                [0, 0.75, 1, 1.375, 1.75],
                [0.125, 0.5, 1.25],
                [0, 0.75, 1.5],
                [0, 0.5, 1, 1.25, 1.5],
                [0],
            ][bar]
        ):
            note = chord[[1, 2, 3, 0, 2][j]] + 12
            add(b + v, 0.95, 0.127, "pluck", note, 0.18)
            add(b + v + 0.375, 0.7, 0.034, "pluck", note, -0.55)
    for t in [3, 9, 17, 20, 23, 31] if extended else [3, 9, 12, 15]:
        add(t - 0.31, 0.54, 0.101, "sweep")
    cues = [
        (1, 76),
        (1.5, 69),
        (3.45, 71),
        (4.22, 81),
        (6.73, 69),
        (7.34, 73),
        (7.69, 76),
    ]
    if extended:
        cues += [
            (10, 74),
            (11.5, 71),
            (14.55, 78),
            (14.85, 81),
            (20.7, 71),
            (21.46, 74),
            (24.25, 74),
            (25.5, 78),
            (26.75, 81),
            (28.5, 76),
            (30, 81),
        ]
    else:
        cues += [(12.7, 71), (13.46, 74)]
    for t, n in cues:
        add(t, 0.2, 0.18, "pop", n)
    mix *= np.clip((length - np.arange(len(mix)) / sr) / 0.7, 0, 1)[:, None]
    with wave.open("extended.wav" if extended else "score.wav", "wb") as w:
        w.setparams((2, 2, sr, 0, "NONE", ""))
        w.writeframes((np.tanh(mix * 1.42) * 28600).astype("<i2").tobytes())
