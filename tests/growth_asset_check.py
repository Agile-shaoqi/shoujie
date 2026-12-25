#!/usr/bin/env python3
"""Check the four bundled sheep stages before building or releasing."""
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "src" / "main" / "assets" / "growth" / "stages"
STAGES = (1, 3, 5, 10)
ACTIONS = {"idle": 6, "walk": 4, "eat": 4, "sleep": 4, "shake": 4}


def main():
    count = 0
    for level in STAGES:
        folder = BASE / f"level_{level:02d}"
        for action, frames in ACTIONS.items():
            for direction in ("left", "right"):
                for frame in range(frames):
                    path = folder / action / direction / f"{frame:02d}.png"
                    assert path.is_file(), f"missing growth frame: {path}"
                    with Image.open(path) as image:
                        assert image.size == (90, 69), f"bad size: {path}"
                        assert image.mode == "RGBA", f"bad mode: {path}"
                        if direction == "right":
                            left_path = folder / action / "left" / f"{frame:02d}.png"
                            with Image.open(left_path) as left:
                                mirrored = ImageOps.mirror(left.convert("RGBA"))
                                assert image.tobytes() == mirrored.tobytes(), f"not mirrored: {path}"
                    count += 1
    assert count == 176, f"expected 176 growth frames, got {count}"
    print(f"Growth assets passed: {count} frames across {len(STAGES)} stages")


if __name__ == "__main__":
    main()
