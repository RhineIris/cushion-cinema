#!/usr/bin/env python3
"""Convert an MP4 or other ffmpeg-readable video into CaidianQwq CQV frames."""

import argparse
import pathlib
import struct
import subprocess
import sys

MAGIC = b"CQV1"
RESOLUTIONS = {
    "32x18": (32, 18),
    "48x27": (48, 27),
    "64x36": (64, 36),
    "80x45": (80, 45),
}
DEFAULT_RESOLUTION = "64x36"
DEFAULT_FPS = 20
MAX_FRAMES = 72000

# Screenshot-calibrated for 26.3-snapshot-3, from the generated board. The
# outer tuple order is the CQV brightness index: 0 through 7.
MEASURED_PALETTE = (
    ((62, 58, 51), (68, 39, 14), (55, 23, 39), (16, 44, 48), (67, 54, 17), (39, 49, 13), (61, 36, 35), (34, 32, 30), (41, 40, 34), (23, 42, 36), (34, 28, 44), (33, 25, 45), (32, 28, 28), (37, 30, 14), (39, 28, 12), (43, 17, 16)),
    ((75, 69, 58), (83, 47, 16), (68, 27, 44), (19, 52, 53), (82, 66, 20), (48, 60, 14), (76, 42, 41), (38, 37, 33), (51, 48, 38), (24, 50, 40), (44, 31, 50), (38, 30, 50), (41, 33, 30), (44, 36, 15), (49, 32, 14), (48, 20, 18)),
    ((118, 103, 75), (130, 70, 20), (106, 39, 57), (28, 78, 70), (129, 98, 25), (75, 88, 18), (123, 61, 55), (54, 54, 42), (80, 71, 50), (32, 74, 52), (70, 42, 65), (54, 44, 64), (66, 47, 35), (66, 53, 18), (80, 44, 16), (70, 27, 21)),
    ((134, 116, 82), (148, 78, 21), (120, 44, 63), (32, 88, 77), (147, 110, 29), (86, 100, 19), (140, 68, 61), (61, 60, 46), (92, 81, 56), (31, 82, 58), (82, 46, 72), (58, 50, 70), (78, 52, 36), (73, 60, 18), (94, 46, 18), (77, 30, 24)),
    ((179, 159, 121), (198, 107, 30), (161, 59, 92), (42, 121, 113), (197, 151, 41), (115, 137, 27), (188, 95, 89), (81, 83, 67), (127, 113, 83), (34, 112, 84), (116, 59, 108), (71, 69, 101), (105, 70, 49), (95, 83, 24), (129, 59, 25), (96, 40, 33)),
    ((195, 177, 142), (216, 120, 35), (176, 66, 108), (45, 133, 132), (215, 168, 48), (127, 154, 32), (206, 107, 106), (90, 93, 79), (141, 127, 98), (30, 124, 98), (134, 60, 129), (72, 78, 118), (119, 78, 54), (100, 94, 26), (144, 62, 29), (96, 43, 39)),
    ((226, 226, 227), (249, 152, 53), (203, 83, 172), (53, 171, 212), (249, 215, 75), (146, 195, 48), (238, 136, 168), (104, 118, 125), (165, 163, 157), (35, 160, 157), (164, 71, 210), (77, 101, 187), (143, 99, 77), (112, 121, 37), (170, 78, 45), (100, 54, 62)),
    ((226, 227, 228), (249, 152, 53), (203, 84, 172), (53, 172, 212), (248, 215, 75), (146, 196, 49), (238, 136, 168), (105, 118, 125), (165, 163, 157), (36, 162, 158), (165, 72, 210), (73, 102, 185), (148, 98, 68), (106, 121, 34), (176, 73, 46), (89, 52, 62)),
)


def build_palette():
    return [color for brightness_band in MEASURED_PALETTE for color in brightness_band]


def nearest_palette_index(red, green, blue, palette):
    return min(
        range(len(palette)),
        key=lambda index: (red - palette[index][0]) ** 2
        + (green - palette[index][1]) ** 2
        + (blue - palette[index][2]) ** 2,
    )


def parse_args():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=pathlib.Path)
    parser.add_argument("output", type=pathlib.Path)
    parser.add_argument("--ffmpeg", default="ffmpeg", help="ffmpeg executable path")
    parser.add_argument("--resolution", choices=RESOLUTIONS, default=DEFAULT_RESOLUTION)
    parser.add_argument("--fps", type=int, default=DEFAULT_FPS)
    parser.add_argument("--max-frames", type=int, default=MAX_FRAMES)
    return parser.parse_args()


def main():
    args = parse_args()
    if not args.input.is_file():
        raise SystemExit(f"Input video not found: {args.input}")
    if not 1 <= args.fps <= 20:
        raise SystemExit("--fps must be between 1 and 20")

    width, height = RESOLUTIONS[args.resolution]
    video_filter = (
        f"fps={args.fps},scale={width}:{height}:"
        f"force_original_aspect_ratio=decrease:flags=lanczos,"
        f"pad={width}:{height}:(ow-iw)/2:(oh-ih)/2:color=black"
    )
    command = [
        args.ffmpeg, "-v", "error", "-i", str(args.input), "-an", "-sn", "-vf", video_filter,
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-",
    ]
    process = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    palette = build_palette()
    pixels_per_frame = width * height * 3
    frames = bytearray()

    while True:
        raw_frame = process.stdout.read(pixels_per_frame)
        if not raw_frame:
            break
        if len(raw_frame) != pixels_per_frame:
            process.kill()
            raise SystemExit("ffmpeg returned an incomplete video frame")
        if len(frames) // (width * height) >= args.max_frames:
            process.kill()
            raise SystemExit(f"Video exceeds --max-frames ({args.max_frames})")
        frames.extend(
            nearest_palette_index(raw_frame[offset], raw_frame[offset + 1], raw_frame[offset + 2], palette)
            for offset in range(0, len(raw_frame), 3)
        )

    _, stderr = process.communicate()
    if process.returncode:
        raise SystemExit(stderr.decode("utf-8", errors="replace").strip() or "ffmpeg failed")
    frame_count = len(frames) // (width * height)
    if frame_count == 0:
        raise SystemExit("Input video contained no frames")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("wb") as output:
        output.write(struct.pack(">4sBBBBI", MAGIC, width, height, args.fps, 0, frame_count))
        output.write(frames)
    print(f"Wrote {frame_count} frames ({frame_count / args.fps:.2f}s) to {args.output}")


if __name__ == "__main__":
    main()
