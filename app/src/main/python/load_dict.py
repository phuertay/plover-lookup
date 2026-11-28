"""Load a Plover .py dictionary from a path and call lookup / reverse_lookup.

The app is a shell. Dict files stay the source of the rules.
"""

from __future__ import annotations

import importlib.util
import sys
from collections import defaultdict


def load(path: str):
    name = "_bundle_" + str(abs(hash(path)))
    spec = importlib.util.spec_from_file_location(name, path)
    if spec is None or spec.loader is None:
        raise ImportError(path)
    mod = importlib.util.module_from_spec(spec)
    sys.modules[name] = mod
    spec.loader.exec_module(mod)
    return mod


def longest_key(mod) -> int:
    return int(getattr(mod, "LONGEST_KEY", 1))


def lookup(mod, strokes) -> str | None:
    key = tuple(strokes)
    limit = longest_key(mod)
    if len(key) > limit:
        return None
    try:
        got = mod.lookup(key)
    except (KeyError, AssertionError):
        return None
    if got is None:
        return None
    return str(got)


def reverse_lookup(mod, text: str) -> list[str]:
    fn = getattr(mod, "reverse_lookup", None)
    if fn is None:
        return []
    try:
        rows = fn(text)
    except (KeyError, AssertionError):
        return []
    out = []
    for item in rows or ():
        if isinstance(item, str):
            out.append(item)
        else:
            out.append("/".join(item))
    return out


def set_parents(mod, static, live) -> None:
    """Afterburner PARENTS: JSON maps in `static`, live stack (engines) via `live.get`."""
    if not hasattr(mod, "PARENTS"):
        return
    frozen = {str(k): str(v) for k, v in dict(static).items()}

    class _Parents:
        def __contains__(self, key):
            key = str(key)
            if key in frozen:
                return True
            return self._live(key) is not None

        def __getitem__(self, key):
            got = self.get(key)
            if got is None:
                raise KeyError(key)
            return got

        def get(self, key, default=None):
            key = str(key)
            if key in frozen:
                return frozen[key]
            got = self._live(key)
            return default if got is None else got

        def items(self):
            return frozen.items()

        def keys(self):
            return frozen.keys()

        def values(self):
            return frozen.values()

        def _live(self, key):
            if live is None:
                return None
            got = live.get(key)
            if got is None:
                return None
            return str(got)

    mod.PARENTS = _Parents()
    rev = defaultdict(list)
    for stroke, text in frozen.items():
        if text and not text.startswith("{"):
            rev[text].append(stroke)
    mod._PARENTS_REV = dict(rev)
