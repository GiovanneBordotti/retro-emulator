#!/usr/bin/env python3
"""
Baixa automaticamente as capas oficiais (Named_Boxarts) do repositorio
libretro-thumbnails para todos os jogos da lista do Retro Emulator (Meoflix FLIXTER).
"""

import concurrent.futures
import json
import os
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
COVERS_ROOT = REPO_ROOT / "ROMs" / "covers"

# (folder, cover_basename, preferred_libretro_repos, search_patterns_in_priority_order)
GAMES = [
    # Capcom / CPS (12)
    ("cps", "dino", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Cadillacs and Dinosaurs \(World 930201\)\.png$",
        r"^Cadillacs and Dinosaurs.*\.png$",
    ]),
    ("cps", "sf2", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Street Fighter II - The World Warrior \(World 910522\)\.png$",
        r"^Street Fighter II.*World Warrior.*\.png$",
    ]),
    ("cps", "ssf2t", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Super Street Fighter II Turbo \(World 940223\)\.png$",
        r"^Super Street Fighter II Turbo.*\.png$",
    ]),
    ("cps", "sfa", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Street Fighter Alpha - Warriors' Dreams \(Euro 950727\)\.png$",
        r"^Street Fighter Alpha - Warriors.*Dreams.*\.png$",
        r"^Street Fighter Alpha \(.*\.png$",
    ]),
    ("cps", "sfa2", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Street Fighter Alpha 2 \(Euro 960229\)\.png$",
        r"^Street Fighter Alpha 2 \(USA.*\.png$",
        r"^Street Fighter Alpha 2.*\.png$",
    ]),
    ("cps", "sfa3", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Street Fighter Alpha 3 \(Euro 980904\)\.png$",
        r"^Street Fighter Alpha 3 \(USA.*\.png$",
        r"^Street Fighter Alpha 3.*\.png$",
    ]),
    ("cps", "mvsc", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Marvel Vs\. Capcom - Clash of Super Heroes \(Euro 980123\)\.png$",
        r"^Marvel Vs\.? Capcom.*\.png$",
    ]),
    ("cps", "ffight", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Final Fight \(World.*\)\.png$",
        r"^Final Fight \(USA.*\)\.png$",
        r"^Final Fight\.png$",
    ]),
    ("cps", "punisher", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^The Punisher \(World 930422\)\.png$",
        r"^The Punisher \(USA.*\)\.png$",
        r"^Punisher, The.*\.png$",
        r"^The Punisher.*\.png$",
    ]),
    ("cps", "captcomm", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Captain Commando \(World 911202\)\.png$",
        r"^Captain Commando \(World.*\)\.png$",
        r"^Captain Commando.*\.png$",
    ]),
    ("cps", "ddsom", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Dungeons & Dragons - Shadow over Mystara \(Euro 960619\)\.png$",
        r"^Dungeons.*Dragons.*Shadow over Mystara.*\.png$",
    ]),
    ("cps", "sfiii3", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Street Fighter III 3rd Strike - Fight for the Future \(Euro 990608\)\.png$",
        r"^Street Fighter III 3rd Strike.*\.png$",
        r"^Street Fighter III.*3rd Strike.*\.png$",
    ]),

    # Neo Geo (9)
    ("neogeo", "mslug", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug - Super Vehicle-001\.png$",
        r"^Metal Slug - Super Vehicle-001.*\.png$",
    ]),
    ("neogeo", "mslug2", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug 2 - Super Vehicle-001_II \(NGM-2410\)\.png$",
        r"^Metal Slug 2 - Super Vehicle-001.*\.png$",
        r"^Metal Slug 2.*\.png$",
    ]),
    ("neogeo", "mslugx", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug X - Super Vehicle-001 \(NGM-2500\)\.png$",
        r"^Metal Slug X.*\.png$",
    ]),
    ("neogeo", "mslug3", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug 3 \(NGM-2560\)\.png$",
        r"^Metal Slug 3.*\.png$",
    ]),
    ("neogeo", "mslug4", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug 4 \(NGM-2630\)\.png$",
        r"^Metal Slug 4.*\.png$",
    ]),
    ("neogeo", "mslug5", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Metal Slug 5 \(NGM-2680\)\.png$",
        r"^Metal Slug 5.*\.png$",
    ]),
    ("neogeo", "kof98", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^The King of Fighters '98 - The Slugfest.*\.png$",
        r"^King of Fighters '98.*\.png$",
        r"^The King of Fighters '98.*\.png$",
    ]),
    ("neogeo", "kof2002", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^The King of Fighters 2002 \(NGM-2650\)\.png$",
        r"^The King of Fighters 2002.*\.png$",
        r"^King of Fighters 2002.*\.png$",
    ]),
    ("neogeo", "samsho2", ["FBNeo_-_Arcade_Games", "MAME"], [
        r"^Samurai Shodown II _ Shin Samurai Spirits.*\.png$",
        r"^Samurai Shodown II.*\.png$",
    ]),

    # Arcade / MAME (9)
    ("arcade", "mk", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Mortal Kombat \(rev 5\.0 T-Unit 03_19_93\)\.png$",
        r"^Mortal Kombat \(rev.*\)\.png$",
        r"^Mortal Kombat\.png$",
    ]),
    ("arcade", "mk2", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Mortal Kombat II \(rev L3\.1\)\.png$",
        r"^Mortal Kombat II \(rev.*\)\.png$",
        r"^Mortal Kombat II\.png$",
    ]),
    ("arcade", "mk3", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Mortal Kombat 3 \(rev 2\.1\)\.png$",
        r"^Mortal Kombat 3 \(rev.*\)\.png$",
        r"^Mortal Kombat 3\.png$",
    ]),
    ("arcade", "umk3", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Ultimate Mortal Kombat 3 \(rev 1\.2\)\.png$",
        r"^Ultimate Mortal Kombat 3.*\.png$",
    ]),
    ("arcade", "simpsons", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^The Simpsons \(4 Players World.*\)\.png$",
        r"^The Simpsons \(2 Players.*\)\.png$",
        r"^Simpsons, The.*\.png$",
        r"^The Simpsons.*\.png$",
    ]),
    ("arcade", "tmnt", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Teenage Mutant Ninja Turtles \(World 4 Players.*\)\.png$",
        r"^Teenage Mutant Ninja Turtles \(US 4 Players.*\)\.png$",
        r"^Teenage Mutant Ninja Turtles \(.*\.png$",
    ]),
    ("arcade", "pacman", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Pac-Man \(Midway\)\.png$",
        r"^Puck Man \(Japan.*\)\.png$",
        r"^Pac-Man.*\.png$",
    ]),
    ("arcade", "galaga", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Galaga \(Namco rev\. B\)\.png$",
        r"^Galaga \(Namco\)\.png$",
        r"^Galaga.*\.png$",
    ]),
    ("arcade", "dkong", ["MAME", "FBNeo_-_Arcade_Games"], [
        r"^Donkey Kong \(US set 1\)\.png$",
        r"^Donkey Kong \(US.*\)\.png$",
        r"^Donkey Kong\.png$",
    ]),

    # SNES (6)
    ("snes", "Super Mario World", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Super Mario World \(USA\)\.png$",
        r"^Super Mario World \(.*\.png$",
    ]),
    ("snes", "Donkey Kong Country", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Donkey Kong Country \(USA\)\.png$",
        r"^Donkey Kong Country \(USA.*\).*\.png$",
    ]),
    ("snes", "The Legend of Zelda - A Link to the Past", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Legend of Zelda, The - A Link to the Past \(USA\)\.png$",
        r".*Link to the Past \(USA\)\.png$",
    ]),
    ("snes", "Super Metroid", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Super Metroid \(Japan, USA\)\.png$",
        r"^Super Metroid \(USA\)\.png$",
        r"^Super Metroid \(.*\.png$",
    ]),
    ("snes", "Mortal Kombat II", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Mortal Kombat II \(USA\)\.png$",
        r"^Mortal Kombat II \(.*\.png$",
    ]),
    ("snes", "Ultimate Mortal Kombat 3", ["Nintendo_-_Super_Nintendo_Entertainment_System"], [
        r"^Ultimate Mortal Kombat 3 \(USA\)\.png$",
        r"^Ultimate Mortal Kombat 3 \(.*\.png$",
    ]),

    # Mega Drive (4)
    ("megadrive", "Sonic the Hedgehog", ["Sega_-_Mega_Drive_-_Genesis"], [
        r"^Sonic The Hedgehog \(USA, Europe\)\.png$",
        r"^Sonic the Hedgehog \(USA, Europe\)\.png$",
        r"^Sonic [Tt]he Hedgehog \(USA.*\)\.png$",
    ]),
    ("megadrive", "Sonic the Hedgehog 2", ["Sega_-_Mega_Drive_-_Genesis"], [
        r"^Sonic The Hedgehog 2 \(World\)\.png$",
        r"^Sonic [Tt]he Hedgehog 2 \(.*\.png$",
    ]),
    ("megadrive", "Streets of Rage 2", ["Sega_-_Mega_Drive_-_Genesis"], [
        r"^Streets of Rage 2 \(USA\)\.png$",
        r"^Streets of Rage 2 \(.*\.png$",
    ]),
    ("megadrive", "Golden Axe", ["Sega_-_Mega_Drive_-_Genesis"], [
        r"^Golden Axe \(World\)\.png$",
        r"^Golden Axe \(USA.*\)\.png$",
        r"^Golden Axe \(.*\.png$",
    ]),

    # NES (3)
    ("nes", "Super Mario Bros. 3", ["Nintendo_-_Nintendo_Entertainment_System"], [
        r"^Super Mario Bros\. 3 \(USA\)\.png$",
        r"^Super Mario Bros\. 3 \(.*\.png$",
    ]),
    ("nes", "Contra", ["Nintendo_-_Nintendo_Entertainment_System"], [
        r"^Contra \(USA\)\.png$",
        r"^Contra \(.*\.png$",
    ]),
    ("nes", "Mega Man 2", ["Nintendo_-_Nintendo_Entertainment_System"], [
        r"^Mega Man 2 \(USA\)\.png$",
        r"^Mega Man 2 \(.*\.png$",
    ]),

    # GBA (3)
    ("gba", "Metal Slug Advance", ["Nintendo_-_Game_Boy_Advance"], [
        r"^Metal Slug Advance \(USA\)\.png$",
        r"^Metal Slug Advance \(.*\.png$",
    ]),
    ("gba", "Metroid Fusion", ["Nintendo_-_Game_Boy_Advance"], [
        r"^Metroid Fusion \(USA\)\.png$",
        r"^Metroid Fusion \(.*\.png$",
    ]),
    ("gba", "Pokemon Emerald", ["Nintendo_-_Game_Boy_Advance"], [
        r"^Pokemon - Emerald Version \(USA, Europe\)\.png$",
        r"^Pokemon - Emerald Version.*\.png$",
    ]),

    # PS1 (7)
    ("ps1", "Mortal Kombat Trilogy", ["Sony_-_PlayStation"], [
        r"^Mortal Kombat Trilogy \(USA\)\.png$",
        r"^Mortal Kombat Trilogy \(USA.*\).*\.png$",
    ]),
    ("ps1", "Mortal Kombat 4", ["Sony_-_PlayStation"], [
        r"^Mortal Kombat 4 \(USA\)\.png$",
        r"^Mortal Kombat 4 \(USA.*\).*\.png$",
    ]),
    ("ps1", "Street Fighter EX2 Plus", ["Sony_-_PlayStation"], [
        r"^Street Fighter EX2 Plus \(USA\)\.png$",
        r"^Street Fighter EX2 Plus \(.*\.png$",
    ]),
    ("ps1", "Crash Bandicoot", ["Sony_-_PlayStation"], [
        r"^Crash Bandicoot \(USA\)\.png$",
        r"^Crash Bandicoot \(USA.*\).*\.png$",
    ]),
    ("ps1", "Tekken 3", ["Sony_-_PlayStation"], [
        r"^Tekken 3 \(USA\)\.png$",
        r"^Tekken 3 \(USA.*\).*\.png$",
    ]),
    ("ps1", "Crash Team Racing", ["Sony_-_PlayStation"], [
        r"^CTR - Crash Team Racing \(USA\)\.png$",
        r"^Crash Team Racing \(USA\)\.png$",
        r".*Crash Team Racing \(USA.*\)\.png$",
    ]),
    ("ps1", "Castlevania - Symphony of the Night", ["Sony_-_PlayStation"], [
        r"^Castlevania - Symphony of the Night \(USA\)\.png$",
        r"^Castlevania - Symphony of the Night \(USA.*\).*\.png$",
    ]),

    # Atari 2600 (6)
    ("atari2600", "Enduro", ["Atari_-_2600"], [
        r"^Enduro \(USA\)\.png$",
        r"^Enduro \(.*\.png$",
    ]),
    ("atari2600", "River Raid", ["Atari_-_2600"], [
        r"^River Raid \(USA\)\.png$",
        r"^River Raid \(.*\.png$",
    ]),
    ("atari2600", "Pitfall!", ["Atari_-_2600"], [
        r"^Pitfall! - Pitfall Harry's Jungle Adventure \(USA\)\.png$",
        r"^Pitfall!.*\.png$",
    ]),
    ("atari2600", "Keystone Kapers", ["Atari_-_2600"], [
        r"^Keystone Kapers \(USA\)\.png$",
        r"^Keystone Kapers.*\.png$",
    ]),
    ("atari2600", "Frostbite", ["Atari_-_2600"], [
        r"^Frostbite \(USA\)\.png$",
        r"^Frostbite.*\.png$",
    ]),
    ("atari2600", "H.E.R.O.", ["Atari_-_2600"], [
        r"^H\.E\.R\.O\. \(USA\)\.png$",
        r"^H\.E\.R\.O\..*\.png$",
    ]),
]


