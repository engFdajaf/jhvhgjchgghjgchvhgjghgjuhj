"""Helpers for rendering configurable Telegram welcome messages."""

from __future__ import annotations

import re
from datetime import datetime
from zoneinfo import ZoneInfo

PLACEHOLDER_LABELS = [
    ("{{time}}", "وقت الدخول"),
    ("{{date}}", "التاريخ"),
    ("{{day}}", "اسم اليوم بالعربية"),
    ("{{name}}", "اسم العرض"),
    ("{{username}}", "اليوزر"),
    ("{{id}}", "الأيدي"),
    ("{{group}}", "اسم الجروب"),
    ("{{mention}}", "اسم المستخدم كرابط قابل للضغط"),
]

_DEFAULT_TEMPLATE = "أهلاً وسهلاً {{mention}} في {{group}}!\nوقت الدخول: {{time}} - {{day}} {{date}}"
DEFAULT_CUSTOM_WELCOME_TEXT = _DEFAULT_TEMPLATE
_TOKEN_RE = re.compile(r"\{\{(time|date|day|name|username|id|group|mention)\}\}")
_WEEKDAYS_AR = ("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")


def serialize_message_entities(entities):
    """Keep Telegram formatting attributes in a JSON-safe shape."""
    result = []
    for entity in entities or []:
        entity_type = getattr(entity, "type", None)
        offset = getattr(entity, "offset", None)
        length = getattr(entity, "length", None)
        if not entity_type or offset is None or length is None or int(length) <= 0:
            continue
        item = {"type": str(entity_type), "offset": int(offset), "length": int(length)}
        for attr in ("url", "language", "custom_emoji_id"):
            value = getattr(entity, attr, None)
            if value is not None:
                item[attr] = value
        mentioned_user = getattr(entity, "user", None)
        if mentioned_user is not None and getattr(mentioned_user, "id", None) is not None:
            item["user_id"] = int(mentioned_user.id)
        result.append(item)
    return result


def _utf16_length(value: str) -> int:
    return len(value.encode("utf-16-le")) // 2


def _python_index_for_utf16(text: str, offset: int) -> int:
    """Translate Telegram's UTF-16 offset to a Python string boundary."""
    units = 0
    for index, char in enumerate(text):
        if units >= offset:
            return index
        units += _utf16_length(char)
        if units > offset:
            return index + 1
    return len(text)


def render_custom_welcome(template, entities, member, group_title, now=None):
    """Expand welcome placeholders and remap Telegram entities after expansion.

    Returns ``(text, entity_specs)``. Entity offsets remain Telegram UTF-16 offsets;
    the ``{{mention}}`` variable receives a TEXT_MENTION entity linking to the new
    member even when they do not have a public username.
    """
    source = str(template or "")
    now = now or datetime.now(ZoneInfo("Asia/Riyadh"))
    time_text = now.strftime("%I:%M %p").replace("AM", "ص").replace("PM", "م")
    values = {
        "time": time_text,
        "date": now.strftime("%d/%m/%Y"),
        "day": _WEEKDAYS_AR[now.weekday()],
        "name": getattr(member, "full_name", None) or getattr(member, "first_name", None) or "عضو جديد",
        "username": f"@{member.username}" if getattr(member, "username", None) else "بدون يوزر",
        "id": str(getattr(member, "id", "")),
        "group": str(group_title or "الجروب"),
        "mention": getattr(member, "full_name", None) or getattr(member, "first_name", None) or "عضو جديد",
    }

    output_parts = []
    source_to_output = [0] * (len(source) + 1)
    mention_ranges = []
    source_index = 0
    output_units = 0

    def append_literal(start, end):
        nonlocal output_units
        for index in range(start, end):
            source_to_output[index] = output_units
            char = source[index]
            output_parts.append(char)
            output_units += _utf16_length(char)
            source_to_output[index + 1] = output_units

    for match in _TOKEN_RE.finditer(source):
        append_literal(source_index, match.start())
        source_to_output[match.start()] = output_units
        key = match.group(1)
        value = str(values[key])
        token_start = output_units
        output_parts.append(value)
        output_units += _utf16_length(value)
        for inside in range(match.start() + 1, match.end()):
            source_to_output[inside] = token_start
        source_to_output[match.end()] = output_units
        if key == "mention" and value:
            mention_ranges.append((token_start, output_units))
        source_index = match.end()
    append_literal(source_index, len(source))
    rendered_text = "".join(output_parts)

    entity_specs = []
    for original in entities or []:
        try:
            start_units = max(0, int(original.get("offset", 0)))
            end_units = start_units + max(0, int(original.get("length", 0)))
            start_index = _python_index_for_utf16(source, start_units)
            end_index = _python_index_for_utf16(source, end_units)
            new_start = source_to_output[min(start_index, len(source))]
            new_end = source_to_output[min(end_index, len(source))]
            if new_end <= new_start:
                continue
            spec = {
                "type": str(original.get("type", "")),
                "offset": new_start,
                "length": new_end - new_start,
            }
            for attr in ("url", "language", "custom_emoji_id", "user_id"):
                if original.get(attr) is not None:
                    spec[attr] = original[attr]
            if spec["type"]:
                entity_specs.append(spec)
        except (TypeError, ValueError, AttributeError):
            continue

    for start, end in mention_ranges:
        if end > start:
            entity_specs.append({
                "type": "text_mention",
                "offset": start,
                "length": end - start,
                "user_id": int(getattr(member, "id", 0)),
            })
    entity_specs.sort(key=lambda item: (item["offset"], -item["length"], item["type"]))
    return rendered_text, entity_specs
