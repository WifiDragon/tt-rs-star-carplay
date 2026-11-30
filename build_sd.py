#!/usr/bin/env python3
"""Build the public 0.4.0 SD2 installer, or reproduce the original SD package with a baseline."""

import argparse
from copy import copy
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from zipfile import BadZipFile, ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parent
MODULE = "mod/tt-star"
PANEL = "local/tt/TtPanel.class"
BASE_SHA = "4e1446f14ba9a2fe751d76f07ebb1bf92806d12ba3510f9b6616de43623397e2"
BASE_SIZE = 271257
MANIFEST_SHA = "16f7c7e64fcbd8da2d5ac0c58ec7bcc896317c5e4d46ae133d18081f9787b275"
RELEASE_SHA = "14407fc6807e84daa6fc2307931febe10b8b24fafeb91907f9101b6f1df0602c"
RELEASE_NAME = "TT-RS-P5180-StarOnly-0.4.0-SD.zip"
PUBLIC_NAME = "TT-RS-P5180-StarOnly-0.4.0-SD2.zip"
PUBLIC_SHA = "b03bc7d4b4c8b97975e2b2d52a97ed93d3ad7c65fca4829e4851b54830514067"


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


def assemble_public():
    sd = ROOT / "sd"
    public = ROOT / "public-sd"
    manifest = (sd / "SHA256SUMS.txt").read_bytes()
    verify(manifest, MANIFEST_SHA, "original release manifest")
    files = {}
    for line in manifest.decode("utf-8").splitlines():
        expected, name = line.split("  ", 1)
        if name == "Custom/GreenMenu/tt-star.esd" or name.startswith(
            (MODULE + "/gem/", MODULE + "/source/")
        ):
            data = (sd / name).read_bytes()
            verify(data, expected, name)
            files[name] = data
    for name in ("apply.sh", "original.tail", "r3.tail", "star.tail"):
        files[MODULE + "/" + name] = (public / name).read_bytes()
    files["INSTALL.txt"] = (public / "INSTALL.txt").read_bytes()
    files["SHA256SUMS.txt"] = "".join(
        "{}  {}\n".format(sha256(data).hexdigest(), name)
        for name, data in sorted(files.items())
    ).encode("utf-8")
    # Stored entries make the public download reproducible across zlib versions.
    result = archive_bytes(files, ZIP_STORED)
    verify(result, PUBLIC_SHA, "complete public SD2 archive")
    return result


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

    result = archive_bytes(files, ZIP_DEFLATED)
    verify(result, RELEASE_SHA, "complete SD archive")
    return result


def archive_bytes(files, compression):
    output = BytesIO()
    with ZipFile(output, "w") as archive:
        for name, data in sorted(files.items()):
            entry = ZipInfo(name, (2026, 11, 29, 0, 0, 0))
            entry.create_system = 3
            entry.external_attr = (0o100755 if name.endswith(".sh") else 0o100644) << 16
            archive.writestr(entry, data, compress_type=compression,
                             compresslevel=9 if compression == ZIP_DEFLATED else None)
    return output.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path, nargs="?",
                        help="optional original tt-zoom.jar or backup ZIP for the legacy SD package")
    parser.add_argument("-o", "--output", type=Path, help="new output file")
    args = parser.parse_args()
    output = args.output or Path(RELEASE_NAME if args.baseline else PUBLIC_NAME)
    try:
        result = assemble(read_baseline(args.baseline)) if args.baseline else assemble_public()
        # Only create a new file after verifying the complete archive in memory.
        with output.open("xb") as handle:
            try:
                handle.write(result)
                handle.flush()
            except OSError:
                handle.close()
                output.unlink()
                raise
    except (OSError, ValueError, BadZipFile) as error:
        parser.exit(1, "Build failed: {}\n".format(error))
    print("{}  {}".format(sha256(result).hexdigest(), output))


if __name__ == "__main__":
    main()
