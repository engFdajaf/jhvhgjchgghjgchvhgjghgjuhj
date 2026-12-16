"""Lazy, local-only nudity classification helpers backed by NudeNet.

No media is uploaded: images are passed directly to NudeNet and videos are
sampled locally with OpenCV after being written to a private temporary file.
"""

from __future__ import annotations

import math
import os
import re
import tempfile
import threading
from typing import Any


_EXPLICIT_THRESHOLDS = {
    "FEMALE_GENITALIA_EXPOSED": 0.82,
    "MALE_GENITALIA_EXPOSED": 0.82,
    "ANUS_EXPOSED": 0.85,
}
_NUDITY_THRESHOLDS = {
    "FEMALE_GENITALIA_EXPOSED": 0.45,
    "MALE_GENITALIA_EXPOSED": 0.45,
    "ANUS_EXPOSED": 0.50,
    "FEMALE_BREAST_EXPOSED": 0.68,
    "BUTTOCKS_EXPOSED": 0.72,
}

# A single lock guards model construction and inference.
_INFERENCE_LOCK = threading.Lock()
_DETECTOR: Any = None


def classify_detections(detections: Any) -> None | str:
    """Return ``explicit``, ``nudity``, or ``None`` for NudeNet detections.

    Malformed entries and labels outside the explicit policy are ignored.
    Explicit detections take precedence over nudity-only detections.
    """
    if not isinstance(detections, (list, tuple)):
        return None

    result: None | str = None
    for detection in detections:
        if not isinstance(detection, dict):
            continue
        label = detection.get("class")
        score = detection.get("score")
        if not isinstance(label, str) or isinstance(score, bool):
            continue
        try:
            numeric_score = float(score)
        except (TypeError, ValueError, OverflowError):
            continue
        if not math.isfinite(numeric_score):
            continue

        if label in _EXPLICIT_THRESHOLDS and numeric_score >= _EXPLICIT_THRESHOLDS[label]:
            return "explicit"
        if label in _NUDITY_THRESHOLDS and numeric_score >= _NUDITY_THRESHOLDS[label]:
            result = "nudity"
    return result


def _load_detector_locked() -> Any:
    """Load NudeNet once; callers must hold ``_INFERENCE_LOCK``."""
    global _DETECTOR
    if _DETECTOR is None:
        from nudenet import NudeDetector

        _DETECTOR = NudeDetector()
    return _DETECTOR


def preload_detector() -> None:
    """Warm the local model before moderation traffic arrives."""
    with _INFERENCE_LOCK:
        _load_detector_locked()


def _detect(image: Any) -> Any:
    """Run one local inference, lazily loading NudeNet under the shared lock."""
    with _INFERENCE_LOCK:
        return _load_detector_locked().detect(image)


def classify_image_bytes(data: bytes | bytearray | memoryview) -> None | str:
    """Classify encoded image bytes locally using NudeNet."""
    if not isinstance(data, (bytes, bytearray, memoryview)):
        raise TypeError("image data must be bytes-like")
    if not data:
        raise ValueError("image data must not be empty")
    return classify_detections(_detect(bytes(data)))


def _validated_max_frames(max_frames: int) -> int:
    if isinstance(max_frames, bool) or not isinstance(max_frames, int):
        raise TypeError("max_frames must be an integer")
    if max_frames <= 0:
        raise ValueError("max_frames must be greater than zero")
    return max_frames


def _video_positions(frame_count: int, max_frames: int) -> list[int]:
    """Choose unique, evenly spaced frame indices including both endpoints."""
    count = min(frame_count, max_frames)
    if count <= 1:
        return [0] if frame_count else []
    positions = [round(i * (frame_count - 1) / (count - 1)) for i in range(count)]
    # Rounding can duplicate positions for unusual CAP_PROP_FRAME_COUNT values.
    return list(dict.fromkeys(positions))


def classify_video_bytes(
    data: bytes | bytearray | memoryview,
    suffix: str = ".mp4",
    max_frames: int = 30,
) -> None | str:
    """Sample a video locally and classify up to ``max_frames`` frames.

    A restrictive temporary file is always removed, including when decoding
    or model inference raises an exception. A video with no readable frames is
    an error, not a clean/violating classification.
    """
    if not isinstance(data, (bytes, bytearray, memoryview)):
        raise TypeError("video data must be bytes-like")
    if not data:
        raise ValueError("video data must not be empty")
    max_frames = _validated_max_frames(max_frames)
    if not isinstance(suffix, str) or not re.fullmatch(r"\.[A-Za-z0-9]{1,12}", suffix):
        suffix = ".mp4"

    import cv2

    temp_path: str | None = None
    capture = None
    try:
        with tempfile.NamedTemporaryFile(prefix="nudenet-", suffix=suffix, delete=False) as temp:
            temp_path = temp.name
            temp.write(bytes(data))
        capture = cv2.VideoCapture(temp_path)
        if not capture.isOpened():
            raise RuntimeError("OpenCV could not open the video")

        frame_count = int(capture.get(cv2.CAP_PROP_FRAME_COUNT) or 0)
        if frame_count <= 0:
            # Some containers do not report frame counts. Count a first pass,
            # then seek to evenly spaced indices in a second pass.
            frame_count = 0
            while True:
                ok, _frame = capture.read()
                if not ok:
                    break
                frame_count += 1
            if frame_count == 0:
                raise RuntimeError("video contains no readable frames")

        positions = _video_positions(frame_count, max_frames)
        outcome: None | str = None
        readable_frames = 0
        for position in positions:
            if not capture.set(cv2.CAP_PROP_POS_FRAMES, position):
                # Some backends return False despite successfully seeking;
                # attempt the read and only treat unreadable frames as skips.
                pass
            ok, frame = capture.read()
            if not ok:
                continue
            readable_frames += 1
            classification = classify_detections(_detect(frame))
            if classification == "explicit":
                return "explicit"
            if classification == "nudity":
                outcome = "nudity"

        if readable_frames == 0:
            raise RuntimeError("video contains no readable sampled frames")
        return outcome
    finally:
        try:
            if capture is not None:
                capture.release()
        finally:
            if temp_path is not None:
                try:
                    os.unlink(temp_path)
                except FileNotFoundError:
                    pass


def classify_media_bytes(
    data: bytes | bytearray | memoryview,
    media_type: str,
    suffix: str = ".mp4",
) -> None | str:
    """Dispatch image or video bytes to the matching local classifier."""
    if not isinstance(media_type, str):
        raise TypeError("media_type must be a string")
    kind = media_type.strip().lower().split(";", 1)[0]
    if kind.startswith("image/") or kind in {"image", "photo", "picture"}:
        return classify_image_bytes(data)
    if kind.startswith("video/") or kind in {"video", "animation", "gif"}:
        return classify_video_bytes(data, suffix=suffix)
    raise ValueError(f"unsupported media type: {media_type}")
