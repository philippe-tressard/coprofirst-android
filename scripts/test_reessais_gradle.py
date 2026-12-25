#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Un téléchargement refusé un instant (429, 5xx, coupure) se réessaie une minute, pour de vrai (#708).

Gradle a DEUX jeux de réglages, internes et sans avertissement quand ils ne servent à rien :
`org.gradle.internal.network.retry.*` ne vaut que pour une PUBLICATION, et c'est lui que
`gradle.properties` a porté de #232 à #708 — un 429 faisait tomber le job en trois essais. Celui des
téléchargements est `org.gradle.internal.repository.*`. Ce juge tient les bons noms, une attente d'au
moins une minute, et confronte chaque nom à la distribution du wrapper : une montée de Gradle qui les
renommerait se voit. Distribution absente (le job « Dépôt » de la CI) : la confrontation est INCONNUE,
et dite ; le poste, qui commite, l'a toujours.
"""

from __future__ import annotations

import pathlib
import re
import sys
import zipfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
from juges_communs import conduire  # noqa: E402

ESSAIS = "org.gradle.internal.repository.max.tentatives"
ATTENTE = "org.gradle.internal.repository.initial.backoff"
MINIMUM_MS = 60_000
INTERNE = re.compile(r"^systemProp\.(org\.gradle\.internal\.[\w.]+)=(\S+)$", re.M)


def juger_reglages(texte: str) -> list[str]:
    """Les refus des réglages internes de `gradle.properties`."""
    reglages = dict(INTERNE.findall(texte))
    erreurs = [f"gradle.properties : « {n} » ne règle pas un téléchargement" for n in reglages if n not in (ESSAIS, ATTENTE)]
    try:
        essais, attente = int(reglages[ESSAIS]), int(reglages[ATTENTE])
    except (KeyError, ValueError):
        return erreurs + [f"gradle.properties : {ESSAIS} et {ATTENTE} (systemProp.) manquent ou ne sont pas des nombres"]
    # L'attente double à chaque essai, et le dernier n'attend plus.
    total = attente * (2 ** (essais - 1) - 1)
    return erreurs + ([f"gradle.properties : {total} ms de réessais en tout, il en faut {MINIMUM_MS}"] if total < MINIMUM_MS else [])


def absents(distribution: pathlib.Path) -> list[str]:
    """Les réglages que cette distribution de Gradle ne lit nulle part."""
    restants = {ESSAIS.encode(), ATTENTE.encode()}
    for archive in sorted((distribution / "lib").rglob("gradle-dependency-management-*.jar")):
        with zipfile.ZipFile(archive) as z:
            for classe in z.namelist():
                contenu = z.read(classe) if classe.endswith(".class") else b""
                restants -= {n for n in restants if n in contenu}
    return sorted(n.decode() for n in restants)


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    erreurs = juger_reglages((racine / "gradle.properties").read_text(encoding="utf-8"))
    wrapper = (racine / "gradle/wrapper/gradle-wrapper.properties").read_text(encoding="utf-8")
    version = re.search(r"/(gradle-[\d.]+)-\w+\.zip", wrapper)
    if not version:
        return 2, ["❓ INCONNU : version de Gradle illisible dans gradle-wrapper.properties"]
    distributions = list(pathlib.Path.home().glob(f".gradle/wrapper/dists/{version[1]}-*/*/{version[1]}"))
    if distributions:
        erreurs += [f"{version[1]} ne lit plus « {n} » : retrouver le réglage des réessais" for n in absents(distributions[0])]
    else:
        print(f"❓ INCONNU : {version[1]} absent d'ici, les noms des réessais ne lui sont pas confrontés")
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    bons = f"systemProp.{ESSAIS}=6\nsystemProp.{ATTENTE}=2000\n"
    assert juger_reglages(bons) == [], "le cas propre est refusé"
    publication = "systemProp.org.gradle.internal.network.retry.max.attempts=6\n"
    assert len(juger_reglages(bons + publication)) == 1, "le réglage des publications n'est pas refusé"
    assert len(juger_reglages(publication)) == 2, "les réglages d'avant #708 passent"
    assert len(juger_reglages(bons.replace("=6", "=3"))) == 1, "une attente trop courte passe"


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ réessais de Gradle : un téléchargement refusé se réessaie une minute"))
