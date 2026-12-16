import unittest

from profanity_filter import contains_profanity, normalize_profanity_text


class NormalizeProfanityTextTests(unittest.TestCase):
    def test_arabic_diacritics_and_tatweel_are_removed(self):
        self.assertEqual(normalize_profanity_text("كِسّ"), "كس")
        self.assertEqual(normalize_profanity_text("كـس"), "كس")

    def test_zero_width_and_bidi_formatting_characters_are_removed(self):
        text = "b\u200bad\u202eword\u2060"
        self.assertEqual(normalize_profanity_text(text), "badword")

    def test_nfkc_casefold_arabic_variants_and_repeated_letters(self):
        self.assertEqual(normalize_profanity_text("ＢＡＤＷＯＲＤ"), "badword")
        self.assertEqual(normalize_profanity_text("أإآٱ ى ة"), "اا ي ه")
        self.assertEqual(normalize_profanity_text("baaaaadwoooord"), "baadwoord")

    def test_cyrillic_and_greek_latin_lookalikes(self):
        self.assertTrue(contains_profanity("bаdwοrd", ["badword"]))

    def test_arabizi_conversion_is_limited_to_latin_context(self):
        normalized = normalize_profanity_text("3a 7a 5a x2y ٢")
        self.assertEqual(normalized, "عa حa خa xءy ٢")
        self.assertTrue(contains_profanity("x2y", ["xءy"]))
        self.assertFalse(contains_profanity("٢", ["ء"]))

    def test_non_string_text_is_rejected(self):
        with self.assertRaises(TypeError):
            normalize_profanity_text(None)


class ContainsProfanityTests(unittest.TestCase):
    def test_plain_and_arabic_terms(self):
        self.assertTrue(contains_profanity("That is a badword.", ["badword"]))
        self.assertTrue(contains_profanity("كِــس", ["كس"]))
        self.assertFalse(contains_profanity("A clean message", ["badword", "كس"]))

    def test_punctuation_and_whitespace_inside_words(self):
        self.assertTrue(contains_profanity("b.a.d.w.o.r.d", ["badword"]))
        self.assertTrue(contains_profanity("b a d w o r d", ["badword"]))

    def test_excessive_repeated_letters_are_matched(self):
        self.assertTrue(contains_profanity("baaaadwoooord", ["badword"]))
        self.assertTrue(contains_profanity("baadword", ["badword"]))

    def test_short_terms_require_unicode_word_boundaries(self):
        self.assertFalse(contains_profanity("class", ["ass"]))
        self.assertTrue(contains_profanity("an ass!", ["ass"]))
        self.assertFalse(contains_profanity("سكس", ["كس"]))
        self.assertTrue(contains_profanity("هذا كس هنا", ["كس"]))

    def test_arabic_terms_match_common_prefixes_and_pronoun_suffixes(self):
        self.assertTrue(contains_profanity("وكلبهم", ["كلب"]))
        self.assertTrue(contains_profanity("والشرموطهم", ["شرموط"]))
        self.assertFalse(contains_profanity("كلام نظيف", ["كلب"]))

    def test_long_terms_are_not_substring_matches(self):
        self.assertFalse(contains_profanity("shirt", ["shit"]))
        self.assertTrue(contains_profanity("shit!", ["shit"]))
        self.assertFalse(contains_profanity("badwording", ["badword"]))

    def test_phrases_match_across_separators_but_not_as_substrings(self):
        self.assertTrue(contains_profanity("Please say bad...word now", ["bad word"]))
        self.assertFalse(contains_profanity("badwording", ["bad word"]))

    def test_accepts_single_string_or_iterable_and_ignores_invalid_terms(self):
        self.assertTrue(contains_profanity("badword", "badword"))
        self.assertTrue(contains_profanity("badword", [None, "badword"]))
        self.assertFalse(contains_profanity("clean", [None, "", 4]))


if __name__ == "__main__":
    unittest.main()
