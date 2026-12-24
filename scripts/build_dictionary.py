#!/usr/bin/env python3
"""Build the offline dictionary asset (app/src/main/assets/dictionary.db) from
Open English WordNet (OEWN) data in the Princeton WordNet Database (WNDB) format.

Usage:
    python3 scripts/build_dictionary.py /path/to/unzipped/oewn2026 app/src/main/assets/dictionary.db

The input directory must contain the raw WNDB files as distributed in the OEWN
release zip: index.{noun,verb,adj,adv}, data.{noun,verb,adj,adv}, and
{noun,verb,adj,adv}.exc.

This is a one-off build-time tool. It is NOT wired into the Gradle build; run it
manually whenever the bundled dictionary needs to be regenerated or upgraded to a
newer OEWN release, then commit the resulting dictionary.db.

Output schema (SQLite, written via Python's stdlib sqlite3):

    entries(id INTEGER PRIMARY KEY, lemma TEXT NOT NULL, pos TEXT NOT NULL)
        One row per (lemma, part-of-speech) pair found in the index files.
        `pos` is a single letter: n/v/a/r. WordNet's adjective-satellite `s`
        synset type is only distinguished in data.adj; the index files already
        fold it into `a`, so entries.pos is never 's'.
        Multi-word lemmas (WordNet joins them with "_", e.g. "get_up") are
        stored with underscores converted to spaces ("get up") since this is
        the user-facing display form Task 3 will show; this is a documented
        choice, not mandated by the brief.
        Indexed on `lemma`.

    senses(id INTEGER PRIMARY KEY, entry_id INTEGER NOT NULL REFERENCES entries(id),
           gloss TEXT NOT NULL, sense_order INTEGER NOT NULL)
        One row per (entry, synset) membership, i.e. one row per sense of a
        lemma. `gloss` is the synset's definition/examples text from the data
        file (verbatim text after the "|" separator). `sense_order` is
        1-based, in the order the synset offsets appear in the index file
        for that lemma (WordNet lists them most-frequent-sense first).

    inflections(surface_form TEXT NOT NULL, entry_id INTEGER NOT NULL REFERENCES entries(id))
        Precomputed surface-form -> base-entry lookup table. Populated from
        two sources:
          (a) every literal mapping in noun.exc/verb.exc/adj.exc/adv.exc
              (e.g. "mice mouse", "went go").
          (b) every regular form obtained by applying WordNet's own Morphy
              suffix rules (see SUFFIX_RULES below) to every lemma already in
              `entries`, skipping any generated form identical to its own
              lemma.
        Indexed on `surface_form`. Rows are de-duplicated on
        (surface_form, entry_id).

See docs/plans task-2-brief.md (in .superpowers/sdd/2026-12-23-highlights-and-dictionary/)
for the full specification this script implements.
"""
from __future__ import annotations

import sqlite3
import sys
from pathlib import Path

# Map OEWN/WNDB file suffix -> single-letter pos code used in entries.pos.
POS_FILES = {
    "noun": "n",
    "verb": "v",
    "adj": "a",
    "adv": "r",
}

# WordNet's own Morphy suffix-detachment rules, as documented (suffix -> replacement),
# i.e. the rule "s -> ''" is applied by morphy to strip a plural "s" off a surface form
# to find the base lemma. This script runs the rules in the opposite direction: given a
# base lemma already in `entries`, it generates the regular inflected surface form by
# reversing the rule (strip the replacement off the lemma if present, append the suffix).
SUFFIX_RULES: dict[str, list[tuple[str, str]]] = {
    "n": [
        ("s", ""),
        ("ses", "s"),
        ("xes", "x"),
        ("zes", "z"),
        ("ches", "ch"),
        ("shes", "sh"),
        ("men", "man"),
        ("ies", "y"),
    ],
    "v": [
        ("s", ""),
        ("ies", "y"),
        ("es", "e"),
        ("es", ""),
        ("ed", "e"),
        ("ed", ""),
        ("ing", "e"),
        ("ing", ""),
    ],
    "a": [
        ("er", ""),
        ("est", ""),
        ("er", "e"),
        ("est", "e"),
    ],
    "r": [],  # Adverbs have no suffix rules.
}


