import math, struct, sys, wave
from pathlib import Path
# Optional destination for reproducible builds, with legacy CLI fallback.
out = Path(sys.argv[1]) if len(sys.argv) > 1 else Path('app/src/main/assets')
out.mkdir(parents=True, exist_ok=True)
for k in range(12):
    with wave.open(str(out / ('note%d.wav' % k)), 'wb') as w:
        sr = 22050
        w.setparams((1, 2, sr, 0, 'NONE', 'not compressed'))
        f = 261.625565 * 2 ** (k/12)
        data = []
        for i in range(int(sr*.48)):
            t = i/sr
            env = min(t/.003, 1.) * math.exp(-8*t) * min((.48-t)/.037, 1.)
            body = sum(a * math.exp(-d*t) * math.sin(2*math.pi*f*n*t) for n, a, d in [(1,.77,0),(2,.22,3),(3,.11,9),(4,.07,14),(6,.035,24)])
            data.append(int(17000*env*body))
        w.writeframes(struct.pack('<%dh' % len(data), *data))
