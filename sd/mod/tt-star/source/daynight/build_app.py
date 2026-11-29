"""Build the Day/night update from the exact 0.3.0 TT app and owner-supplied P5180 API types."""
import argparse
from copy import copy
from hashlib import sha256
from pathlib import Path
import os
import subprocess
import tempfile
from zipfile import ZipFile

R3 = "3463ed4b873929ebb3a71660d56fcad25a2075b2d8919ba9f212ebb9d70a6e30"
ECJ = "f7686c4960cf70c2ebc5c500a73a8cfc04541b730c18f1c5c21329889b137f45"
OLD = {"AltScreenButtons", "CarPlayButtonActivator", "CarPlayKeyPanelListener", "CarPlayMenuAction"}
SOURCES = Path(__file__).resolve().parent / "src" / "local" / "tt"


def checked(path, digest):
    if sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Unexpected SHA-256 for {path.name}")


def old_shortcut(name):
    path = Path(name)
    return (path.parent.as_posix() == "local/tt" and path.suffix == ".class"
            and path.stem.split("$", 1)[0] in OLD)


def build(java, compiler, api, base, destination):
    checked(compiler, ECJ)
    checked(base, R3)
    if destination.resolve() == base.resolve():
        raise ValueError("Choose a separate destination for the updated application")
    with tempfile.TemporaryDirectory(dir=destination.parent) as directory:
        work = Path(directory)
        classes = work / "classes"
        classes.mkdir()
        sources = sorted(SOURCES.glob("*.java"))
        subprocess.run([java, "-jar", compiler, "-1.4", "-proc:none", "-g:none", "-nowarn",
                        "-encoding", "UTF-8", "-classpath", api, "-d", classes, *sources], check=True)
        candidate = work / "candidate.jar"
        with ZipFile(base) as before, ZipFile(candidate, "w") as after:
            after.comment = before.comment
            for entry in before.infolist():
                if not old_shortcut(entry.filename):
                    after.writestr(copy(entry), before.read(entry))
            for path in sorted(classes.rglob("*.class")):
                data = path.read_bytes()
                if data[:8] != bytes.fromhex("cafebabe0000002e"):
                    raise ValueError("Unexpected class format: " + str(path))
                entry = copy(before.getinfo("local/tt/AltScreenButtons.class"))
                entry.filename = path.relative_to(classes).as_posix()
                after.writestr(entry, data)
        with ZipFile(base) as before, ZipFile(candidate) as after:
            added = {p.relative_to(classes).as_posix() for p in classes.rglob("*.class")}
            kept = {n for n in before.namelist() if not old_shortcut(n)}
            if (after.testzip() or set(after.namelist()) != kept | added
                    or len(after.namelist()) != len(kept) + len(added)
                    or any(before.read(n) != after.read(n) for n in kept)):
                raise ValueError("Application archive verification failed")
        os.replace(candidate, destination)
    print(sha256(destination.read_bytes()).hexdigest(), destination)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--ecj", type=Path, required=True)
    parser.add_argument("--api", type=Path, required=True, help="Owner's P5180 HMI and phone API types JAR")
    parser.add_argument("--base", type=Path, required=True, help="Verified 0.3.0 star.jar")
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    build(args.java, args.ecj, args.api, args.base, args.destination)
