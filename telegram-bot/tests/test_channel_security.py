import unittest
from collections import deque
from io import BytesIO
import os
import stat
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from datetime import datetime, timezone

from channel_security import (
    CHANNEL_PURGE_BURST_THRESHOLD,
    CHANNEL_PURGE_BURST_WINDOW_SECONDS,
    CHANNEL_PURGE_THRESHOLD,
    CHANNEL_PURGE_WINDOW_SECONDS,
    CHANNEL_PERMISSION_LABELS,
    admin_for_signature,
    api_permission_values,
    bot_api_from,
    channel_backup_due,
    delete_channel_photo_backup,
    detect_channel_purge,
    downloaded_photo_bytes,
    event_action_name,
    event_actor_id,
    format_saudi_datetime,
    parse_moderation_command,
    permission_values,
    promoted_user,
    read_channel_photo_backup,
    record_removal,
    write_channel_photo_backup,
)


class ChannelSecurityHelpersTests(unittest.TestCase):
    def test_bot_api_resolution_accepts_bot_or_context(self):
        class FakeBot:
            async def get_chat(self, chat_id):
                return chat_id

            async def get_chat_member(self, chat_id, user_id):
                return user_id

        bot = FakeBot()
        self.assertIs(bot_api_from(bot), bot)
        self.assertIs(bot_api_from(SimpleNamespace(bot=bot)), bot)
        with self.assertRaises(TypeError):
            bot_api_from(SimpleNamespace(bot=SimpleNamespace()))

    def test_photo_backup_is_private_and_replaceable(self):
        with TemporaryDirectory() as directory:
            path = write_channel_photo_backup(directory, -100123, b"photo-one")
            self.assertEqual(read_channel_photo_backup(directory, -100123), b"photo-one")
            self.assertEqual(stat.S_IMODE(os.stat(path).st_mode), 0o600)

            write_channel_photo_backup(directory, -100123, b"photo-two")
            self.assertEqual(read_channel_photo_backup(directory, -100123), b"photo-two")

            delete_channel_photo_backup(directory, -100123)
            self.assertIsNone(read_channel_photo_backup(directory, -100123))

    def test_photo_backup_rejects_empty_content(self):
        with TemporaryDirectory() as directory:
            with self.assertRaises(ValueError):
                write_channel_photo_backup(directory, -100123, b"")

    def test_downloaded_photo_bytes_accepts_bytes_and_memory_files(self):
        self.assertEqual(downloaded_photo_bytes(b"photo"), b"photo")
        self.assertEqual(downloaded_photo_bytes(bytearray(b"photo")), b"photo")
        self.assertEqual(downloaded_photo_bytes(BytesIO(b"photo")), b"photo")

    def test_downloaded_photo_bytes_rejects_empty_or_unsupported_values(self):
        with self.assertRaises(ValueError):
            downloaded_photo_bytes(BytesIO())
        with self.assertRaises(TypeError):
            downloaded_photo_bytes("photo.jpg")

    def test_hourly_backup_schedule(self):
        self.assertTrue(channel_backup_due(None, 1000))
        self.assertFalse(channel_backup_due(1000, 4599))
        self.assertTrue(channel_backup_due(1000, 4600))
        self.assertTrue(channel_backup_due(5000, 1000))

    def test_removals_use_rolling_window(self):
        events = deque()
        self.assertEqual(record_removal(events, 1.0, 10, window_seconds=10), 1)
        self.assertEqual(record_removal(events, 9.0, 11, window_seconds=10), 2)
        self.assertEqual(record_removal(events, 10.5, 12, window_seconds=10), 3)
        self.assertEqual(record_removal(events, 11.1, 13, window_seconds=10), 3)
        self.assertEqual([target_id for _, target_id in events], [11, 12, 13])

    def test_duplicate_removal_of_same_user_counts_once(self):
        events = deque()
        self.assertEqual(record_removal(events, 1.0, 10), 1)
        self.assertEqual(record_removal(events, 2.0, 10), 1)
        self.assertEqual(record_removal(events, 3.0, 11), 2)
        self.assertEqual(list(events), [(1.0, 10), (3.0, 11)])

    def test_channel_purge_detection_uses_stronger_window(self):
        self.assertEqual(CHANNEL_PURGE_THRESHOLD, 3)
        self.assertEqual(CHANNEL_PURGE_WINDOW_SECONDS, 20)
        self.assertEqual(CHANNEL_PURGE_BURST_THRESHOLD, 2)
        self.assertEqual(CHANNEL_PURGE_BURST_WINDOW_SECONDS, 5)

    def test_channel_purge_detects_rapid_pair_and_reports_targets(self):
        events = deque([(10.0, 101), (14.0, 202)])
        self.assertEqual(detect_channel_purge(events, 14.5), ([101, 202], 2, 5))

    def test_channel_purge_detects_three_members_over_base_window(self):
        events = deque([(1.0, 101), (9.0, 202), (19.0, 303)])
        self.assertEqual(detect_channel_purge(events, 20.0), ([101, 202, 303], 3, 20))

    def test_channel_purge_ignores_slow_pair(self):
        events = deque([(1.0, 101), (10.0, 202)])
        self.assertEqual(detect_channel_purge(events, 10.0), ([], 0, 0))

    def test_moderation_command_aliases(self):
        cases = {
            "رفع مشرف @target": ("promote", "@target"),
            "رفع @target": ("promote", "@target"),
            "رفع 12345": ("promote", "12345"),
            "تنزيل مشرف @target": ("demote", "@target"),
            "تنزيل @target": ("demote", "@target"),
            "حظر @target": ("ban", "@target"),
            "حظر 12345": ("ban", "12345"),
            "فك حظر @target": ("unban", "@target"),
            "فك @target": ("unban", "@target"),
            "فك حظر 000000": ("unban", "000000"),
            "فك 000000": ("unban", "000000"),
            "فك": ("unban", None),
            "استثناء المالك من الحماية": ("owner_exemption", None),
        }
        for text, expected in cases.items():
            with self.subTest(text=text):
                self.assertEqual(parse_moderation_command(text), expected)
        self.assertIsNone(parse_moderation_command("فك كتم"))
        self.assertIsNone(parse_moderation_command("رفع لقب"))

    def test_signature_must_match_one_admin_uniquely(self):
        first = SimpleNamespace(id=1, first_name="Amin", last_name="Sami")
        second = SimpleNamespace(id=2, first_name="Amin", last_name="Nouri")
        self.assertIs(admin_for_signature("Amin Sami", [first]), first)
        self.assertIsNone(admin_for_signature("Amin", [first, second]))
        self.assertIsNone(admin_for_signature("Someone Else", [first, second]))
        self.assertIsNone(admin_for_signature("", [first]))

    def test_saudi_alert_datetime_uses_local_12_hour_time(self):
        value = datetime(2026, 10, 31, 15, 15, tzinfo=timezone.utc)
        self.assertEqual(
            format_saudi_datetime(value),
            "٠٦:١٥ مساءً — السبت، ٣١ أكتوبر ٢٠٢٦ — توقيت الرياض",
        )

    def test_permission_payload_keeps_only_requested_channel_fields(self):
        member = SimpleNamespace(can_post_messages=True, can_delete_messages=False)
        values = permission_values(member, {"post_messages": "", "delete_messages": ""})
        self.assertEqual(values, {"post_messages": True, "delete_messages": False})
        self.assertEqual(
            api_permission_values(values, {"post_messages": True, "delete_messages": False}),
            {"can_post_messages": True, "can_delete_messages": False},
        )
        self.assertIn("manage_direct_messages", CHANNEL_PERMISSION_LABELS)

    def test_admin_log_event_helpers_accept_enum_and_string_actions(self):
        actor = SimpleNamespace(id=42)
        promoted = SimpleNamespace(user=SimpleNamespace(id=84))
        event = SimpleNamespace(
            action=SimpleNamespace(value="administrator_privileges_changed"),
            user=actor,
            new_administrator_privileges=promoted,
        )
        self.assertEqual(event_action_name(event), "administrator_privileges_changed")
        self.assertEqual(event_actor_id(event), 42)
        self.assertEqual(promoted_user(event), 84)

    def test_removal_rejects_non_deque_state(self):
        with self.assertRaises(TypeError):
            record_removal([], 1.0, 10)


if __name__ == "__main__":
    unittest.main()
