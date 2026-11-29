"""Pack lookup-bundle.zip from an ordered list of maps and Python dictionaries.

Argument order is stack order (first wins). Writes stack.toml; the app does
not require it (zip order of .json/.py is enough). A .py is copied as-is.
shrimple.py pulls sibling shrimple.yaml. JSON maps stay JSON.
"""

from __future__ import annotations

import argparse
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
        if path.name.casefold() in {name.casefold() for name in files}:
            if not layer:
                return
            raise SystemExit(f"duplicate name {path.name}")
        files[path.name] = path
        if layer:
            layers.append(path.name)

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


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("-o", "--out", type=Path, required=True)
    parser.add_argument("files", nargs="+", type=Path)
    args = parser.parse_args()
    pack(args.files, args.out)


if __name__ == "__main__":
    main()
