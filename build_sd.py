#!/usr/bin/env python3
"""Build the 0.4.0 SD installer from a locally owned P5180 AltScreen baseline."""

import argparse
from copy import copy
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from zipfile import BadZipFile, ZIP_DEFLATED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parent
MODULE = "mod/tt-star"
PANEL = "local/tt/TtPanel.class"
BASE_SHA = "4e1446f14ba9a2fe751d76f07ebb1bf92806d12ba3510f9b6616de43623397e2"
BASE_SIZE = 271257
MANIFEST_SHA = "16f7c7e64fcbd8da2d5ac0c58ec7bcc896317c5e4d46ae133d18081f9787b275"
RELEASE_SHA = "14407fc6807e84daa6fc2307931febe10b8b24fafeb91907f9101b6f1df0602c"
RELEASE_NAME = "TT-RS-P5180-StarOnly-0.4.0-SD.zip"


def verify(data, expected, name):
    if sha256(data).hexdigest() != expected:
        raise ValueError("SHA-256 mismatch for " + name)


def read_baseline(path):
    if path.suffix.lower() == ".zip":
        with ZipFile(path) as archive:
            candidates = [item for item in archive.infolist()
                          if item.filename.split("/")[-1] == "tt-zoom.jar"
                          and item.file_size == BASE_SIZE]
            for item in candidates:
                data = archive.read(item)
                if sha256(data).hexdigest() == BASE_SHA:
                    return data
        raise ValueError("The ZIP does not contain the verified tt-zoom.jar. "
                         "Use mod/tt/build/tt-zoom.jar from your completed "
                         "AltScreen build or SD backup.")
    if path.stat().st_size != BASE_SIZE:
        raise ValueError("Unexpected tt-zoom.jar size. Supply the original P5180 AltScreen build.")
    data = path.read_bytes()
    verify(data, BASE_SHA, "original tt-zoom.jar")
    return data


def build_variant(original, variant):
    changes = ROOT / "changes"
    panel_data = (changes / "common" / "TtPanel.class").read_bytes()
    output = BytesIO()
    with ZipFile(BytesIO(original)) as base, ZipFile(output, "w") as target:
        target.comment = base.comment
        for item in base.infolist():
            data = panel_data if item.filename == PANEL else base.read(item)
            target.writestr(copy(item), data)
        for path in sorted((changes / variant).glob("*.class")):
            item = copy(base.getinfo(PANEL))
            item.filename = "local/tt/" + path.name
            target.writestr(item, path.read_bytes())
    return output.getvalue()


def assemble(original):
    sd = ROOT / "sd"
    manifest = (sd / "SHA256SUMS.txt").read_bytes()
    verify(manifest, MANIFEST_SHA, "SD release manifest")
    files = {
        "SHA256SUMS.txt": manifest,
        MODULE + "/original.jar": original,
        MODULE + "/r3.jar": build_variant(original, "r3"),
        MODULE + "/star.jar": build_variant(original, "star"),
    }
    for line in manifest.decode("utf-8").splitlines():
        expected, name = line.split("  ", 1)
        if name not in files:
            files[name] = (sd / name).read_bytes()
        verify(files[name], expected, name)

    output = BytesIO()
    with ZipFile(output, "w") as archive:
        for name, data in sorted(files.items()):
            entry = ZipInfo(name, (2026, 11, 29, 0, 0, 0))
            entry.create_system = 3
            entry.external_attr = (0o100755 if name.endswith(".sh") else 0o100644) << 16
            archive.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)
    result = output.getvalue()
    verify(result, RELEASE_SHA, "complete SD archive")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path, help="original tt-zoom.jar or backup ZIP containing it")
    parser.add_argument("-o", "--output", type=Path, default=Path(RELEASE_NAME),
                        help="new output file (default: %(default)s)")
    args = parser.parse_args()
    try:
        result = assemble(read_baseline(args.baseline))
        # Only create a new file after verifying the complete archive in memory.
        with args.output.open("xb") as handle:
            try:
                handle.write(result)
                handle.flush()
            except OSError:
                handle.close()
                args.output.unlink()
                raise
    except (OSError, ValueError, BadZipFile) as error:
        parser.exit(1, "Build failed: {}\n".format(error))
    print("{}  {}".format(RELEASE_SHA, args.output))


if __name__ == "__main__":
    main()
