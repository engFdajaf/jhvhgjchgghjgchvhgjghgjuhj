"""Defensive, dependency-free text normalization and profanity matching.

Terms are supplied by the caller. Matching is against complete Unicode words
(or complete phrases), never arbitrary substrings; punctuation and whitespace
may be inserted between letters to resist simple obfuscation.
"""

from __future__ import annotations

import re
import unicodedata
from functools import lru_cache
from typing import Iterable


# Common visual lookalikes. Only unambiguous, frequently used Latin-shaped
# Cyrillic and Greek characters are folded; unrelated scripts remain intact.
_HOMOGLYPHS = str.maketrans(
    {
        # Cyrillic
        "а": "a", "е": "e", "ё": "e", "о": "o", "р": "p", "с": "c",
        "х": "x", "у": "y", "і": "i", "ј": "j", "к": "k", "м": "m",
        "т": "t", "в": "b", "н": "h", "ѕ": "s", "ԁ": "d",
        # Greek
        "α": "a", "ε": "e", "ο": "o", "ρ": "p", "τ": "t",
        "ι": "i", "κ": "k", "χ": "x", "υ": "y", "ν": "v",
        "μ": "m", "ϲ": "c",
    }
)

_ARABIC_EQUIVALENTS = str.maketrans(
    {
        "أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ٲ": "ا", "ٳ": "ا",
        "ى": "ي", "ی": "ي", "ئ": "ي", "ة": "ه", "ۀ": "ه",
        "ؤ": "و", "ۆ": "و", "ک": "ك",
    }
)
_ARABIZI = {"3": "ع", "7": "ح", "5": "خ", "2": "ء", "6": "ط", "9": "ص", "8": "ق"}
_WORDS_RE = re.compile(r"\w+", flags=re.UNICODE)
_ARABIC_PREFIX = r"(?:و|ف|ب|ك|ل|ال|لل|وال|بال|فال|كال|يا)?"
_ARABIC_SUFFIX = r"(?:ك|ه|ها|هم|هن|كم|كن|نا|ي|ين|ون|ات|ان)?"


def _is_latin_letter(char: str) -> bool:
    return char.isalpha() and "LATIN" in unicodedata.name(char, "")


def normalize_profanity_text(text: str) -> str:
    """Normalize text for matching while preserving meaningful separators.

    Applies Unicode NFKC and case folding; removes combining marks, Arabic
    tatweel, bidi/zero-width format characters; folds common Arabic variants
    and Latin-shaped Greek/Cyrillic homoglyphs; and converts Arabizi digits
    only when adjacent to a Latin-script letter. Repeated letters are capped
    at two copies so emphasis such as ``baaaad`` remains matchable.
    """
    if not isinstance(text, str):
        raise TypeError("text must be a string")

    value = unicodedata.normalize("NFKC", text).casefold()
    cleaned: list[str] = []
    for char in value:
        if char == "\u0640" or unicodedata.category(char) in {"Mn", "Mc", "Me", "Cf"}:
            continue
        cleaned.append(char)
    value = "".join(cleaned).translate(_ARABIC_EQUIVALENTS).translate(_HOMOGLYPHS)

    # Arabizi digits are meaningful only inside Latin-script text. Arabic and
    # other ordinary digits (including Arabic-Indic digits) are left alone.
    chars = list(value)
    converted: list[str] = []
    for index, char in enumerate(chars):
        if char in _ARABIZI:
            left_latin = index > 0 and _is_latin_letter(chars[index - 1])
            right_latin = index + 1 < len(chars) and _is_latin_letter(chars[index + 1])
            if left_latin or right_latin:
                char = _ARABIZI[char]
        converted.append(char)

    # Collapse excessive repeated letters, but preserve ordinary doubles.
    compressed: list[str] = []
    previous = ""
    run_length = 0
    for char in converted:
        if char.isalpha() and char == previous:
            run_length += 1
            if run_length <= 2:
                compressed.append(char)
        else:
            previous = char
            run_length = 1
            compressed.append(char)
    return "".join(compressed)


def _word_pattern(word: str) -> str:
    """Allow up to three copies of each character and separators between it."""
    parts = [rf"{re.escape(char)}{{1,3}}" for char in word]
    body = r"[^\w]*".join(parts)
    if word and all("ARABIC" in unicodedata.name(char, "") for char in word):
        return _ARABIC_PREFIX + body + _ARABIC_SUFFIX
    return body


@lru_cache(maxsize=128)
def _normalize_terms(source_terms: tuple[str, ...]) -> tuple[str, ...]:
    return tuple(
        sorted(
            {
                normalized
                for term in source_terms
                if (normalized := normalize_profanity_text(term))
            }
        )
    )


@lru_cache(maxsize=512)
def _compile_patterns(normalized_terms: tuple[str, ...]) -> tuple[re.Pattern[str], ...]:
    """Compile/cache complete-word and complete-phrase patterns."""
    patterns: list[re.Pattern[str]] = []
    for term in normalized_terms:
        words = _WORDS_RE.findall(term)
        if not words:
            continue
        # A short term (<=3 Unicode letters) and a longer term are both
        # required to occupy complete Unicode word boundaries. For longer
        # terms this deliberately means exact token identity, not substring
        # matching (e.g. ``shit`` will not match ``shirt``).
        body = r"[^\w]+".join(_word_pattern(word) for word in words)
        patterns.append(re.compile(rf"(?<!\w)(?:{body})(?!\w)", flags=re.UNICODE))
    return tuple(patterns)


def contains_profanity(text: str, terms: Iterable[str]) -> bool:
    """Return whether ``text`` contains any supplied normalized term.

    ``terms`` may be any iterable of strings (or one string). Invalid entries
    are ignored. The cached regex set is keyed by the normalized term list.
    """
    normalized_text = normalize_profanity_text(text)
    if isinstance(terms, str):
        source_terms = (terms,)
    else:
        try:
            source_terms = tuple(terms)
        except TypeError as exc:
            raise TypeError("terms must be a string or an iterable of strings") from exc

    normalized_terms = _normalize_terms(
        tuple(sorted({term for term in source_terms if isinstance(term, str)}))
    )
    return any(pattern.search(normalized_text) for pattern in _compile_patterns(normalized_terms))
