import unittest
from types import SimpleNamespace

from telegram.error import BadRequest

from telegram_ui import edit_callback_message_text_aware_of_animation


class TelegramUiTests(unittest.IsolatedAsyncioTestCase):
    async def test_unchanged_message_error_is_ignored(self):
        message = SimpleNamespace(animation=None)
        query = SimpleNamespace(message=message)

        async def edit(*args, **kwargs):
            raise BadRequest("Message is not modified")

        result = await edit_callback_message_text_aware_of_animation(
            query, "same text", edit
        )
        self.assertIs(result, message)

    async def test_other_bad_request_is_not_ignored(self):
        query = SimpleNamespace(message=SimpleNamespace(animation=None))

        async def edit(*args, **kwargs):
            raise BadRequest("Message to edit not found")

        with self.assertRaises(BadRequest):
            await edit_callback_message_text_aware_of_animation(query, "text", edit)

    async def test_successful_edit_returns_original_result(self):
        query = SimpleNamespace(message=SimpleNamespace(animation=None))
        expected = object()

        async def edit(*args, **kwargs):
            return expected

        result = await edit_callback_message_text_aware_of_animation(query, "new", edit)
        self.assertIs(result, expected)
