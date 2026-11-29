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


def _as_tuple(strokes):
    # ponytail: Chaquopy passes Collections.singletonList; that is not Python-iterable
    try:
        return tuple(str(s) for s in strokes)
    except TypeError:
        return tuple(str(strokes[i]) for i in range(len(strokes)))


def lookup(mod, strokes) -> str | None:
    key = _as_tuple(strokes)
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


def _as_str_map(static) -> dict[str, str]:
    try:
        return {str(k): str(v) for k, v in dict(static).items()}
    except Exception:
        out: dict[str, str] = {}
        keys = static.keySet().toArray() if hasattr(static, "keySet") else []
        for key in keys:
            got = static.get(key)
            if got is not None:
                out[str(key)] = str(got)
        return out


def needs_parents(mod) -> bool:
    return hasattr(mod, "PARENTS")


def set_parents(mod, static, live) -> None:
    """Afterburner PARENTS: JSON maps in `static`, live stack (engines) via `live.get`."""
    if not hasattr(mod, "PARENTS"):
        return
    frozen = _as_str_map(static)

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


if __name__ == "__main__":
    class _NotIter:
        def __init__(self, items):
            self._items = items

        def __len__(self):
            return len(self._items)

        def __getitem__(self, i):
            return self._items[i]

    assert _as_tuple(["KAT"]) == ("KAT",)
    assert _as_tuple(_NotIter(["KAT", "T"])) == ("KAT", "T")

    class _WithParents:
        PARENTS = {}

    class _Bare:
        pass

    assert needs_parents(_WithParents())
    assert not needs_parents(_Bare())
    print("ok")
