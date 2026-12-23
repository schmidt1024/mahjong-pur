"""Synthesises the sounds for a lost and a won game; the tiles come from cut_tiles.py. Usage: make_sounds.py OUTDIR"""
import math, struct, sys, wave

RATE = 44100


def bell(freq, length, gain):
    n = int(RATE * length)
    return [gain * min(1, i / 200) * math.exp(-i / RATE * 7) * (math.sin(2 * math.pi * freq * i / RATE)
            + 0.3 * math.sin(2 * math.pi * freq * 2.01 * i / RATE)) for i in range(n)]


def mix(parts):
    out = [0.0] * max(int(at * RATE) + len(s) for at, s in parts)
    for at, s in parts:
        for i, v in enumerate(s):
            out[int(at * RATE) + i] += v
    return out


def save(name, samples):
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(32000 * max(-1, min(1, v)))) for v in samples))


save("lose", mix([(0, bell(311, 0.5, 0.3)), (0.16, bell(233, 0.7, 0.3))]))
save("win", mix([(k * 0.11, bell(f, 0.9, 0.22)) for k, f in enumerate([523, 659, 784, 1047, 1318])]))
