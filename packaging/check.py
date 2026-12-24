#!/usr/bin/env python3
"""Tries a finished desktop package: what is in it, and that it starts, opens a collection and ends.

    packaging/check.py --program <what starts it> --app <its folder> --version 0.1.0 [--icon <file in the package>]

It uses a data folder that it makes and throws away. On Linux it needs a display, such as xvfb-run gives.
"""

import argparse
import os
import pathlib
import shutil
import sqlite3
import struct
import subprocess
import sys
import tempfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
NOTICES = ROOT / "shared/ui/src/commonMain/composeResources/files/notices"
SECONDS = 180
# Without a graphics card, as here, Skia draws with the processor instead, and says so with an exception's name.
NO_CARD = ("[SKIKO] warn: Fallback to next API\n", "org.jetbrains.skiko.RenderException: Cannot create Linux GL context\n")
WRONG = ("exception", "pure virtual", "terminate called", "fatal error", "sigsegv", "sigabrt")


def need(true, what):
    if not true:
        sys.exit(f"WRONG, this does not hold: {what}")
    print(f"ok: {what}", flush=True)


def pictures(ico):
    """The pictures in a Windows icon, which are in the program one by one."""
    count = struct.unpack_from("<H", ico, 4)[0]
    for place in range(6, 6 + 16 * count, 16):
        size, start = struct.unpack_from("<II", ico, place + 8)
        yield ico[start : start + size]


def contents(app, program, version, icon):
    settings = next(app.rglob("Flashdance.cfg"), None)
    need(settings, "there are settings for the launcher")
    # Windows has its own strokes between folders.
    lines = [line.replace("\\", "/") for line in settings.read_text().splitlines()]
    need(f"java-options=-Dflashdance.version={version}" in lines, f"the version is {version}")
    jars = settings.parent
    jlayer = [jar.name for jar in jars.glob("jlayer-*.jar")]
    need(len(jlayer) == 1 and f"app.classpath=$APPDIR/{jlayer[0]}" in lines, "JLayer is a jar of its own, and used")
    with zipfile.ZipFile(jars / jlayer[0]) as jar:
        need("javazoom/jl/decoder/Decoder.class" in jar.namelist(), "JLayer's classes are in it")
    found = {}
    for path in jars.glob("*.jar"):
        with zipfile.ZipFile(path) as jar:
            for name in jar.namelist():
                if "/files/notices/" in name and not name.endswith("/"):
                    found[name.rsplit("/", 1)[1]] = jar.read(name)
                if "javazoom/" in name and path.name != jlayer[0]:
                    sys.exit(f"WRONG: JLayer is in {path.name} too")
    wanted = {path.name: path.read_bytes() for path in NOTICES.iterdir()}
    need(found.keys() == wanted.keys(), f"all {len(wanted)} files of the licences are there")
    same = all(found[name].splitlines() == text.splitlines() for name, text in wanted.items())
    need(same, "and are those of the source")
    need(any(path.is_file() for path in app.rglob("legal/java.base/*")), "Java's own licences are there")
    icons = ROOT / "apps/desktop/icons"
    if sys.platform == "win32":
        whole = program.read_bytes()
        wanted = list(pictures((icons / "flashdance.ico").read_bytes()))
        need(wanted and all(picture in whole for picture in wanted), "the program has Flashdance's icon")
    elif sys.platform == "darwin":
        packed = next((app / "Contents/Resources").glob("*.icns"), None)
        need(packed and packed.read_bytes() == (icons / "flashdance.icns").read_bytes(), "the app has Flashdance's icon")
    else:
        wanted = (ROOT / "packaging/linux/icons/128.png").read_bytes()
        need(icon and icon.read_bytes() == wanted, "the icon is Flashdance's")


def start(program, home, version, round_):
    """Starts it once. Returns the collection's own number."""
    report = home / f"report-{round_}"
    options = f"-Duser.home={home} -Dflashdance.check={report}"
    environment = dict(
        os.environ,
        JAVA_TOOL_OPTIONS=options,
        XDG_DATA_HOME=str(home / "data"),
        APPDATA=str(home / "data"),
    )
    if sys.platform != "win32":
        environment["HOME"] = str(home)
    said = home / f"said-{round_}"
    with said.open("wb") as out:
        code = subprocess.run(
            [program], cwd=home, env=environment, stdout=out, stderr=out, stdin=subprocess.DEVNULL, timeout=SECONDS
        ).returncode
    text = said.read_text(errors="replace")
    print(text, flush=True)
    text = text.replace("".join(NO_CARD), "")
    need(report.exists(), "it says how it went")
    print(report.read_text())
    told = dict(line.split("=", 1) for line in report.read_text().splitlines())
    need(code == 0, f"it ends well, with {code}")
    need(not any(word in text.lower() for word in WRONG), "nothing broke on the way")
    need(told["version"] == version, "it knows its version")
    need(told["window"].startswith("true "), "its window shows")
    need(told["jlayer"].startswith("jlayer-"), "it takes JLayer from its jar")
    need(len(told["collection"]) > 8 and " " not in told["collection"], "it opens a collection")
    return told["collection"]


def collection(home):
    files = list(home.rglob("flashdance.db"))
    need(len(files) == 1, "there is one collection, in the folder for this check")
    database = sqlite3.connect(files[0])
    need(database.execute("PRAGMA integrity_check").fetchone() == ("ok",), "SQLite finds it whole")
    tables = database.execute("SELECT count(*) FROM sqlite_master WHERE type = 'table'").fetchone()[0]
    need(tables > 5, f"it has {tables} tables")
    database.close()
    return files[0].parent


def main():
    options = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    options.add_argument("--program", type=pathlib.Path, required=True)
    options.add_argument("--app", type=pathlib.Path, required=True)
    options.add_argument("--version", required=True)
    options.add_argument("--icon", type=pathlib.Path)
    given = options.parse_args()
    program = given.program.absolute()
    contents(given.app.resolve(), program, given.version, given.icon)
    home = pathlib.Path(tempfile.mkdtemp(prefix="fd-")).resolve()
    try:
        first = start(program, home, given.version, 1)
        data = collection(home)
        need(start(program, home, given.version, 2) == first, "a second start opens the same collection")
        collection(home)
        backups = list((data / "backups").glob("*.db.zst"))
        need(backups and all(path.stat().st_size > 0 for path in backups), "it has made a backup")
    finally:
        shutil.rmtree(home, ignore_errors=True)
    print("The package is good.")


main()
