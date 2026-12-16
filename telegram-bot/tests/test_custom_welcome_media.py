import unittest
from types import SimpleNamespace

from custom_welcome_media import detect_message_media, normalize_custom_media_mode


class CustomWelcomeMediaTests(unittest.TestCase):
    def test_legacy_photo_settings_are_preserved(self):
        self.assertEqual(normalize_custom_media_mode({"custom_image_mode": "fixed"}), "photo")
        self.assertEqual(normalize_custom_media_mode({"custom_image_mode": "member"}), "member")
        self.assertEqual(normalize_custom_media_mode({"custom_image_mode": "none"}), "none")

    def test_new_mode_overrides_legacy_image_settings(self):
        self.assertEqual(
            normalize_custom_media_mode({"custom_media_mode": "video", "custom_image_mode": "fixed"}),
            "video",
        )
        self.assertEqual(normalize_custom_media_mode({"custom_media_mode": "bad"}), "none")

    def test_detects_native_photo_video_and_animation(self):
        self.assertEqual(detect_message_media(SimpleNamespace(photo=[SimpleNamespace(file_id="photo-id")])), ("photo", "photo-id"))
        self.assertEqual(detect_message_media(SimpleNamespace(video=SimpleNamespace(file_id="video-id"))), ("video", "video-id"))
        self.assertEqual(detect_message_media(SimpleNamespace(animation=SimpleNamespace(file_id="gif-id"))), ("animation", "gif-id"))

    def test_detects_gif_and_mp4_documents(self):
        gif = SimpleNamespace(file_id="gif-doc", file_name="welcome.GIF", mime_type="application/octet-stream")
        mp4 = SimpleNamespace(file_id="video-doc", file_name="welcome.mp4", mime_type="application/octet-stream")
        self.assertEqual(detect_message_media(SimpleNamespace(document=gif)), ("animation", "gif-doc"))
        self.assertEqual(detect_message_media(SimpleNamespace(document=mp4)), ("video", "video-doc"))

    def test_rejects_unsupported_documents(self):
        pdf = SimpleNamespace(file_id="pdf", file_name="welcome.pdf", mime_type="application/pdf")
        self.assertEqual(detect_message_media(SimpleNamespace(document=pdf)), (None, None))
        self.assertEqual(detect_message_media(SimpleNamespace()), (None, None))
