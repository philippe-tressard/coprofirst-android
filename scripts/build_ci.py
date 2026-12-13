#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Ce que le job « Build » de la CI joue, et ce qu'il ne joue pas (#562) : la décision, écrite une fois.

Mesure du 13/12/2026 (profil Gradle de la PR de mesure #560) : 32 min de tâches sur 4 workers pour
11,5 min d'horloge. Le chemin critique est `:client-api` (91 s), puis la compilation de `:app` (87 s),
puis `:app:lintAnalyzeDebug` (384 s), qui reste. Le reste tourne en parallèle et prend du processeur
au chemin critique. Sur huit passages de `main`, « Build » a duré de 7,4 à 14,5 min, et il dépassait
« Interface » (12,4 à 14,4 min) quatre fois.

- **R8 gardé à chaque PR** (`assembleRelease` des deux apps, 346 + 77 s) : il n'y a pas de file de
  fusion, et le filet est la CI de chaque commit de `main` (CLAUDE.md). Une PR, Dependabot comprise,
  qui casserait R8 fusionnerait verte et rougirait `main` après coup.
- **Lint vital exclu des PR seulement** (`-x <app>:lintVitalRelease` : 186 + 36 s et plus) : il refait,
  sur les sources de `main` seules, une partie de ce que `lintDebug` juge déjà en erreurs
  (`warningsAsErrors`). Aucun `src/release` n'existe. Il tourne à chaque push sur `main` (l'exclusion
  ne vaut qu'en `pull_request`), dont un rouge ouvre un ticket par l'alerte du job : une faute se voit
  au commit qui l'apporte, pas au moment de publier. La construction pour le magasin le garde aussi
  (`construire-release.sh`, sans `-x`), et `checkReleaseBuilds = false` est refusé. Le poste rejoue
  une PR (`pipeline.sh`, avec l'exclusion).
- **Lint des sources de test coupé** (`lint.ignoreTestSources = true` : 117 + 110 s) : sans
  `checkTestSources`, aucune règle ordinaire n'y est appliquée. Une faute plantée (`DefaultLocale`)
  dans `src/test` et `src/androidTest` passait sous `lintDebug` vert ; la même faute dans `src/main`
  le faisait échouer.

Toute autre exclusion, une tâche gardée qui disparaît, ou un écart entre la CI et `pipeline.sh` est
refusé. Changer la décision, c'est changer ce module et sa mesure.
"""

from __future__ import annotations

import pathlib
import re
import sys

CI, PIPELINE, RELEASE = ".github/workflows/ci.yml", "scripts/pipeline.sh", "scripts/construire-release.sh"
EXCLUES = frozenset({":app:lintVitalRelease", ":montre:lintVitalRelease"})
#: L'exclusion du job « Build », en PR seulement : un push sur `main` joue le lint vital.
EN_PR = "${{ github.event_name == 'pull_request' && '-x :app:lintVitalRelease -x :montre:lintVitalRelease' || '' }}"
PUSH_MAIN = re.compile(r"^  push:\n    branches: \[main\]$", re.M)
GARDEES = (":app:assembleRelease", ":montre:assembleRelease", ":app:lintDebug", ":montre:lintDebug",
           ":partage-android:lintDebug")
EXCLUSION = re.compile(r"(?<!\S)(?:-x|--exclude-task)(?:\s+|=)(\S+)")
TESTS_IGNORES = re.compile(r"^\s*lint\.ignoreTestSources\s*=\s*true\s*$", re.M)
VITAL_COUPE = re.compile(r"checkReleaseBuilds\s*=\s*false")


def commande_build(ci: str) -> str | None:
    """La commande Gradle du job « build » de la CI, ses lignes continuées (`\\`) jointes."""
    bloc = re.search(r"^  build:\n(.*?)(?=^  [\w-]+:\n|\Z)", ci, re.M | re.S)
    texte = re.sub(r"\\\n\s*", " ", bloc.group(1)) if bloc else ""
    ligne = re.search(r"^.*\./gradlew.*$", texte, re.M)
    return ligne.group(0) if ligne else None


def juger_textes(ci: str, pipeline: str, release: str, gradles: dict[str, str]) -> list[str]:
    commande = commande_build(ci)
    if commande is None:
        return [f"{CI} : job « build » sans ./gradlew"]
    fautes = [f"{CI} : {t} absente du job Build — R8 et lint gardés à chaque PR (#562)"
              for t in GARDEES if not re.search(rf"(?<!\S){re.escape(t)}(?!\S)", commande)]
    if commande.count(EN_PR) != 1 or EXCLUSION.search(commande.replace(EN_PR, " ")):
        fautes.append(f"{CI} : le job Build n'exclut que le lint vital, en PR seulement ({EN_PR}) — joué à chaque push sur main (#562)")
    if not PUSH_MAIN.search(ci):
        fautes.append(f"{CI} : « push: branches: [main] » attendu — le lint vital y tourne (#562)")
    exclues = set(EXCLUSION.findall(pipeline))
    if exclues != EXCLUES:
        fautes.append(f"{PIPELINE} : exclut {sorted(exclues)}, le poste rejoue une PR : {sorted(EXCLUES)} (#562)")
    if EXCLUSION.search(release):
        fautes.append(f"{RELEASE} : la construction pour le magasin n'exclut rien — elle garde le lint vital (#562)")
    for chemin, texte in gradles.items():
        if VITAL_COUPE.search(texte):
            fautes.append(f"{chemin} : checkReleaseBuilds = false ôterait le lint vital du magasin (#562)")
    if not TESTS_IGNORES.search(gradles.get("build.gradle.kts", "")):
        fautes.append("build.gradle.kts : lint.ignoreTestSources = true attendu dans reglagesCommuns (#562)")
    return fautes


def juger(racine: pathlib.Path) -> list[str]:
    gradles = {f.relative_to(racine).as_posix(): f.read_text(encoding="utf-8")
               for f in [racine / "build.gradle.kts", *sorted(racine.glob("*/build.gradle.kts"))] if f.is_file()}
    return juger_textes(*((racine / p).read_text(encoding="utf-8") for p in (CI, PIPELINE, RELEASE)), gradles)


CI_BON = """on:
  push:
    branches: [main]
  pull_request:
jobs:
  depot:
    steps:
      - run: bash scripts/verifier-depot.sh
  build:
    steps:
      - run: ./gradlew :app:assembleRelease :app:lintDebug :partage-android:lintDebug :montre:assembleRelease \
:montre:lintDebug ${{ github.event_name == 'pull_request' && '-x :app:lintVitalRelease -x :montre:lintVitalRelease' || '' }}
  interface:
    steps:
      - run: ./gradlew -x :app:lintDebug :app:connectedDebugAndroidTest
"""
PIPELINE_BON = './gradlew -q "$@"\n./gradlew :app:assembleRelease -x :app:lintVitalRelease -x :montre:lintVitalRelease\n'
RELEASE_BON = "./gradlew :app:bundleRelease :montre:bundleRelease\n"
GRADLE_BON = "    lint.abortOnError = true\n    lint.ignoreTestSources = true\n"


def autotest() -> bool:
    bon = (CI_BON, PIPELINE_BON, RELEASE_BON, {"build.gradle.kts": GRADLE_BON})
    fautifs = {
        "R8 retiré": (CI_BON.replace(":montre:assembleRelease ", ""), PIPELINE_BON, RELEASE_BON, bon[3]),
        "lint d'un module retiré": (CI_BON.replace(":partage-android:lintDebug ", ""), PIPELINE_BON, RELEASE_BON, bon[3]),
        "exclusion de plus": (CI_BON.replace(":montre:lintDebug $", ":montre:lintDebug -x :app:lintDebug $"), PIPELINE_BON, RELEASE_BON, bon[3]),
        "exclusion en forme longue": (CI_BON.replace(":montre:lintDebug $", ":montre:lintDebug --exclude-task :app:lintDebug $"),
                                      PIPELINE_BON, RELEASE_BON, bon[3]),
        "exclusion collée": (CI_BON.replace(":montre:lintDebug $", ":montre:lintDebug -x=:app:assembleRelease $"), PIPELINE_BON, RELEASE_BON, bon[3]),
        "exclusion sur une ligne continuée": (CI_BON.replace(":montre:lintDebug $", ":montre:lintDebug \\\n          -x :app:lintDebug $"),
                                              PIPELINE_BON, RELEASE_BON, bon[3]),
        "lint vital exclu aussi sur main": (CI_BON.replace(EN_PR, "-x :app:lintVitalRelease -x :montre:lintVitalRelease"),
                                            PIPELINE_BON, RELEASE_BON, bon[3]),
        "lint vital rejoué en PR": (CI_BON.replace(EN_PR, ""), PIPELINE_BON, RELEASE_BON, bon[3]),
        "pas de passage sur main": (CI_BON.replace("  push:\n    branches: [main]\n", ""), PIPELINE_BON, RELEASE_BON, bon[3]),
        "pipeline désaccordé": (CI_BON, PIPELINE_BON.replace(" -x :montre:lintVitalRelease", ""), RELEASE_BON, bon[3]),
        "magasin sans lint vital": (CI_BON, PIPELINE_BON, RELEASE_BON.replace("\n", " -x :app:lintVitalRelease\n"), bon[3]),
        "lint vital coupé au build": (CI_BON, PIPELINE_BON, RELEASE_BON,
                                      {**bon[3], "app/build.gradle.kts": "lint { checkReleaseBuilds = false }\n"}),
        "sources de test relintées": (CI_BON, PIPELINE_BON, RELEASE_BON,
                                      {"build.gradle.kts": GRADLE_BON.replace("lint.ignoreTestSources = true", "")}),
    }
    # Le cas propre, et le même écrit sur deux lignes continuées : lu en entier, accepté.
    sur_deux_lignes = (CI_BON.replace(":montre:assembleRelease ", "\\\n          :montre:assembleRelease "),) + bon[1:]
    ok = juger_textes(*bon) == [] and juger_textes(*sur_deux_lignes) == []
    if not ok:
        print(f"autotest : le cas propre est refusé : {juger_textes(*bon)} {juger_textes(*sur_deux_lignes)}")
    for nom, textes in fautifs.items():
        fautes = juger_textes(*textes)
        if len(fautes) != 1:
            print(f"autotest : « {nom} » non refusé exactement une fois : {fautes}")
            ok = False
    return ok


if __name__ == "__main__":
    if sys.argv[1:] == ["--autotest"]:
        sys.exit(0 if autotest() else 1)
    erreurs = juger(pathlib.Path(__file__).resolve().parent.parent)
    for e in erreurs:
        print(f"❌ {e}")
    sys.exit(1 if erreurs else 0)
