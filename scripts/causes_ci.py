# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La CAUSE d'un rouge de la CI, et le silence qui ne vaut que pour elle (`standards/07` §3).

La règle est celle du site (coprofirst-site, `scripts/signaler-echec-ci.py`, coprofirst-ios#841) ;
seule la lecture du test tombé est d'ici. Une cause nomme le job (et sa variante, pour une matrice),
puis chaque test en échec de ses rapports JUnit ; sans test en échec, chaque étape en échec.

Les étapes se lisent dans `ETAPES`, le contexte `steps` de GitHub que l'alerte reçoit : il ne contient
que celles qui ont un `id` (`scripts/verifier_ci.py` refuse une étape sans). Une étape précise sa cause
par ses sorties : `cause` nomme le contrôle tombé ; `panne`, un serveur distant illisible, est la même
cause où qu'elle frappe, sauf si l'étape a aussi trouvé un `ecart`. Le verdict de la concordance les pose.

Chaque signalement porte l'empreinte de ses causes, invisible. Le silence se compte depuis la date du
signalement qui les a dites, jamais depuis la dernière modification du ticket. Seul compte ce que le
robot a écrit : le dépôt est public, n'importe qui peut commenter.
"""

from __future__ import annotations

import hashlib
import json
import pathlib
from datetime import datetime, timedelta

import bilan_tests_interface as rapports

DOSSIERS = ("*/build/outputs/androidTest-results", "*/build/test-results")
# Au-delà, une seule cause : l'émulateur ou le serveur de test. Nommés un à un, des centaines de tests
# dépasseraient la taille d'un commentaire de GitHub, et l'alerte ne partirait pas.
TESTS_NOMMES = 20
ROBOT = ("github-actions", "app/github-actions")
PANNE = "panne d'un serveur distant"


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
    """Chaque étape en échec ou coupée, avec le contrôle qu'elle nomme ; `PANNE` pour un serveur distant."""
    tombees = []
    try:
        for nom, etape in json.loads(etapes).items():
            if etape["outcome"] in ("failure", "cancelled"):
                sorties = etape.get("outputs") or {}
                if sorties.get("panne") and not sorties.get("ecart"):
                    tombees.append(PANNE)
                    continue
                coupee = " (coupée)" if etape["outcome"] == "cancelled" else ""
                tombees.append(f"{nom}{coupee}" + (f" / {sorties['cause']}" if sorties.get("cause") else ""))
    except (ValueError, AttributeError, KeyError, TypeError) as e:
        raise CauseIllisible(f"étapes du job illisibles ({type(e).__name__})") from e
    if not tombees:
        raise CauseIllisible("aucune étape en échec parmi celles du job")
    return tombees


def causes(env: dict, racine: pathlib.Path) -> list[str]:
    if not env.get("GITHUB_JOB"):
        raise CauseIllisible("job inconnu")
    job = env["GITHUB_JOB"] + (f" ({env['VARIANTE']})" if env.get("VARIANTE") else "")
    tests = tests_en_echec(racine)
    if len(tests) > TESTS_NOMMES:
        return [f"{job} / plus de {TESTS_NOMMES} tests"]
    if tests:
        return [f"{job} / {t}" for t in tests]
    return sorted({e if e == PANNE else f"{job} / {e}" for e in etapes_tombees(env.get("ETAPES") or "")})


def marque(cause: str) -> str:
    """L'empreinte d'une cause : aucun texte de la cause ne peut la casser."""
    return f"<!-- alerte-ci {hashlib.sha256(cause.encode()).hexdigest()[:16]} -->"


def deja_dites(ticket: dict, causes: list[str], maintenant: datetime, delai: timedelta) -> list[str]:
    """Celles de ces causes que le robot a signalées sur ce ticket (corps et commentaires) depuis moins de `delai`."""
    recents = ""
    for ecrit in [ticket, *ticket.get("comments", [])]:
        le = datetime.fromisoformat(ecrit["createdAt"].replace("Z", "+00:00"))
        if (ecrit.get("author") or {}).get("login") in ROBOT and maintenant - le < delai:
            recents += ecrit.get("body") or ""
    return [c for c in causes if marque(c) in recents]
