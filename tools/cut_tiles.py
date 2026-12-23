"""Cuts the tile sounds out of tools/domino.mp3. Needs ffmpeg. Usage: cut_tiles.py OUTDIR

The recording is "Domino pieces 2" by Macif, CC0: https://freesound.org/people/Macif/sounds/329100/
"""
import math, pathlib, struct, subprocess, sys, wave

RATE = 44100
SOURCE = pathlib.Path(__file__).with_name("domino.mp3")
PICK_RMS, MATCH_RMS = 0.0788, 0.12162
PEAK = 0.8


def load(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(RATE), "-f", "s16le", "-"],
                         check=True, capture_output=True).stdout
    return [v / 32768 for v in struct.unpack(f"<{len(raw) // 2}h", raw)]


def cut(source, at, length=0.22):
    """From just before the hit at about `at` seconds, with short fades at both ends."""
    s = source[int((at - 0.01) * RATE):int((at + length) * RATE)]
    peak = max(map(abs, s))
    onset = next(i for i, v in enumerate(s) if abs(v) > 0.04 * peak)
    s = s[max(0, onset - 60):]
    n, fade_in, fade_out = len(s), min(40, onset or 1), int(0.06 * RATE)
    return [v * min(1, i / fade_in) * min(1, (n - i) / fade_out) for i, v in enumerate(s)]


def level(s, rms, peak=PEAK):
    n = int(0.06 * RATE)
    current = math.sqrt(sum(v * v for v in s[:n]) / n)
    gain = min(rms / current, peak / max(map(abs, s)))
    return [v * gain for v in s]


def pair(first, second, gap):
    offset = int(gap * RATE)
    out = [0.0] * max(len(first), offset + len(second))
    for i, v in enumerate(first):
        out[i] += 0.85 * v
    for i, v in enumerate(second):
        out[offset + i] += v
    return out


def save(name, samples):
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(32000 * max(-1, min(1, v)))) for v in samples))


source = load(SOURCE)
picks = [cut(source, at) for at in (0.649, 1.502, 7.623, 8.316, 11.005)]
# Two double hits as recorded, one put together from single hits.
matches = [cut(source, 2.649, 0.3), cut(source, 3.357, 0.3),
           pair(level(picks[0], 1, 1), level(picks[1], 1, 1), 0.055)]
for i, s in enumerate(picks, 1):
    save(f"pick{i}", level(s, PICK_RMS))
for i, s in enumerate(matches, 1):
    save(f"match{i}", level(s, MATCH_RMS))
