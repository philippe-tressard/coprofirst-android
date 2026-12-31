#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le bilan des tests d'interface, en Markdown (résumé du job CI, #65) : les rapports JUnit
de `connectedDebugAndroidTest` lus, chaque test en échec nommé avec la première ligne de son
message ; puis les tests les plus lents, avec le délai commun d'attente en regard (#119) —
la mesure qui dira si ce délai est trop court sur l'émulateur de la CI. Aucun rapport lu :
« INCONNU », jamais « aucun échec ».

Le délai commun se lit dans le geste des tests (`DELAI_GESTE_MS`, commun/Gestes.kt) : il
n'est pas recopié ici.

`juger` est le JUGE des rapports (#477), joué par `arreter_emulateur.py` après chaque
`connected…AndroidTest` de la CI : le code de Gradle ne fait pas foi. Sur la PR #476,
l'instrumentation tombait avant le premier test (« Instrumentation run failed due to Process
crashed ») et Gradle rendait 0, `test-result-exit-code.txt` aussi ; les jobs étaient verts.
Le rapport, lui, le disait. Le juge refuse (1) un rapport sans test joué, un `testRunFailed`
(même après des tests joués) et tout test en échec ; il rend INCONNU (2) sans rapport frais
(dossier absent, aucun XML écrit depuis le début de la commande) ou sur un XML illisible.

Usage : bilan_tests_interface.py <dossier des rapports>
"""

from __future__ import annotations

import pathlib
import sys
import re
import xml.etree.ElementTree as ET

GESTES = pathlib.Path(__file__).resolve().parent.parent / "tests-interface-communs/fr/coprofirst/app/commun/Gestes.kt"
LES_PLUS_LENTS = 5


def delai_commun_ms(gestes: pathlib.Path = GESTES) -> int | None:
    """`DELAI_GESTE_MS` tel que le geste l'écrit ; illisible : None (dit INCONNU)."""
    try:
        trouve = re.search(r"const val DELAI_GESTE_MS\s*=\s*([\d_]+)L", gestes.read_text(encoding="utf-8"))
    except OSError:
        return None
    return int(trouve.group(1).replace("_", "")) if trouve else None


# Le cas que l'exécuteur Android écrit quand l'instrumentation tombe (« Process crashed »).
RUN_TOMBE = "testRunFailed"
# Où `rejeu_instable.py` range les rapports du premier passage avant d'y rejouer un test (#755), à côté
# du dossier des rapports : ni le juge ni la cause d'un rouge ne les relisent.
PREMIER_PASSAGE = "androidTest-premier-passage"
OK, REFUS, INCONNU = 0, 1, 2


def rapports(dossier: pathlib.Path, depuis: float | None = None) -> tuple[dict[pathlib.Path, ET.Element], list[pathlib.Path]]:
    """(lus, illisibles) : les rapports JUnit du dossier, écrits depuis `depuis` (horodatage) s'il
    est donné — un rapport plus ancien est celui d'une autre exécution."""
    lus, illisibles = {}, []
    for rapport in sorted(dossier.rglob("*.xml")) if dossier.is_dir() else []:
        if depuis is not None and rapport.stat().st_mtime < depuis:
            continue
        try:
            lus[rapport] = ET.parse(rapport).getroot()
        except ET.ParseError:
            illisibles.append(rapport)
    return lus, illisibles


def en_echec(cas: ET.Element) -> ET.Element | None:
    return cas.find("failure") if cas.find("failure") is not None else cas.find("error")


def juger(dossier: pathlib.Path, depuis: float | None = None) -> tuple[int, list[str]]:
    """(OK | REFUS | INCONNU, motifs). Chaque rapport (un par appareil) doit avoir joué au moins
    un test, sans échec ni instrumentation tombée."""
    lus, illisibles = rapports(dossier, depuis)
    motifs = [f"{r} : XML illisible" for r in illisibles]
    if not lus:
        return INCONNU, motifs + [f"{dossier} : aucun rapport écrit par cette exécution"]
    refus, total = [], 0
    for rapport, racine in lus.items():
        cas = list(racine.iter("testcase"))
        tombe = [c for c in cas if c.get("name") == RUN_TOMBE]
        joues = [c for c in cas if c.get("name") != RUN_TOMBE and c.find("skipped") is None]
        echecs = [c for c in joues if en_echec(c) is not None]
        total += len(joues)
        if tombe:
            defaut = en_echec(tombe[0])
            message = ((defaut if defaut is not None else tombe[0]).text or "").strip()
            refus.append(f"{rapport.name} : instrumentation tombée — {message[:300] or RUN_TOMBE}")
        if not joues:
            refus.append(f"{rapport.name} : aucun test joué")
        refus += [f"{rapport.name} : {c.get('classname')}.{c.get('name')} en échec" for c in echecs]
    if refus:
        return REFUS, refus + motifs
    if motifs:
        return INCONNU, motifs
    return OK, [f"{total} test(s) joué(s), {len(lus)} rapport(s)"]


def bilan(dossier: pathlib.Path, delai_ms: int | None = None) -> str:
    lus, _ = rapports(dossier)
    avant, _ = rapports(dossier.parent / PREMIER_PASSAGE)
    echecs, durees = [], {}
    rejoues = {f"{c.get('classname')}.{c.get('name')}" for r in lus.values() for c in r.iter("testcase")
               if en_echec(c) is None} if avant else set()
    for racine in [*avant.values(), *lus.values()]:
        for cas in racine.iter("testcase"):
            nom = f"{cas.get('classname')}.{cas.get('name')}"
            try:
                durees[nom] = max(durees.get(nom, 0.0), float(cas.get("time") or 0))
            except ValueError:
                pass
            defaut = en_echec(cas)
            if defaut is not None:
                message = (defaut.get("message") or defaut.text or "").strip().splitlines()
                suite = " — **passé, rejoué seul**" if nom in rejoues else ""
                echecs.append(f"- `{nom}` — {message[0][:600] if message else '(sans message)'}{suite}")
    lignes = ["### Tests d'interface en échec"]
    if not lus:
        lignes.append("❓ INCONNU : aucun rapport lu (le job a échoué avant les tests, ou la suite a été coupée ?)")
        return "\n".join(lignes) + "\n"
    if not echecs:
        lignes.append("Aucun test en échec dans les rapports.")
    else:
        lignes += sorted(set(echecs))
    delai = f"{delai_ms / 1000:g} s" if delai_ms else "❓ INCONNU"
    lignes += ["", f"### Les {LES_PLUS_LENTS} tests les plus lents (délai commun d'attente : {delai})", "",
               "| Test | Durée |", "|---|---|"]
    for nom, duree in sorted(durees.items(), key=lambda d: -d[1])[:LES_PLUS_LENTS]:
        lignes.append(f"| `{nom}` | {duree:.1f} s |")
    return "\n".join(lignes) + "\n"


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__.strip().splitlines()[-1], file=sys.stderr)
        sys.exit(2)
    sys.stdout.write(bilan(pathlib.Path(sys.argv[1]), delai_commun_ms()))
