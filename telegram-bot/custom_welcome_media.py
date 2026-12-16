"""Helpers for normalizing and detecting custom Telegram welcome media."""

from pathlib import PurePosixPath


SUPPORTED_CUSTOM_MEDIA_MODES = {"none", "photo", "member", "video", "animation"}


def normalize_custom_media_mode(config):
    """Read the current media setting while preserving legacy image-only state."""
    mode = str((config or {}).get("custom_media_mode") or "").lower()
    if mode in SUPPORTED_CUSTOM_MEDIA_MODES:
        return mode
    legacy = str((config or {}).get("custom_image_mode") or "none").lower()
    return {"fixed": "photo", "member": "member"}.get(legacy, "none")


def detect_message_media(message):
    """Return (media_type, file_id) for a Telegram Photo, Video, Animation, or supported document."""
    animation = getattr(message, "animation", None)
    if animation and getattr(animation, "file_id", None):
        return "animation", animation.file_id

    video = getattr(message, "video", None)
    if video and getattr(video, "file_id", None):
        return "video", video.file_id

    photos = getattr(message, "photo", None)
    if photos:
        photo = photos[-1]
        if getattr(photo, "file_id", None):
            return "photo", photo.file_id

    document = getattr(message, "document", None)
    if not document or not getattr(document, "file_id", None):
        return None, None

    filename = (getattr(document, "file_name", None) or "").lower()
    suffix = PurePosixPath(filename).suffix
    mime_type = (getattr(document, "mime_type", None) or "").lower()
    if suffix == ".gif" or mime_type == "image/gif":
        return "animation", document.file_id
    if suffix == ".mp4" or mime_type == "video/mp4":
        return "video", document.file_id
    return None, None
