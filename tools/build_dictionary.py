#!/usr/bin/env python3
"""Convert Open English Wordnet JSON exports into the app's compact SQLite database."""
import json
import sqlite3
import sys
from pathlib import Path
from pronunciation_guides import load_guides

src = Path(sys.argv[1])
out = Path(sys.argv[2])
guides = load_guides(Path(__file__).resolve().parent.parent / "data/cmudict.dict")
synsets = {}
for path in sorted(src.glob("*.json")):
    if path.name.startswith("entries-") or not path.name.split(".")[0] in {"noun", "verb", "adj", "adv"}:
        continue
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError):
        continue
    for sid, item in data.items():
        definitions = item.get("definition", [])
        examples = item.get("example", [])
        if isinstance(definitions, str):
            definitions = [definitions]
        if isinstance(examples, str):
            examples = [examples]
        members = [m.replace("_", " ") for m in item.get("members", []) if isinstance(m, str)]
        synsets[sid] = (definitions, examples, item.get("partOfSpeech", ""), members)

# Thesaurus links shown under each meaning: a few synonyms (the meaning's other
# words) and its antonyms, each a word the dictionary itself defines.
MAX_SYNONYMS = 8
MAX_ANTONYMS = 4


def lemma_of(sense_id):
    return sense_id.split("%", 1)[0].replace("_", " ").strip()


def add_unique(target, values, limit):
    for value in values:
        if len(target) >= limit:
            break
        if value and value not in target:
            target.append(value)

rows = {}
for path in sorted(src.glob("entries-*.json")):
    data = json.loads(path.read_text(encoding="utf-8"))
    for raw_word, by_pos in data.items():
        word = raw_word.replace("_", " ").strip()
        if not word:
            continue
        for pos, entry in by_pos.items():
            definitions, examples = [], []
            # Synonyms and antonyms for each definition, keyed by its text.
            relations = {}
            for sense in entry.get("sense", []):
                item = synsets.get(sense.get("synset"), ([], [], pos, []))
                synonyms = [m for m in item[3] if m.lower() != word.lower()]
                antonyms = [lemma_of(a) for a in sense.get("antonym", []) if isinstance(a, str)]
                for definition in item[0]:
                    if definition not in definitions:
                        definitions.append(definition)
                    linked = relations.setdefault(definition, ([], []))
                    add_unique(linked[0], synonyms, MAX_SYNONYMS)
                    add_unique(linked[1], antonyms, MAX_ANTONYMS)
                for example in item[1]:
                    if example not in examples:
                        examples.append(example)
            pronunciations = []
            for pronunciation in entry.get("pronunciation", []):
                if isinstance(pronunciation, dict):
                    value = pronunciation.get("value", "")
                    variety = pronunciation.get("variety", "")
                    pronunciation_text = f"{variety} /{value}/" if variety else f"/{value}/"
                else:
                    pronunciation_text = f"/{pronunciation}/"
                if pronunciation_text not in pronunciations:
                    pronunciations.append(pronunciation_text)
            if definitions:
                key = word.lower()
                example_texts = []
                for example in examples:
                    if not isinstance(example, str):
                        example = example.get("text", "") if isinstance(example, dict) else str(example)
                    if example and example not in example_texts:
                        example_texts.append(example)
                record = rows.setdefault(key, {"word": word, "parts": [], "definitions": [], "examples": [], "pronunciations": [], "sections": {}})
                section_pos = "a" if pos == "s" else pos
                section = record["sections"].setdefault(
                    section_pos,
                    {"part": section_pos, "definitions": [], "synonyms": [], "antonyms": [], "examples": []}
                )
                for definition in definitions:
                    synonyms, antonyms = relations.get(definition, ([], []))
                    if definition not in section["definitions"]:
                        section["definitions"].append(definition)
                        section["synonyms"].append([])
                        section["antonyms"].append([])
                    index = section["definitions"].index(definition)
                    add_unique(section["synonyms"][index], synonyms, MAX_SYNONYMS)
                    add_unique(section["antonyms"][index], antonyms, MAX_ANTONYMS)
                for example in example_texts:
                    if example not in section["examples"]:
                        section["examples"].append(example)
                if pos not in record["parts"]:
                    record["parts"].append(pos)
                for definition in definitions:
                    if definition not in record["definitions"]:
                        record["definitions"].append(definition)
                for example in example_texts:
                    if example not in record["examples"]:
                        record["examples"].append(example)
                for pronunciation in pronunciations:
                    if pronunciation not in record["pronunciations"]:
                        record["pronunciations"].append(pronunciation)

def compact_section(section):
    """Drops thesaurus lists that are empty for every meaning, to keep the database lean."""
    compact = dict(section)
    for key in ("synonyms", "antonyms"):
        if not any(compact[key]):
            del compact[key]
    return compact


rows = {
    key: (
        record["word"],
        key,
        " · ".join(record["parts"]),
        "\n".join(f"{i + 1}. {definition}" for i, definition in enumerate(record["definitions"])),
        "\n".join(record["examples"]),
        " · ".join(record["pronunciations"]),
        json.dumps([compact_section(section) for section in record["sections"].values()], ensure_ascii=False, separators=(",", ":")),
        guides.get(key, ""),
    )
    for key, record in rows.items()
}

out.parent.mkdir(parents=True, exist_ok=True)
if out.exists():
    out.unlink()
db = sqlite3.connect(out)
db.execute("PRAGMA journal_mode=OFF")
db.execute("PRAGMA synchronous=OFF")
db.execute("CREATE TABLE entries (word TEXT NOT NULL, word_lc TEXT NOT NULL, part TEXT NOT NULL, definition TEXT NOT NULL, example TEXT NOT NULL, pronunciation TEXT NOT NULL DEFAULT '', origin TEXT NOT NULL DEFAULT '', sections TEXT NOT NULL DEFAULT '[]', pronunciation_guide TEXT NOT NULL DEFAULT '')")
db.executemany("INSERT INTO entries(word, word_lc, part, definition, example, pronunciation, sections, pronunciation_guide) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", rows.values())
db.execute("CREATE INDEX entries_word_lc ON entries(word_lc)")
db.execute("CREATE INDEX entries_word ON entries(word)")
db.execute("PRAGMA user_version=6")
db.commit()
db.close()
print(f"Wrote {len(rows):,} entries to {out} ({out.stat().st_size:,} bytes)")
