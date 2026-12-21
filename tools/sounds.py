"""Synthesize the game's short sound effects with the Python standard library."""
from math import exp, pi, sin
from pathlib import Path
from struct import pack
import wave

RATE = 24000
dest = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
dest.mkdir(parents=True, exist_ok=True)


def chime(name, notes, spacing=.06, length=.24, volume=.32):
    samples = [0.] * int(RATE * (length + len(notes) * spacing))
    for index, note in enumerate(notes):
        for i in range(int(length * RATE)):
            t = i / RATE
            env = min(1, t * 280) * exp(-6.0 * t / length) * min(1, (length - t) * 100)
            phase = 2 * pi * note * (t + .001 * (1 - exp(-t * 75)))
            samples[int(index * spacing * RATE) + i] += env * (sin(phase) + .17 * sin(phase * 2.01))
    with wave.open(str(dest / (name + ".wav")), "wb") as out:
        out.setparams((1, 2, RATE, 0, "NONE", "not compressed"))
        out.writeframes(b"".join(pack("<h", int(max(-1, min(1, x*volume))*32767)) for x in samples))


chime("tap", [530], 0, .08, .26)
chime("pick", [653], 0, .15)
chime("match", [784, 988, 1175], .045, .29)
chime("tool", [440, 659, 880], .058, .25)
chime("win", [523, 659, 784, 1047, 988, 1175, 1319], .092, .6, .26)
chime("sheep", [880, 1319, 1175, 1568], .09, .37, .21)
chime("warning", [440, 349], .11, .34, .23)
