#!/usr/bin/env python3
"""Copy the supplied PNGs and music without re-encoding, index them, verify the APK by content."""
from argparse import ArgumentParser
from collections import Counter, defaultdict
from hashlib import sha256
from pathlib import Path
from zipfile import ZipFile
import re

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "app/src/main/assets/art"
PNG = b"\x89PNG\r\n\x1a\n"


def ensure(ok, detail):
    if not ok:
        raise ValueError(detail)


def clean_name(entry):
    # Some macOS archives have UTF-8 names but omit the EFS bit.
    return entry.filename if entry.flag_bits & 0x800 else entry.filename.encode("cp437").decode("utf-8")


def scan(archive):
    for info in archive.infolist():
        if info.is_dir() or not info.filename.lower().endswith(".png"):
            continue
        path = clean_name(info)
        if any(n.startswith(".") or n == "__MACOSX" for n in path.split("/")):
            continue
        ensure(info.file_size < 16_777_216, path)
        data = archive.read(info)
        ensure(data.startswith(PNG), path)
        yield path, data


def index_blocks(path):
    labels = {}
    for line in (ROOT / "tools/tiles.txt").read_text(encoding="utf-8").splitlines():
        theme, title, *names = line.split()
        ensure(len(names) == 16 and int(theme) not in labels, line)
        labels[int(theme)] = [title, *names]
    themes = defaultdict(dict)
    aux = {}
    with ZipFile(path) as z:
        for name, data in scan(z):
            match = re.fullmatch(r"block/theme(\d+)/(block_bg|blackMask|block_\d+)\.png", name)
            ensure(match, name)
            number, part = match.groups()
            if part in ("block_bg", "blackMask"):
                ensure(part not in aux or aux[part] == data, "Multiple different backgrounds")
                aux[part] = data
            else:
                key = int(part.split("_")[1])
                tiles = themes[int(number)]
                ensure(key not in tiles, name)
                tiles[key] = data
    ensure(labels.keys() == themes.keys(), "Unexpected theme numbers. Update tools/tiles.txt")
    ensure(set(aux) == {"block_bg", "blackMask"}, "Missing tile backing or mask")
    for key, data in aux.items():
        yield key + ".png", data
    lines = []
    for page, number in enumerate(sorted(themes)):
        ensure(set(themes[number]) == set(range(1, 17)), "Incomplete theme " + str(number))
        lines.append("\t".join([str(number)] + labels[number]))
        for i in range(16):
            yield "tiles/%d.png" % (page * 16 + i), themes[number][i + 1]
    yield "themes.tsv", ("\n".join(lines) + "\n").encode()
    hashes = [sha256(data).hexdigest() for tiles in themes.values() for data in tiles.values()]
    yield "tile-digests.txt", ("\n".join(sorted(hashes)) + "\n").encode()


def index_skins(path):
    items = []
    with ZipFile(path) as z:
        for full_name, data in scan(z):
            m = re.fullmatch(r"skin/((?:The\d+[AB]?)|\d+)(.+)\.png", full_name)
            ensure(m, full_name)
            code, name = m.groups()
            special, number, variant = re.fullmatch(r"(The)?(\d+)([AB]?)", code).groups()
            ensure(not any(c in name for c in "\t\n\r"), full_name)
            # Several identifiers occur twice. Use the full original name to break ties.
            order = (bool(special), int(number), variant, name)
            items.append((order, code, name, data))
    ensure(len(items) >= 3, "Not enough skins")
    lines, seen = [], {}
    for index, (_, code, name, data) in enumerate(sorted(items)):
        digest = sha256(data).hexdigest()
        alias = seen.setdefault(digest, index)
        lines.append(f"{code}\t{name}\t{alias}\t{digest}")
        yield f"skins/{index}.png", data
    yield "skins.tsv", ("\n".join(lines) + "\n").encode()
    print(f"{len(lines)} skin records, {len(seen)} distinct skin images")


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="Directory containing block.zip and skin.zip")
    parser.add_argument("--verify-apk", type=Path, help="Compare the APK with the provided ZIPs instead of writing")
    parser.add_argument("--music", type=Path, help="MP3 path, defaults to beep_.mp3 in the input directory")
    args = parser.parse_args()
    music = (args.music or args.directory / "beep_.mp3").read_bytes()
    ensure(len(music) > 4 and (music.startswith(b"ID3") or
           music[0] == 255 and music[1] & 224 == 224), "Expected an MP3 soundtrack")
    expected = dict(index_blocks(args.directory / "block.zip"))
    expected.update(index_skins(args.directory / "skin.zip"))
    print(Counter(k.split("/")[0] for k in expected))
    if args.verify_apk:
        with ZipFile(args.verify_apk) as apk:
            prefix = "assets/art/"
            packaged = {f[len(prefix):] for f in apk.namelist() if f.startswith(prefix)}
            ensure(expected.keys() == packaged, "APK catalogue is incomplete or contains stale assets")
            for item, data in expected.items():
                ensure(apk.read(prefix + item) == data, "Content mismatch: " + item)
            tracks = [p for p in apk.namelist() if p.endswith(".mp3")]
            ensure(len(tracks) == 1 and apk.read(tracks[0]) == music, "Soundtrack mismatch")
            print("All PNG records, shared tile art, indexes and the MP3 match the input files.")
        return
    track = ROOT / "app/src/main/res/raw/meadow_music.mp3"
    track.parent.mkdir(parents=True, exist_ok=True)
    track.write_bytes(music)
    for key, data in expected.items():
        target = ART / key
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    icon = ROOT / "app/src/main/res/mipmap-nodpi/ic_launcher_art.png"
    icon.parent.mkdir(parents=True, exist_ok=True)
    icon.write_bytes(expected["skins/0.png"])
    stale = [f.name for f in ART.rglob("*") if f.is_file() and f.relative_to(ART).as_posix() not in expected]
    ensure(not stale, "Unindexed files in assets/art: " + str(stale[:3]))


if __name__ == "__main__":
    main()
