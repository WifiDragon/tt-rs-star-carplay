"""Run Day/night integration against the candidate app and extracted P5180 test types."""

import argparse
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile


FIXTURE = Path(__file__).resolve().with_name("DayNightIntegration.java")
NAV_STUBS = sorted((FIXTURE.parent / "navigation").glob("*.java"))
TEST_CLASS = "de.audi.tghu.fwhmi.DayNightIntegration"
TRACE_NAME = "p5180-key-inputs.tsv"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--app", type=Path, required=True, help="Candidate tt-zoom.jar")
    parser.add_argument("--types", type=Path, required=True, help="Extracted P5180 HMI, queue and companion types")
    parser.add_argument("--ecj", type=Path, required=True)
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with ZipFile(args.app) as app:
        if "local/tt/AltScreenButtons.class" not in app.namelist():
            parser.error("App lacks the installed AltScreen entry point")
    with ZipFile(args.types) as api:
        for name in ("de/audi/tghu/fwhmi/HMIEventQueue.class",
                     "de/audi/kbd/hmi/KeyInputListener.class",
                     "de/audi/tghu/navi/app/HKJokerHandler.class"):
            if name not in api.namelist():
                parser.error("Extracted P5180 types lack " + name)
        if any(n.startswith("local/tt/") for n in api.namelist()):
            parser.error("API fixture must not supply application classes")
    trace = FIXTURE.with_name(TRACE_NAME)
    if not trace.is_file():
        trace = FIXTURE.parents[3] / "tests" / TRACE_NAME
    if not trace.is_file():
        parser.error("Missing recorded P5180 button events: " + TRACE_NAME)
    candidate = os.pathsep.join(map(str, (args.app.resolve(), args.types.resolve())))
    with tempfile.TemporaryDirectory(prefix="tt-daynight-tests-") as dest:
        subprocess.run([args.java, "-jar", str(args.ecj), "-1.8", "-nowarn", "-proc:none",
                        "-encoding", "UTF-8", "-classpath", candidate, "-d", dest, str(FIXTURE),
                        *map(str, NAV_STUBS)],
                       check=True)
        subprocess.run([args.java, "-Xverify:all", "-classpath", dest + os.pathsep + candidate,
                        TEST_CLASS, str(trace)], check=True)


if __name__ == "__main__":
    main()
