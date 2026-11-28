# Lookup bundle

The phone runs Python (Chaquopy / CPython). A `.py` dictionary is loaded and its `lookup` is called. The app does not contain Jeff / Emily / Harri / afterburner / Shrimple walkers.

Three imports:

| What you have | What to import |
|---|---|
| Plover JSON map (`{"KAT": "cat"}`) | the `.json` itself |
| One Plover `.py` dict (`lookup` / `KeyError`) | the `.py` itself, or a zip |
| A full stack (maps and Python dicts, firmware order) | a **zip bundle** with `stack.toml` |

`stack.toml` / `stack.json` / `maps.json` alone are indexes. Import the zip.

## First stroke wins

`stack.toml` `files` is the dictionary order, first row highest. That is the Plover / firmware rule. `{plover:deleted}` on a winning map hides the stroke; later rows cannot bring it back.

Afterburner parents are everything **above** it in that list: maps **and** earlier `.py` dicts.

## Zip layout

Flat zip (no folders required):

```
stack.toml
user.json
lapwing-base.json
shrimple.py
shrimple.yaml
jeff-phrasing-contracted.py
emily-symbols.py
Harri_numbers.py
Josiah_afterburner.py
josiah_us.json
```

Each map keeps its own file name so lookup can show the source dictionary. Do not merge adjacent JSON files.

Python dicts may read sibling files (`shrimple.yaml`, `josiah_us.json`). Put those in the zip next to the `.py`. They are not extra stack rows unless they are also maps.

### `stack.toml`

```toml
# first listed wins
files = [
  "user.json",
  "jeff-phrasing-contracted.py",
  "lapwing-base.json",
  "Josiah_afterburner.py",
]
```

`.json` is a Plover map (stroke keys, string values; non-string values skipped). `.py` is a Plover dictionary:

```python
LONGEST_KEY = 1

def lookup(key):          # key is a tuple of stroke strings
    ...
    raise KeyError        # miss — never return wrong text

def reverse_lookup(text): # optional
    return []
```

`stack.json` with `"files": [...]` or the older `"top_wins"` rows still imports.

## Pack tool

From this repo:

```bash
python scripts/pack_bundle.py -o lookup-bundle.zip user.json shrimple.py jeff-phrasing-contracted.py lapwing-base.json Josiah_afterburner.py
```

Argument order is stack order. `shrimple.py` pulls `shrimple.yaml` from the same directory. Unknown `.py` is copied, not refused.

## Adding your own way

**JSON map.** Import it, or pass it to `pack_bundle.py`. Done.

**New generative dictionary.** Ship a Plover `.py` (`lookup` raises `KeyError` on a miss). List it in `stack.toml`. Put any data files it opens (`open(__file__)` siblings) in the same zip. Open a pull request if the standard should mention it.

No Kotlin walker. No table dump. No exhaustive JSON.
