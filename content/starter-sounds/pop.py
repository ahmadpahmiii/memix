#!/usr/bin/env python3
"""Makes the Pop sound (L-39), our own: python3 content/starter-sounds/pop.py pop-source.wav, then scripts/audio/normalize.sh pop-source.wav pop.m4a"""
import sys
import wave

import numpy as np

RATE = 48000
t = np.arange(int(RATE * .14)) / RATE
# A drop falling into water: a tone that climbs fast and dies fast, with a soft second harmonic.
phase = 2 * np.pi * np.cumsum(420 + 900 * (1 - np.exp(-t / .022))) / RATE
sound = (np.sin(phase) + .18 * np.sin(2 * phase)) * np.minimum(t / .003, 1) * np.exp(-t / .028) * np.minimum((t[-1] - t) / .01, 1)
with wave.open(sys.argv[1], "wb") as out:
    out.setnchannels(1)
    out.setsampwidth(2)
    out.setframerate(RATE)
    out.writeframes((sound / abs(sound).max() / 1.4 * 32767).astype("<i2").tobytes())
