#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'empreinte de chaque artefact téléchargé par Gradle est vérifiée, et rien ne l'éteint (#369).

Gradle refuse de lui-même un artefact dont l'empreinte manque ou diffère, tant que
`gradle/verification-metadata.xml` existe. Ce juge tient ce que Gradle ne dit pas : le fichier est là, il
vérifie aussi les métadonnées, chaque artefact y a un sha256, aucune confiance n'est accordée d'avance
(`trusted-artifacts`), aapt2 y est pour le poste ET pour la CI, et aucune commande ni réglage n'assouplit
la vérification. Régénérer : `python3 scripts/regenerer_empreintes.py`.
"""

from __future__ import annotations

import pathlib
import re
import sys
import xml.etree.ElementTree as ET

RACINE = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
from juges_communs import conduire, suivis  # noqa: E402

FICHIER = "gradle/verification-metadata.xml"
ESPACE = "{https://schema.gradle.org/dependency-verification}"
#: Le poste, puis la CI : le nom que porte l'archive d'aapt2 pour chacun.
SYSTEMES = ("osx", "linux")
SHA256 = re.compile(r"[0-9a-f]{64}")
#: `-F`, `--dependency-verification` ou la propriété, à « lenient » ou « off ».
ASSOUPLI = re.compile(r"(?:dependency[.-]verification(?:[.-]mode)?|(?<!\S)-F)[\s=\"']+(?:lenient|off)\b", re.I)
#: Où une commande ou un réglage de Gradle s'écrit.
REGLAGES = re.compile(r"^(\.github/.*\.ya?ml|scripts/.*\.(sh|kts)|.*\.gradle\.kts|gradle\.properties)$")

#: groupe, nom, version, fichier.
Artefact = tuple[str, str, str, str]


def lire(xml: str) -> dict[Artefact, set[str]]:
    """Chaque artefact du fichier → ses empreintes sha256 (vide : il n'en a pas)."""
    rendu: dict[Artefact, set[str]] = {}
    for composant in ET.fromstring(xml).iter(f"{ESPACE}component"):
        for artefact in composant.iter(f"{ESPACE}artifact"):
            cle = (composant.get("group", ""), composant.get("name", ""), composant.get("version", ""), artefact.get("name", ""))
            rendu[cle] = {n.get("value", "") for n in artefact.iter(f"{ESPACE}sha256")}
    return rendu


def versions_aapt2(artefacts: dict[Artefact, set[str]]) -> set[str]:
    return {v for g, n, v, _ in artefacts if (g, n) == ("com.android.tools.build", "aapt2")}


def juger_fichier(xml: str) -> list[str]:
    racine = ET.fromstring(xml)
    fautes = []
    if racine.findtext(f"{ESPACE}configuration/{ESPACE}verify-metadata") != "true":
        fautes.append(f"{FICHIER} : verify-metadata = true attendu")
    if racine.find(f"{ESPACE}configuration/{ESPACE}trusted-artifacts") is not None:
        fautes.append(f"{FICHIER} : trusted-artifacts dispense un artefact de sa vérification")
    artefacts = lire(xml)
    versions = versions_aapt2(artefacts)
    if not versions:
        fautes.append(f"{FICHIER} : aucun aapt2 — le fichier ne couvre pas le build Android")
    for v in sorted(versions):
        for s in SYSTEMES:
            if ("com.android.tools.build", "aapt2", v, f"aapt2-{v}-{s}.jar") not in artefacts:
                fautes.append(f"{FICHIER} : aapt2 {v} sans son archive {s} — le poste ou la CI refuserait le build")
    fautes += [f"{FICHIER} : {':'.join(a)} sans sha256" for a, e in artefacts.items() if not e or not all(map(SHA256.fullmatch, e))]
    return fautes


def juger_reglage(chemin: str, texte: str) -> list[str]:
    return [f"{chemin}:{i} : la vérification des empreintes assouplie" for i, l in enumerate(texte.splitlines(), 1) if ASSOUPLI.search(l)]


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    fichier = racine / FICHIER
    if not fichier.is_file():
        return 1, [f"{FICHIER} absent : aucun artefact n'est vérifié (python3 scripts/regenerer_empreintes.py)"]
    fautes = juger_fichier(fichier.read_text(encoding="utf-8"))
    for f in filter(REGLAGES.match, suivis(racine)):
        fautes += juger_reglage(f, (racine / f).read_text(encoding="utf-8"))
    return (1 if fautes else 0), fautes


def composant(nom: str, version: str, *fichiers: str, empreinte: str = "a" * 64) -> str:
    corps = "".join(f'<artifact name="{f}"><sha256 value="{empreinte}" origin="x"/></artifact>' for f in fichiers)
    return f'<component group="com.android.tools.build" name="{nom}" version="{version}">{corps}</component>'


def document(*composants: str, metadonnees: str = "true", confiance: str = "") -> str:
    return (f'<verification-metadata xmlns="{ESPACE[1:-1]}"><configuration><verify-metadata>{metadonnees}</verify-metadata>'
            f"{confiance}</configuration><components>{''.join(composants)}</components></verification-metadata>")


def autotest() -> None:
    from regenerer_empreintes import changees, taches

    aapt2 = composant("aapt2", "9", "aapt2-9-osx.jar", "aapt2-9-linux.jar", "aapt2-9.pom")
    assert juger_fichier(document(aapt2)) == [], "le cas propre est refusé"
    fautifs = {
        "métadonnées ignorées": document(aapt2, metadonnees="false"),
        "confiance d'avance": document(aapt2, confiance="<trusted-artifacts/>"),
        "Linux absent": document(composant("aapt2", "9", "aapt2-9-osx.jar")),
        "aucun aapt2": document(composant("gradle", "9", "gradle-9.jar")),
        "empreinte tronquée": document(aapt2, composant("gradle", "9", "gradle-9.jar", empreinte="abc")),
    }
    for nom, xml in fautifs.items():
        assert len(juger_fichier(xml)) == 1, f"« {nom} » non refusé exactement une fois"
    for ligne in ("./gradlew --dependency-verification=off test", "./gradlew -F lenient test", "org.gradle.dependency.verification=lenient"):
        assert juger_reglage("x", ligne), f"assouplissement non vu : {ligne}"
    assert not juger_reglage("x", "./gradlew --dependency-verification=strict test")
    avant, apres = lire(document(aapt2)), lire(document(composant("aapt2", "9", "aapt2-9-osx.jar", empreinte="b" * 64)))
    assert changees(avant, apres) == ["com.android.tools.build:aapt2:9:aapt2-9-osx.jar"], "une empreinte changée n'est pas vue"
    assert changees(avant, avant) == []
    assert taches('exec ./gradlew -q "$@"\n./gradlew -q :a:b \\\n  :c:d -x :c:e || exit 1\n') == [":a:b", ":c:d", "-x", ":c:e"]


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ empreintes Gradle : chaque artefact a la sienne, pour le poste et pour la CI"))