def _delatinize(lemma_field: str) -> str:
    """Convert a WNDB lemma token to a display-friendly lemma.

    WordNet joins multi-word lemmas with underscores (e.g. "get_up"); this
    project stores the user-facing display form with spaces instead.
    """
    return lemma_field.replace("_", " ")


def parse_data_file(path: Path) -> dict[str, str]:
    """Parse a data.{pos} WNDB file into {synset_offset: gloss}.

    Each non-header line is:
        synset_offset lex_filenum ss_type w_cnt word lex_id [word lex_id...]
        p_cnt [ptr_symbol synset_offset pos source/target]... [frame data] | gloss

    We only need the synset_offset (first whitespace field) and the gloss
    (everything after the first "|"), so the pointer/frame fields in between
    are not parsed in detail.
    """
    offset_to_gloss: dict[str, str] = {}
    with path.open("r", encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("  "):
                continue  # license header line
            if not line.strip():
                continue
            structural, sep, gloss_part = line.partition("|")
            if not sep:
                continue
            offset = structural.split(None, 1)[0]
            gloss = gloss_part.strip()
            offset_to_gloss[offset] = gloss
    return offset_to_gloss


def parse_index_file(path: Path, pos: str):
    """Parse an index.{pos} WNDB file.

    Each non-header line is:
        lemma pos synset_cnt p_cnt [ptr_symbol...]*p_cnt sense_cnt tagsense_cnt
        synset_offset...*synset_cnt

    Yields (lemma, pos, [synset_offset, ...]) with offsets in sense order
    (index order == WordNet's frequency-of-use order, most common sense first).
    """
    with path.open("r", encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("  "):
                continue
            line = line.strip()
            if not line:
                continue
            tokens = line.split()
            lemma_field = tokens[0]
            file_pos = tokens[1]
            synset_cnt = int(tokens[2])
            p_cnt = int(tokens[3])
            idx = 4 + p_cnt
            # tokens[idx] == sense_cnt (duplicate of synset_cnt), tokens[idx+1] == tagsense_cnt
            idx += 2
            offsets = tokens[idx : idx + synset_cnt]
            assert len(offsets) == synset_cnt, (
                f"expected {synset_cnt} synset offsets, got {len(offsets)}: {line!r}"
            )
            assert file_pos == pos, f"unexpected pos {file_pos!r} in {path.name}"
            yield _delatinize(lemma_field), pos, offsets


def parse_exc_file(path: Path):
    """Parse a {pos}.exc file: lines of 'inflected_form base_lemma [base_lemma...]'."""
    if not path.exists():
        return
    with path.open("r", encoding="utf-8") as fh:
        for line in fh:
            line = line.strip()
            if not line:
                continue
            tokens = line.split()
            surface = _delatinize(tokens[0])
            for base in tokens[1:]:
                yield surface, _delatinize(base)


def generate_regular_forms(lemma: str, pos: str) -> set[str]:
    """Apply WordNet's Morphy suffix rules (in reverse) to a base lemma."""
    forms: set[str] = set()
    for suffix, replacement in SUFFIX_RULES.get(pos, []):
        if not lemma.endswith(replacement):
            continue
        stem = lemma if replacement == "" else lemma[: -len(replacement)]
        candidate = stem + suffix
        if candidate and candidate != lemma:
            forms.add(candidate)
    return forms


def build(oewn_dir: Path, out_path: Path) -> None:
    if out_path.exists():
        out_path.unlink()
    out_path.parent.mkdir(parents=True, exist_ok=True)

    conn = sqlite3.connect(str(out_path))
    cur = conn.cursor()
    cur.execute(
        "CREATE TABLE entries (id INTEGER PRIMARY KEY, lemma TEXT NOT NULL, pos TEXT NOT NULL)"
    )
    cur.execute(
        "CREATE TABLE senses (id INTEGER PRIMARY KEY, entry_id INTEGER NOT NULL REFERENCES entries(id), "
        "gloss TEXT NOT NULL, sense_order INTEGER NOT NULL)"
    )
    cur.execute(
        "CREATE TABLE inflections (surface_form TEXT NOT NULL, entry_id INTEGER NOT NULL REFERENCES entries(id))"
    )

    entry_id_by_lemma_pos: dict[tuple[str, str], int] = {}
    lemmas_by_pos: dict[str, list[str]] = {"n": [], "v": [], "a": [], "r": []}
    next_entry_id = 1
    next_sense_id = 1
    sense_rows: list[tuple[int, int, str, int]] = []
    entry_rows: list[tuple[int, str, str]] = []

    for suffix, pos in POS_FILES.items():
        index_path = oewn_dir / f"index.{suffix}"
        data_path = oewn_dir / f"data.{suffix}"
        print(f"Parsing {data_path.name} ...", file=sys.stderr)
        offset_to_gloss = parse_data_file(data_path)
        print(f"  {len(offset_to_gloss)} synsets", file=sys.stderr)

        print(f"Parsing {index_path.name} ...", file=sys.stderr)
        count = 0
        for lemma, lpos, offsets in parse_index_file(index_path, pos):
            entry_id = next_entry_id
            next_entry_id += 1
            entry_rows.append((entry_id, lemma, lpos))
            entry_id_by_lemma_pos[(lemma, lpos)] = entry_id
            lemmas_by_pos[pos].append(lemma)
            for order, offset in enumerate(offsets, start=1):
                gloss = offset_to_gloss.get(offset)
                if gloss is None:
                    print(
                        f"  WARNING: no gloss found for offset {offset} (lemma {lemma!r}, pos {pos!r})",
                        file=sys.stderr,
                    )
                    continue
                sense_rows.append((next_sense_id, entry_id, gloss, order))
                next_sense_id += 1
            count += 1
        print(f"  {count} entries", file=sys.stderr)

    cur.executemany("INSERT INTO entries (id, lemma, pos) VALUES (?, ?, ?)", entry_rows)
    cur.executemany(
        "INSERT INTO senses (id, entry_id, gloss, sense_order) VALUES (?, ?, ?, ?)",
        sense_rows,
    )

    # inflections: (a) exception-file literal mappings, (b) generated regular forms.
    inflection_pairs: set[tuple[str, int]] = set()

    for suffix, pos in POS_FILES.items():
        exc_path = oewn_dir / f"{suffix}.exc"
        print(f"Parsing {exc_path.name} ...", file=sys.stderr)
        exc_count = 0
        exc_unmatched = 0
        for surface, base in parse_exc_file(exc_path):
            entry_id = entry_id_by_lemma_pos.get((base, pos))
            if entry_id is None:
                exc_unmatched += 1
                continue
            inflection_pairs.add((surface, entry_id))
            exc_count += 1
        print(f"  {exc_count} exception mappings ({exc_unmatched} unmatched base lemmas)", file=sys.stderr)

    for pos, lemmas in lemmas_by_pos.items():
        for lemma in lemmas:
            entry_id = entry_id_by_lemma_pos[(lemma, pos)]
            for form in generate_regular_forms(lemma, pos):
                inflection_pairs.add((form, entry_id))

    print(f"Total inflection rows: {len(inflection_pairs)}", file=sys.stderr)
    cur.executemany(
        "INSERT INTO inflections (surface_form, entry_id) VALUES (?, ?)",
        inflection_pairs,
    )

    cur.execute("CREATE INDEX idx_entries_lemma ON entries(lemma)")
    cur.execute("CREATE INDEX idx_inflections_surface_form ON inflections(surface_form)")

    conn.commit()
    conn.execute("VACUUM")
    conn.close()

    print(f"Wrote {out_path} ({out_path.stat().st_size} bytes)", file=sys.stderr)
    print(
        f"entries={len(entry_rows)} senses={len(sense_rows)} inflections={len(inflection_pairs)}",
        file=sys.stderr,
    )


def main() -> None:
    if len(sys.argv) != 3:
        print(
            "usage: build_dictionary.py <unzipped-oewn-dir> <output-dictionary.db-path>",
            file=sys.stderr,
        )
        sys.exit(1)
    oewn_dir = Path(sys.argv[1])
    out_path = Path(sys.argv[2])
    build(oewn_dir, out_path)


if __name__ == "__main__":
    main()
