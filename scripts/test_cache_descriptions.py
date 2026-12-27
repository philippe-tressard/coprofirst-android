#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les descriptions des dépendances (`.pom`, `.module`) ont leur cache, à part de celui de Gradle (#751).

Le nettoyage de fin de job de `setup-gradle` retire du cache ce que le journal d'accès de Gradle n'a pas
vu servir. Gradle n'y note pas les descriptions, que la vérification des empreintes (#369) relit pourtant :
un passage de `main` sur deux les redemandait à Maven Central, et un 429 faisait tomber le job (#708, #751).

Ce juge tient l'action commune : le pas existe ; il vient APRÈS `setup-gradle` (la fin de job se joue à
l'envers : il enregistre AVANT le nettoyage) ; il ne prend que les descriptions, jamais une bibliothèque ;
sa clé change avec les dépendances et jamais avec le commit, sinon une entrée naîtrait à chaque passage,
dans un quota de 10 Go déjà plein.
"""

from __future__ import annotations

import pathlib
import re
import sys

RACINE = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
from juges_communs import conduire  # noqa: E402

ACTION = ".github/actions/preparer-android/action.yml"
CHEMINS = {"~/.gradle/caches/modules-2/files-2.1/**/*.pom", "~/.gradle/caches/modules-2/files-2.1/**/*.module"}
#: Ce qui change quand une dépendance change : le catalogue, les empreintes, la distribution de Gradle.
SOURCES = {"gradle/libs.versions.toml", "gradle/verification-metadata.xml", "gradle/wrapper/gradle-wrapper.properties"}


def juger_texte(texte: str) -> list[str]:
    pas = re.split(r"^    - ", texte, flags=re.M)[1:]
    gradle = [i for i, p in enumerate(pas) if "uses: gradle/actions/setup-gradle@" in p]
    caches = [i for i, p in enumerate(pas) if re.search(r"uses: actions/cache@", p) and "modules-2" in p]
    if len(gradle) != 1 or len(caches) != 1:
        return [f"{ACTION} : un setup-gradle et un cache des descriptions attendus, vu {len(gradle)} et {len(caches)}"]
    bloc, erreurs = pas[caches[0]], []
    if caches[0] < gradle[0]:
        erreurs.append(f"{ACTION} : le cache des descriptions avant setup-gradle — il s'enregistrerait après le nettoyage")
    if re.search(r"^\s+if:", bloc, re.M):
        erreurs.append(f"{ACTION} : le cache des descriptions sous condition — un job resterait troué")
    chemins = re.search(r"^        path: \|\n((?:          .+\n)+)", bloc, re.M)
    if not chemins or set(chemins[1].split()) != CHEMINS:
        erreurs.append(f"{ACTION} : le cache des descriptions prend autre chose que {', '.join(sorted(CHEMINS))}")
    cle = re.search(r"^        key: (.+)$", bloc, re.M)
    fichiers = set(re.findall(r"'([^']+)'", " ".join(re.findall(r"hashFiles\(([^)]*)\)", cle[1])))) if cle else set()
    if not cle or fichiers != SOURCES or "github.job" not in cle[1]:
        erreurs.append(f"{ACTION} : la clé doit nommer le job et l'empreinte de {', '.join(sorted(SOURCES))}")
    elif re.search(r"github\.(?!job\b)", cle[1]):
        erreurs.append(f"{ACTION} : la clé change à chaque passage — une entrée neuve à chaque commit")
    return erreurs


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    absents = [s for s in sorted(SOURCES) if not (racine / s).is_file()]
    erreurs = [f"{s} absent : la clé du cache des descriptions l'ignorerait en silence" for s in absents]
    erreurs += juger_texte((racine / ACTION).read_text(encoding="utf-8"))
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    gradle = "    - uses: gradle/actions/setup-gradle@a\n"
    cache = ("    - name: Descriptions\n      uses: actions/cache@b\n      with:\n        path: |\n"
             + "".join(f"          {c}\n" for c in sorted(CHEMINS))
             + "        key: descriptions-${{ github.job }}-${{ hashFiles(" + ", ".join(f"'{s}'" for s in sorted(SOURCES)) + ") }}\n")
    entete = "runs:\n  steps:\n"
    assert juger_texte(entete + gradle + cache) == [], juger_texte(entete + gradle + cache)
    fautifs = {
        "cache absent": gradle,
        "avant setup-gradle": cache + gradle,
        "sous condition": gradle + cache.replace("      with:\n", "      if: github.ref == 'x'\n      with:\n"),
        "bibliothèques comprises": gradle + cache.replace("*.module", "*"),
        "clé au commit": gradle + cache.replace("github.job }}", "github.job }}-${{ github.sha }}"),
        "clé sans le job": gradle + cache.replace("${{ github.job }}-", ""),
        "clé sans les empreintes": gradle + cache.replace("'gradle/verification-metadata.xml', ", ""),
    }
    for nom, texte in fautifs.items():
        assert len(juger_texte(entete + texte)) == 1, f"« {nom} » : {juger_texte(entete + texte)}"


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ descriptions des dépendances : leur cache, enregistré avant le nettoyage"))
