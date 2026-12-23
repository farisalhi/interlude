#!/usr/bin/env python3
"""Convert Open English Wordnet JSON exports into the app's compact SQLite database."""
import json
import re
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


# Examples come from a meaning's synset, which several words share, so many are
# written for one of the others ("I am not minded to answer" under "disposed").
# Only those that use the headword itself, or one of its inflections, are kept.
SUFFIXES = r"(?:s|es|d|ed|ing|er|ers|est|'s|\u2019s)?"
VOWELS = "aeiou"


def word_pattern(part):
    part = part.lower()
    stem = re.escape(part)
    alternatives = [stem + SUFFIXES]
    if len(part) >= 3 and part.endswith("e"):
        alternatives.append(re.escape(part[:-1]) + "(?:ing|ed|er|ers|est)")
    if len(part) >= 3 and part.endswith("y") and part[-2] not in VOWELS:
        alternatives.append(re.escape(part[:-1]) + "(?:ies|ied|ier|iest)")
    if len(part) >= 2 and part[-1] not in VOWELS + "wxy" and part[-1].isalpha():
        # A doubled final consonant: run, running; stop, stopped.
        alternatives.append(stem + re.escape(part[-1]) + "(?:ed|ing|er|ers|est)")
    if part.endswith("c"):
        alternatives.append(stem + "k(?:ed|ing|er|ers)")
    return "(?:" + "|".join(alternatives) + ")"


def usage_matcher(word, forms):
    """A regex that finds [word], inflected, or one of its irregular [forms], in a sentence."""
    parts = [p for p in re.split(r"[\s\-]+", word) if p]
    if not parts:
        return None
    # A phrase may be split by a few words: "put it off" for "put off".
    gap = r"(?:[\s\-]+|\W+(?:[\w'\u2019]+\W+){1,3})"
    patterns = [gap.join(word_pattern(p) for p in parts)]
    patterns += [re.escape(form.replace("_", " ").lower()) for form in forms if isinstance(form, str) and form.strip()]
    return re.compile(r"(?<![\w])(?:" + "|".join(patterns) + r")(?![\w])", re.IGNORECASE)

rows = {}
# Irregular forms and the headwords they belong to ("went" -> "go", "mice" -> "mouse").
# WordNet leaves out "does", which would otherwise pass for the plural of "doe".
forms = {("does", "do"): None}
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
                for form in entry.get("form", []):
                    form = form.replace("_", " ").strip().lower() if isinstance(form, str) else ""
                    if form and form != key:
                        forms.setdefault((form, key))
                uses_word = usage_matcher(word, entry.get("form", []))
                example_texts = []
                for example in examples:
                    if not isinstance(example, str):
                        example = example.get("text", "") if isinstance(example, dict) else str(example)
                    if example and example not in example_texts and uses_word.search(example):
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


def spelling_weight(record, key):
    """How likely a word is to be the one meant by a misspelling, 0 to 8: words with
    a pronunciation guide, ordinary words over names, and words with many meanings."""
    return (
        (2 if guides.get(key) else 0)
        + (2 if record["word"] == key else 0)
        + min(len(record["definitions"]), 4)
    )


# Single words "Did you mean" can offer, small enough for the app to read whole.
spellings = [
    (record["word"], spelling_weight(record, key))
    for key, record in rows.items()
    if len(key) >= 3 and re.fullmatch(r"[^\W\d_]+(?:['\-][^\W\d_]+)*", key)
]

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
db.execute("CREATE TABLE forms (form TEXT NOT NULL, word_lc TEXT NOT NULL, PRIMARY KEY (form, word_lc)) WITHOUT ROWID")
db.executemany("INSERT INTO forms(form, word_lc) VALUES (?, ?)", forms)
db.execute("CREATE TABLE spellings (word TEXT NOT NULL, weight INTEGER NOT NULL)")
db.executemany("INSERT INTO spellings(word, weight) VALUES (?, ?)", spellings)
db.execute("PRAGMA user_version=8")
db.commit()
db.close()
print(f"Wrote {len(rows):,} entries to {out} ({out.stat().st_size:,} bytes)")
