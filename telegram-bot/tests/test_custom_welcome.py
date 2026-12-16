import unittest
from datetime import datetime
from types import SimpleNamespace
from zoneinfo import ZoneInfo

from custom_welcome import render_custom_welcome


class FakeMember:
    id = 42
    first_name = "سارة"
    last_name = "محمد"
    username = None
    full_name = "سارة محمد"


def utf16_len(text):
    return len(text.encode("utf-16-le")) // 2


class CustomWelcomeTests(unittest.TestCase):
    def test_render_replaces_arabic_placeholders_and_adds_clickable_mention(self):
        when = datetime(2025, 12, 31, 21, 5, tzinfo=ZoneInfo("Asia/Riyadh"))
        text, entities = render_custom_welcome(
            "{{mention}} في {{group}} | {{name}} | {{username}} | {{id}} | {{day}} {{date}} {{time}}",
            [], FakeMember(), "جروب التجربة", when,
        )
        self.assertTrue(text.startswith("سارة محمد في جروب التجربة | سارة محمد | بدون يوزر | 42 | الأربعاء 31/12/2025 09:05 م"))
        mention = next(item for item in entities if item["type"] == "text_mention")
        self.assertEqual(mention["user_id"], 42)
        self.assertEqual(text[mention["offset"]:mention["offset"] + mention["length"]], "سارة محمد")

    def test_render_remaps_bold_entity_after_variable_expansion(self):
        source = "أهلا {{name}}"
        text, entities = render_custom_welcome(
            source,
            [{"type": "bold", "offset": 0, "length": utf16_len(source)}],
            FakeMember(), "جروب", datetime(2025, 1, 1, tzinfo=ZoneInfo("Asia/Riyadh")),
        )
        bold = next(item for item in entities if item["type"] == "bold")
        self.assertEqual(text, "أهلا سارة محمد")
        self.assertEqual(bold["offset"], 0)
        self.assertEqual(bold["length"], utf16_len(text))

    def test_render_preserves_link_entity_and_expands_username(self):
        source = "تابع {{username}}"
        link = {"type": "text_link", "offset": utf16_len("تابع "), "length": utf16_len("{{username}}"), "url": "https://example.com"}
        member = SimpleNamespace(id=7, first_name="Ali", full_name="Ali A", username="ali_7")
        text, entities = render_custom_welcome(source, [link], member, "Group", datetime(2025, 1, 1, tzinfo=ZoneInfo("Asia/Riyadh")))
        self.assertEqual(text, "تابع @ali_7")
        mapped = next(item for item in entities if item["type"] == "text_link")
        self.assertEqual(mapped["url"], "https://example.com")
        self.assertEqual(text[mapped["offset"]:mapped["offset"] + mapped["length"]], "@ali_7")

    def test_utf16_offsets_are_preserved_when_template_contains_emoji(self):
        source = "🙂 {{mention}}!"
        start = utf16_len("🙂 ")
        token_length = utf16_len("{{mention}}")
        text, entities = render_custom_welcome(
            source,
            [{"type": "italic", "offset": start, "length": token_length}],
            FakeMember(), "جروب", datetime(2025, 1, 1, tzinfo=ZoneInfo("Asia/Riyadh")),
        )
        italic = next(item for item in entities if item["type"] == "italic")
        self.assertEqual(text[italic["offset"] - 1:italic["offset"] - 1 + italic["length"]], "سارة محمد")
        mention = next(item for item in entities if item["type"] == "text_mention")
        self.assertEqual(mention["offset"], italic["offset"])
