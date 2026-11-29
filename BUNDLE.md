# Lookup Bundle

## Bundle Format

A zip of the dictionaries. The top file wins.

- `.json` is a Plover map: `{"KAT": "cat"}`. Non-string values are skipped.
- `.py` is a Plover dictionary. `lookup` receives a tuple of strokes and raises `KeyError` on a miss. `reverse_lookup` is optional.
- A `.yaml` beside a `.py` is data for that dictionary, not its own row.

`stack.toml` is optional. Without it, `.json` and `.py` keep zip order. With it, `files = [...]` is the order, first listed wins:

```toml
files = [
  "user.json",
  "jeff-phrasing-contracted.py",
  "lapwing-base.json",
  "Josiah_afterburner.py",
]
```

`stack.json` with `files` or the old `top_wins` still works. Import the zip, not the index file alone.

## Make a Bundle

On the PC where Plover is installed, double-click `Make bundle.bat`.

It finds `plover.cfg` the way Plover does: next to the program, or under AppData Local or Roaming. `PLOVER_CONFIG` overrides that. It takes the enabled dictionaries, in that order, and writes `lookup-bundle.zip` on the Desktop. Import that zip.

From this repo, the same tool accepts an explicit list. Argument order is stack order:

```bash
python scripts/pack_bundle.py -o lookup-bundle.zip user.json shrimple.py lapwing-base.json Josiah_afterburner.py
```

No arguments does what the double-click does. The packer also writes `stack.toml`. The app does not need it.
