"""Pack lookup-bundle.zip from JSON maps and Python dictionaries.

Pass files (argument order is stack order), or no arguments to read the
Plover config and write lookup-bundle.zip on the Desktop.
"""

from __future__ import annotations

import argparse
import configparser
import ctypes
import json
import os
import tempfile
import zipfile
from pathlib import Path

INDEX_NAMES = {"stack.toml", "stack.json", "maps.json"}


def toml_stack(files: list[str]) -> str:
    lines = ["# first listed wins", "files = ["]
    for name in files:
        escaped = name.replace("\\", "\\\\").replace('"', '\\"')
        lines.append(f'  "{escaped}",')
    lines.append("]")
    return "\n".join(lines) + "\n"


def pack(paths: list[Path], dest: Path) -> None:
    layers: list[str] = []
    files: dict[str, Path] = {}

    def add_file(path: Path, layer: bool) -> None:
        path = path.resolve()
        for have in files.values():
            if have == path:
                return
        arc = path.name
        stem, suffix = path.stem, path.suffix
        n = 2
        taken = {name.casefold() for name in files}
        while arc.casefold() in taken:
            arc = f"{stem}-{n}{suffix}"
            n += 1
        files[arc] = path
        if layer:
            layers.append(arc)

    for path in paths:
        if not path.is_file():
            raise SystemExit(f"missing {path}")
        key = path.name.casefold()
        if key in INDEX_NAMES:
            raise SystemExit(f"{path.name} is an index; pass the maps and .py files")
        if key.endswith("_tables.json"):
            raise SystemExit(f"{path.name} is leftover tables; pass the .py")
        suffix = path.suffix.lower()
        if suffix in {".yaml", ".yml"}:
            py = path.with_suffix(".py")
            if not py.is_file():
                py = path.with_name("shrimple.py")
            if not py.is_file():
                raise SystemExit(f"{path.name} needs a sibling .py (shrimple.py)")
            add_file(py, layer=True)
            add_file(path, layer=False)
            continue
        if suffix == ".py":
            add_file(path, layer=True)
            yaml = path.with_name("shrimple.yaml") if path.name.casefold() == "shrimple.py" else path.with_suffix(".yaml")
            if yaml.is_file():
                add_file(yaml, layer=False)
            continue
        if suffix != ".json":
            raise SystemExit(f"not a map or Python dict: {path.name}")
        add_file(path, layer=True)
    if not layers:
        raise SystemExit("no layers")
    dest.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(dest, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("stack.toml", toml_stack(layers))
        for name, src in files.items():
            zf.write(src, name)
    with zipfile.ZipFile(dest) as zf:
        names = zf.namelist()
        if "stack.toml" not in names:
            raise SystemExit("stack.toml missing")
        for name in layers:
            if name not in names:
                raise SystemExit(f"zip missing {name}")
    print(f"layers {len(layers)} {dest}")


def find_plover_config() -> Path:
    candidates: list[Path] = []
    env = os.environ.get("PLOVER_CONFIG")
    if env:
        candidates.append(Path(env))
    local = os.environ.get("LOCALAPPDATA")
    if local:
        candidates.append(Path(local) / "plover" / "plover" / "plover.cfg")
    appdata = os.environ.get("APPDATA")
    if appdata:
        candidates.append(Path(appdata) / "plover" / "plover.cfg")
    home = Path.home()
    candidates.append(home / ".config" / "plover" / "plover.cfg")
    candidates.append(home / "Library" / "Application Support" / "plover" / "plover.cfg")
    for path in candidates:
        if path.is_file():
            return path
    raise SystemExit("Plover config not found. Install Plover, or set PLOVER_CONFIG.")


def plover_dictionary_paths(cfg: Path | None = None) -> list[Path]:
    """Enabled dictionaries, Plover order. Relative paths sit next to plover.cfg."""
    cfg = cfg or find_plover_config()
    parser = configparser.RawConfigParser()
    parser.read(cfg, encoding="utf-8")
    name = parser.get("System", "name", fallback="").strip()
    section = f"System: {name}" if name else ""
    if not section or not parser.has_option(section, "dictionaries"):
        section = ""
        for candidate in parser.sections():
            if candidate.startswith("System:") and parser.has_option(candidate, "dictionaries"):
                section = candidate
                break
    if not section:
        raise SystemExit(f"no dictionaries in {cfg}")
    try:
        rows = json.loads(parser.get(section, "dictionaries"))
    except json.JSONDecodeError as error:
        raise SystemExit(f"dictionaries in {cfg} are not JSON") from error
    found: list[Path] = []
    for row in rows:
        if not isinstance(row, dict) or not row.get("enabled", True):
            continue
        raw = str(row.get("path", "")).strip()
        if not raw:
            continue
        path = Path(os.path.expanduser(raw))
        if not path.is_file():
            # ponytail: Plover stores relative paths next to plover.cfg
            path = (cfg.parent / raw).resolve() if not Path(os.path.expanduser(raw)).is_absolute() else path
        if not path.is_file():
            raise SystemExit(f"missing {raw}")
        if path.suffix.lower() not in {".json", ".py", ".yaml", ".yml"}:
            print(f"skip {path.name}")
            continue
        found.append(path)
    if not found:
        raise SystemExit(f"no enabled dictionaries in {cfg}")
    return found


def desktop_zip() -> Path:
    folder = Path.home() / "Desktop"
    if os.name == "nt":
        buf = ctypes.create_unicode_buffer(32768)
        if ctypes.windll.shell32.SHGetFolderPathW(None, 0, None, 0, buf) == 0:
            desktop = Path(buf.value)
            if desktop.is_dir():
                folder = desktop
    if not folder.is_dir():
        folder = Path.home()
    return folder / "lookup-bundle.zip"


def self_check() -> None:
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        cfg_dir = root / "cfg"
        maps = root / "maps"
        cfg_dir.mkdir()
        maps.mkdir()
        (maps / "user.json").write_text('{"KAT": "cat"}\n', encoding="utf-8")
        (cfg_dir / "emily-symbols.py").write_text("LONGEST_KEY = 1\n", encoding="utf-8")
        (maps / "skip.rtf").write_text("nope", encoding="utf-8")
        user = str(maps / "user.json").replace("\\", "/")
        skipped = str(maps / "skip.rtf").replace("\\", "/")
        cfg = cfg_dir / "plover.cfg"
        cfg.write_text(
            "\n".join([
                "[System]",
                "name = English Stenotype",
                "",
                "[System: English Stenotype]",
                "dictionaries = ["
                '{"enabled": false, "path": "off.json"},'
                f'{{"enabled": true, "path": "{user}"}},'
                f'{{"enabled": true, "path": "{skipped}"}},'
                '{"enabled": true, "path": "emily-symbols.py"}'
                "]",
                "",
            ]),
            encoding="utf-8",
        )
        found = plover_dictionary_paths(cfg)
        assert [path.name for path in found] == ["user.json", "emily-symbols.py"], found
        dest = root / "lookup-bundle.zip"
        pack(found, dest)
        with zipfile.ZipFile(dest) as zf:
            names = zf.namelist()
        assert "user.json" in names and "emily-symbols.py" in names
        assert "off.json" not in names and "skip.rtf" not in names
    print("ok")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--from-plover", action="store_true")
    parser.add_argument("--self-check", action="store_true")
    parser.add_argument("-o", "--out", type=Path)
    parser.add_argument("files", nargs="*", type=Path)
    args = parser.parse_args()
    if args.self_check:
        self_check()
        return
    dest = args.out or desktop_zip()
    if args.files and not args.from_plover:
        pack([path for path in args.files], dest)
        return
    paths = plover_dictionary_paths()
    for path in paths:
        print(path.name)
    pack(paths, dest)


if __name__ == "__main__":
    main()
