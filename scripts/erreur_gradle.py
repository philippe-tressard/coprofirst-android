# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'erreur que Gradle donne quand il tombe avant les tests, pour l'annotation de la CI (#751).

« Aucun rapport écrit » faisait soupçonner l'émulateur ; Gradle, lui, disait un 429 de Maven Central,
au milieu du journal. `jouer` lance la commande, recopie sa sortie telle quelle au journal et en retient
le bloc « What went wrong » ; `resumer` en garde la première ligne et la cause la plus profonde.
Le dépôt est public : ni adresse, ni suite de caractères qui pourrait être un jeton.

La lecture ne tient jamais le pas : un processus détaché (adb, le démon de Gradle) hérite de la sortie
et la garde ouverte. On attend la fin de la COMMANDE, puis `RESTE` secondes au plus celle du texte (#315).
"""

from __future__ import annotations

import re
import subprocess
import sys
import threading

DEBUT, FIN = "* What went wrong:", "* Try:"
RESTE = 5
LIGNES_GARDEES = 200
LONGUEUR = 160
ADRESSE = re.compile(r"\b[a-z][a-z0-9+.-]*://[^\s'\"]+|\b(?:[\w-]+\.)+(?:com|org|net|dev|fr)(?::\d+)?(?![\w.-])|\b\d{1,3}(?:\.\d{1,3}){3}\b", re.I)
JETON = re.compile(r"\b(?:gh[a-z]_|github_pat_)\w+|\b[\w+/=-]{32,}|(?i:\b(?:bearer|token|password|secret)\b\s*[:= ]\s*)\S+")


def nettoyer(ligne: str) -> str:
    """La ligne sans adresse ni jeton, bornée, sûre dans une commande `::error::`."""
    ligne = JETON.sub("(masqué)", ADRESSE.sub("(adresse)", ligne.strip().lstrip("> ").strip()))
    ligne = "".join(c for c in ligne if c.isprintable())
    return (ligne[:LONGUEUR] + "…" if len(ligne) > LONGUEUR else ligne).replace("%", "%25")


def resumer(lignes: list[str]) -> str | None:
    """« première ligne — cause la plus profonde » du bloc d'erreur ; sans bloc : None."""
    bloc = [li.rstrip() for li in lignes if li.strip()]
    if not bloc:
        return None
    # Gradle décale chaque cause sous la précédente : la plus à droite est la dernière cause.
    causes = [li for li in bloc[1:] if li.lstrip().startswith(">")]
    profonde = max(causes, key=lambda li: len(li) - len(li.lstrip())) if causes else ""
    return " — ".join(filter(None, (nettoyer(bloc[0]), nettoyer(profonde))))


def jouer(commande: list[str]) -> tuple[int, str | None]:
    """(code de la commande, erreur de Gradle résumée) ; la sortie va au journal, ligne à ligne."""
    bloc: list[str] = []
    dedans = False

    def lire(flux) -> None:
        nonlocal dedans
        for ligne in flux:
            sys.stdout.write(ligne)
            sys.stdout.flush()
            if ligne.startswith((DEBUT, FIN)):
                dedans = ligne.startswith(DEBUT) and not bloc  # le premier échec seul
            elif dedans and len(bloc) < LIGNES_GARDEES:
                bloc.append(ligne)

    processus = subprocess.Popen(commande, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                 encoding="utf-8", errors="replace")
    lecteur = threading.Thread(target=lire, args=(processus.stdout,), daemon=True)
    lecteur.start()
    code = processus.wait()
    lecteur.join(RESTE)
    return code, resumer(list(bloc)) if code else None
