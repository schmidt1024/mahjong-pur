"""Synthesises the game's sounds, so no third-party audio is shipped. Usage: make_sounds.py OUTDIR"""
import math, random, struct, sys, wave

RATE = 44100
random.seed(5)


def clack(freq, length, gain):
    n = int(RATE * length)
    return [gain * math.exp(-i / RATE * 70) * (0.6 * math.sin(2 * math.pi * freq * i / RATE)
            + 0.25 * math.sin(2 * math.pi * freq * 2.7 * i / RATE)
            + 0.3 * random.uniform(-1, 1) * math.exp(-i / RATE * 300)) for i in range(n)]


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


save("pick", clack(1150, 0.09, 0.5))
save("match", mix([(0, clack(1500, 0.09, 0.5)), (0.035, clack(1900, 0.09, 0.4)), (0.03, bell(1318, 0.35, 0.16))]))
save("lose", mix([(0, bell(311, 0.5, 0.3)), (0.16, bell(233, 0.7, 0.3))]))
save("win", mix([(k * 0.11, bell(f, 0.9, 0.22)) for k, f in enumerate([523, 659, 784, 1047, 1318])]))