def fetch_json(url: str) -> dict:
    req = urllib.request.Request(url, headers={"User-Agent": "retro-emulator-cover-sync/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def get_boxart_index(repo_name: str) -> list[str]:
    """Fetch list of Named_Boxarts filenames via GitHub Git Trees API (1 call per repo)."""
    # First get the SHA of the Named_Boxarts tree at repo root (avoids truncated recursive tree!)
    root_tree = fetch_json(f"https://api.github.com/repos/libretro-thumbnails/{repo_name}/git/trees/master")
    box_sha = None
    title_sha = None
    for item in root_tree.get("tree", []):
        if item.get("path") == "Named_Boxarts":
            box_sha = item.get("sha")
        elif item.get("path") == "Named_Titles":
            title_sha = item.get("sha")

    results = []
    if box_sha:
        box_tree = fetch_json(f"https://api.github.com/repos/libretro-thumbnails/{repo_name}/git/trees/{box_sha}")
        results.extend(("Named_Boxarts", item["path"]) for item in box_tree.get("tree", []) if item.get("type") == "blob")
    if title_sha:
        title_tree = fetch_json(f"https://api.github.com/repos/libretro-thumbnails/{repo_name}/git/trees/{title_sha}")
        results.extend(("Named_Titles", item["path"]) for item in title_tree.get("tree", []) if item.get("type") == "blob")
    return results


def find_best_match(entries: list[tuple[str, str]], patterns: list[str]) -> tuple[str, str] | None:
    # Prefer Named_Boxarts over Named_Titles
    for kind in ("Named_Boxarts", "Named_Titles"):
        subset = [name for k, name in entries if k == kind]
        for pat in patterns:
            rx = re.compile(pat, re.IGNORECASE)
            matches = [n for n in subset if rx.match(n)]
            if matches:
                # Shortest exact match first (avoids Rev/Alt/Demo variants when clean one exists)
                matches.sort(key=len)
                return (kind, matches[0])
    return None


def download_one(task: tuple[str, str, str, str, str]) -> tuple[str, str, bool, str]:
    folder, basename, repo, kind, filename = task
    out_dir = COVERS_ROOT / folder
    out_dir.mkdir(parents=True, exist_ok=True)
    out_png = out_dir / f"{basename}.png"
    out_jpg = out_dir / f"{basename}.jpg"

    if out_jpg.exists() and out_jpg.stat().st_size > 2000:
        return (folder, basename, True, "already exists (jpg)")

    encoded = urllib.parse.quote(filename)
    url = f"https://raw.githubusercontent.com/libretro-thumbnails/{repo}/master/{kind}/{encoded}"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "retro-emulator-cover-sync/1.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = resp.read()
        out_png.write_bytes(data)
        return (folder, basename, True, f"{repo}/{kind}/{filename} ({len(data)//1024} KB)")
    except Exception as e:
        return (folder, basename, False, str(e))


def main():
    needed_repos = sorted({r for _, _, repos, _ in GAMES for r in repos})
    print(f"Indexando {len(needed_repos)} repositorios oficiais do libretro-thumbnails...", flush=True)

    indexes: dict[str, list[tuple[str, str]]] = {}
    for repo in needed_repos:
        indexes[repo] = get_boxart_index(repo)
        print(f"  {repo}: {len(indexes[repo])} arquivos indexados", flush=True)

    tasks = []
    missing = []
    for folder, basename, repos, patterns in GAMES:
        found = None
        for repo in repos:
            m = find_best_match(indexes[repo], patterns)
            if m:
                found = (repo, m[0], m[1])
                break
        if found:
            tasks.append((folder, basename, found[0], found[1], found[2]))
        else:
            missing.append((folder, basename))

    print(f"\nMatches encontrados: {len(tasks)}/{len(GAMES)}", flush=True)
    if missing:
        print("SEM MATCH:", missing, flush=True)

    ok_count = 0
    failed = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for folder, basename, ok, info in pool.map(download_one, tasks):
            status = "OK" if ok else "FAIL"
            print(f"  [{status}] {folder}/{basename} -> {info}", flush=True)
            if ok:
                ok_count += 1
            else:
                failed.append((folder, basename, info))

    print(f"\nConcluido: {ok_count}/{len(GAMES)} baixados.", flush=True)
    if missing or failed:
        sys.exit(1)


if __name__ == "__main__":
    main()
