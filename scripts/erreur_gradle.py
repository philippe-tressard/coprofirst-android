# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'erreur que Gradle donne quand il tombe avant les tests, pour l'annotation de la CI (#751).

« Aucun rapport écrit » faisait soupçonner l'émulateur ; Gradle, lui, disait un 429 de Maven Central,
au milieu du journal. `jouer` lance la commande, recopie sa sortie telle quelle au journal et en retient
le bloc « What went wrong » ; `resumer` en garde la première ligne et la cause la plus profonde.
Le dépôt est public : ni adresse, ni suite de caractères qui pourrait être un jeton.

La lecture ne tient jamais le pas : un processus détaché (adb, le démon de Gradle) hérite de la sortie
et la garde ouverte. On attend la fin de la COMMANDE, puis `RESTE` secondes au plus celle du texte (#315).
Une `borne` la coupe, elle et tout ce qu'elle a lancé (#844) : Gradle laisse des JVM derrière lui, la commande
a donc sa propre session, et c'est le groupe qu'on arrête — aussi quand le lanceur est interrompu. Le code rendu est alors `COUPEE`, celui de `timeout`.
"""

from __future__ import annotations

import contextlib
import os
import re
import signal
import subprocess
import sys
import threading
from collections.abc import Iterator

DEBUT, FIN = "* What went wrong:", "* Try:"
RESTE = 5
COUPEE, GRACE = 124, 5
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


def couper(processus: subprocess.Popen) -> None:
    """Le groupe entier : SIGTERM, puis SIGKILL après `GRACE` — même si la commande a cédé, pas ses enfants."""
    for sig in (signal.SIGTERM, signal.SIGKILL):
        try:
            os.killpg(processus.pid, sig)
        except (ProcessLookupError, PermissionError):  # macOS rend EPERM sur un groupe de zombies
            pass
        try:
            processus.wait(GRACE)
        except subprocess.TimeoutExpired:
            pass


@contextlib.contextmanager
def arret_leve() -> Iterator[None]:
    """SIGTERM tue Python sans passer par aucun `except` : le temps d'attendre, il lève, comme Ctrl-C."""
    def lever(numero: int, _cadre: object) -> None:
        raise SystemExit(128 + numero)

    if threading.current_thread() is not threading.main_thread():  # seul le fil principal pose un signal
        yield
        return
    avant = signal.signal(signal.SIGTERM, lever)
    try:
        yield
    finally:
        signal.signal(signal.SIGTERM, avant)


def jouer(commande: list[str], borne: float | None = None) -> tuple[int, str | None]:
    """(code de la commande, erreur de Gradle résumée) ; la sortie va au journal, ligne à ligne.
    `borne` : en secondes, au-delà desquelles la commande est coupée (`COUPEE`)."""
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
                                 encoding="utf-8", errors="replace", start_new_session=True)
    lecteur = threading.Thread(target=lire, args=(processus.stdout,), daemon=True)
    lecteur.start()
    try:
        with arret_leve():
            code = processus.wait(borne)
    except subprocess.TimeoutExpired:
        couper(processus)
        code = COUPEE
    except BaseException:  # Ctrl-C ou SIGTERM : dans sa propre session, la commande survivrait au lanceur
        couper(processus)
        raise
    lecteur.join(RESTE)
    return code, resumer(list(bloc)) if code else None
