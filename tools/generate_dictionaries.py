#!/usr/bin/env python3
"""Adapt two FrequencyWords 2018 lists. See DICTIONARIES.md."""
import argparse
import gzip
import re
import unicodedata
from pathlib import Path


def convert(source, destination, language):
    words = {}
    for line in source.read_text(encoding="utf-8").splitlines():
        fields = line.rsplit(maxsplit=1)
        if len(fields) != 2:
            continue
        word, frequency = fields
        word = unicodedata.normalize("NFC", word.lower().replace("’", "'"))
        pattern = r"[a-z]+(?:'[a-z]+)?" if language == "en" else r"[a-záàâãéêíóôõúüç]+"
        if not re.fullmatch(pattern, word) or not 1 <= len(word) <= 24:
            continue
        if len(word) == 1 and word not in ("ai" if language == "en" else "aeoéà"):
            continue
        words[word] = max(words.get(word, 0), int(frequency))
    # Keep core words with accents even when a less common inflection ranks outside the limit.
    essentials = {
        "pt": "ação ações acentuação amanhã aniversário avião café coração descrição edição "
              "inglês maçã não notícia português põe próximo saúde também teclado você vocês",
        "en": "autocomplete keyboard offline privacy prediction settings"
    }
    for word in essentials[language].split():
        words[word] = max(words.get(word, 0), 500)
    rank = sorted(words, key=lambda word: (-words[word], word))
    selected = dict.fromkeys(essentials[language].split() + rank[:12000])
    payload = "".join(f"{word}\t{words[word]}\n" for word in selected).encode("utf-8")
    destination.write_bytes(gzip.compress(payload, compresslevel=9, mtime=0))
    print(f"{language}: {len(selected)} palavras, {destination.stat().st_size} bytes")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("portuguese", type=Path)
    parser.add_argument("english", type=Path)
    arguments = parser.parse_args()
    assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"
    convert(arguments.portuguese, assets / "words-pt.dict", "pt")
    convert(arguments.english, assets / "words-en.dict", "en")
