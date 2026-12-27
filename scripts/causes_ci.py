# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La CAUSE d'un rouge de la CI, et le silence qui ne vaut que pour elle (`standards/07` §3).

Une cause nomme ce qui a échoué : le job (et sa variante, pour une matrice), puis chaque test en
échec de ses rapports JUnit ; sans test en échec, chaque étape en échec. Elle se lit dans `ETAPES`, le contexte
`steps` de GitHub que l'alerte reçoit : il ne contient que les étapes qui ont un `id`
(`scripts/verifier_ci.py` refuse une étape sans). Une étape peut préciser sa cause par une sortie
`cause` : le verdict de la concordance en juge quatre.

Chaque signalement porte ses causes dans une marque invisible. Le silence se compte depuis la date
du signalement qui les a dites, jamais depuis la dernière modification du ticket : un commentaire
écrit à la main la repoussait, et un rouge d'une autre cause se taisait 12 h (coprofirst-ios#841).
Seule une marque écrite par le robot compte : le dépôt est public, n'importe qui peut commenter.
"""

from __future__ import annotations

import json
import pathlib
import re
from datetime import datetime, timedelta

import bilan_tests_interface as rapports

DOSSIERS = ("*/build/outputs/androidTest-results", "*/build/test-results")
# Au-delà, c'est une panne d'ensemble (l'émulateur, le serveur de test) : une seule cause.
TESTS_NOMMES = 20
ROBOT = ("github-actions", "app/github-actions")
MARQUE = re.compile(r"<!-- signaler_ci causes : (\[.*?\]) -->", re.S)


class CauseIllisible(Exception):
    pass


def tests_en_echec(racine: pathlib.Path) -> list[str]:
    noms = set()
    for motif in DOSSIERS:
        for dossier in racine.glob(motif):
            lus, illisibles = rapports.rapports(dossier)
            if illisibles:
                raise CauseIllisible(f"rapport de tests illisible : {illisibles[0].name}")
            noms |= {f"{c.get('classname')}.{c.get('name')}" for r in lus.values() for c in r.iter("testcase")
                     if rapports.en_echec(c) is not None}
    return sorted(noms)


def etapes_tombees(etapes: str) -> list[str]:
    """Chaque étape en échec ou coupée, avec la précision qu'elle donne."""
    tombees = []
    try:
        for nom, etape in json.loads(etapes).items():
            if etape["outcome"] in ("failure", "cancelled"):
                precision = (etape.get("outputs") or {}).get("cause")
                coupee = " (coupée)" if etape["outcome"] == "cancelled" else ""
                tombees.append(f"étape {nom}{coupee}" + (f" : {precision}" if precision else ""))
    except (ValueError, AttributeError, KeyError, TypeError) as e:
        raise CauseIllisible(f"étapes du job illisibles ({type(e).__name__})") from e
    if not tombees:
        raise CauseIllisible("aucune étape en échec parmi celles du job")
    return tombees


def causes(env: dict, racine: pathlib.Path) -> list[str]:
    if not env.get("GITHUB_JOB"):
        raise CauseIllisible("job inconnu")
    job = f"job {env['GITHUB_JOB']}" + (f" ({env['VARIANTE']})" if env.get("VARIANTE") else "")
    tests = tests_en_echec(racine)
    if len(tests) > TESTS_NOMMES:
        return [f"{job}, plus de {TESTS_NOMMES} tests"]
    return [f"{job}, test {t}" for t in tests] or [f"{job}, {e}" for e in etapes_tombees(env.get("ETAPES", ""))]


def marque(dites: list[str]) -> str:
    """Le JSON échappe ses « > » : une cause ne peut pas refermer le commentaire HTML."""
    return "<!-- signaler_ci causes : " + json.dumps(dites, ensure_ascii=False).replace(">", "\\u003e") + " -->"


def marquees(texte: str) -> list[str]:
    try:
        return [c for m in MARQUE.findall(texte) for c in json.loads(m) if isinstance(c, str)]
    except ValueError:
        return []


def deja_dites(ticket: dict, maintenant: datetime, delai: timedelta) -> set[str]:
    """Les causes que le robot a signalées sur ce ticket (corps et commentaires) depuis moins de `delai`."""
    dites = set()
    for ecrit in [ticket, *ticket.get("comments", [])]:
        le = datetime.fromisoformat(ecrit["createdAt"].replace("Z", "+00:00"))
        if (ecrit.get("author") or {}).get("login") in ROBOT and maintenant - le < delai:
            dites |= set(marquees(ecrit.get("body") or ""))
    return dites
