from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "dist" / "playable-ad.zip"
MAX_BYTES = 5 * 1024 * 1024
EXCLUDED = {"assets/source/source_asset_sheet.png"}


def package():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    files = [
        path for path in ROOT.rglob("*")
        if path.is_file()
        and path != OUTPUT
        and path.relative_to(ROOT).as_posix() not in EXCLUDED
        and path.relative_to(ROOT).parts[0] in {"index.html", "css", "js", "assets"}
    ]
    with ZipFile(OUTPUT, "w", ZIP_DEFLATED, compresslevel=9) as archive:
        for path in sorted(files):
            archive.write(path, path.relative_to(ROOT).as_posix())

    size = OUTPUT.stat().st_size
    if size > MAX_BYTES:
        OUTPUT.unlink()
        raise SystemExit(f"Package is {size} bytes; the maximum is {MAX_BYTES} bytes.")
    print(f"Created {OUTPUT.relative_to(ROOT)} ({size} bytes, {len(files)} files)")


if __name__ == "__main__":
    package()
