# Lookup bundle

The phone runs the `.py` with CPython. Import a JSON map, a `.py` dict, or a zip of those files. Top of the list wins.

A zip does **not** need `stack.toml`. Without it, `.json` and `.py` files keep zip order. `.yaml` next to a `.py` is data, not a row. `stack.toml` is only if you want an explicit order:

```toml
# first listed wins
files = [
  "user.json",
  "jeff-phrasing-contracted.py",
  "lapwing-base.json",
  "Josiah_afterburner.py",
]
```

`stack.json` (`files` or old `top_wins`) still works. Do not import the index file alone.

```bash
python scripts/pack_bundle.py -o lookup-bundle.zip user.json shrimple.py lapwing-base.json Josiah_afterburner.py
```

Argument order is stack order. The packer writes `stack.toml`; you can delete it. A Plover `.py` is `lookup(tuple)` / `KeyError`. Put sibling data (`shrimple.yaml`) in the same zip.
