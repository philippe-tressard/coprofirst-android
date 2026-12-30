#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'anglais de l'app dit ce que dit le site, pour la même source française (#489).

`python3 -I scripts/test_traductions_site.py` (joué par verifier-depot.sh, comme chaque
`scripts/test_*.py` ; `--autotest` seul pour les cas). Le pendant de `test_traductions.py` (le
glossaire, les notions, les homonymes) pour le reste du texte : le site traduit ses écrans par
`catalogueAnglais` (`contrat/tables-clients.json`, la pièce de l'étiquette `TABLES`, recopiée à
l'octet) — clé : le texte français, valeur : son anglais relu. Un texte de `values/` qui est une
clé de ce catalogue se traduit dans `values-en/` comme le site le traduit (`standards/11` §8 :
mêmes libellés ; l'iOS, la référence, reprend ceux du site) : la règle de la majorité.

La clé se compare à la forme près (NFC, apostrophe droite ou courbe), la traduction aussi. Le
juge lit les textes simples (`<string>`) : un pluriel ou un texte à paramètres n'est pas une clé
du catalogue (`{n}` au site, `%1$s` ici), il échappe à cette règle.

Un mot français à deux notions a, pour la minoritaire, une clé à CONTEXTE (`Titre|rubrique` → « Heading »,
la clé nue « Titre » → « Title », tables 1.22.0 et 1.23.0, #508, #510) : un texte qui porte cette notion
se déclare dans `CONTEXTES` (nom de ressource → contexte) et se confronte à sa clé à contexte — absente du
catalogue, ou déclaration qui ne sert plus : refusées. Le contexte ne s'affiche jamais : un texte de
`values/` ou de `values-en/` qui en porte un (`CONTEXTE` de `generer_tables.py`, la règle du site) est
refusé.

Une divergence VOULUE se déclare dans `DIVERGENCES` (nom de ressource → raison) : la même source
française qui porte ici une autre notion que la clé du site, ou un site en faute au regard du
glossaire, avec le ticket coprofirst qui l'y corrige. Une déclaration qui ne sert plus est
refusée. Catalogue illisible ou aucun texte confronté : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import importlib.util
import json
import pathlib
import sys
import tempfile
import unicodedata

RACINE = pathlib.Path(__file__).resolve().parent.parent
TABLES = "contrat/tables-clients.json"

#: Nom de ressource → contexte de sa clé au catalogue : le texte porte la notion minoritaire du mot.
CONTEXTES: dict[str, str] = {
    "espacecs_annonces_titre": "rubrique",   # le titre d'une affiche de hall (FormulaireAnnonceHall.svelte)
}

# Toutes définitives : le titre d'une affaire ou d'une contribution (#492) dit ce que dit le site depuis
# les tables 1.22.0 (coprofirst#3382, #508).
#: Nom de ressource → raison : la traduction diffère de celle du site, voulue.
DIVERGENCES: dict[str, str] = {
    "residence_nature_ag": "l'abrégé d'une gouttière (« MEETING », la forme courte du glossaire en capitales) : "
                           "le catalogue traduit « AG » en entier (« General meeting »), qui n'y tient pas ; "
                           "RubriqueDocuments.svelte ne passe pas son abrégé par la traduction",
    "repondre_votre_reponse": "la réponse écrite dans un dossier (« Your reply ») : au site, « Votre réponse » nomme depuis "
                              "v4.60.1 les deux réponses à la question de la mesure d'audience (« Your answer »)",
    "materiel_note": "le texte libre d'une fiche (« Note ») : le catalogue n'a que la note d'une évaluation (« Rating »), "
                     "que le site affiche ici aussi, à tort",
}


def _voisin(nom: str):
    """Un script voisin, chargé comme module."""
    spec = importlib.util.spec_from_file_location(nom, RACINE / f"scripts/{nom}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


#: La règle du contexte, écrite une fois (`generer_tables.py`, qui la tient de celle du site).
CONTEXTE = _voisin("generer_tables").CONTEXTE


def _juge_des_traductions():
    """`test_traductions.py`, voisin : sa lecture des ressources (`lire`) et ses modules (`MODULES`)."""
    return _voisin("test_traductions")


def forme(texte: str) -> str:
    """La forme comparée : NFC, apostrophe droite."""
    return unicodedata.normalize("NFC", texte).replace("’", "'").replace("ʼ", "'")


def index(catalogue: dict[str, str]) -> dict[str, set[str]]:
    """Clé française (à la forme près) → les traductions admises (deux clés qui ne diffèrent que
    par l'apostrophe peuvent en avoir deux)."""
    sortie: dict[str, set[str]] = {}
    for fr, en in catalogue.items():
        sortie.setdefault(forme(fr), set()).add(forme(en))
    return sortie


def fautes(simples: list[tuple[str, str, str, str]], catalogue: dict[str, str], divergences: dict[str, str],
           contextes: dict[str, str] | None = None) -> tuple[int, list[str]]:
    """`simples` : `(lieu, nom, français, anglais)`. → (textes confrontés au site, fautes). PURE."""
    contextes = contextes or {}
    idx = index(catalogue)
    sortie, servies, alignees, confrontes, lus = [], set(), set(), 0, set()
    for lieu, nom, fr, en in simples:
        sortie += [f"{lieu} : « {nom} » → « {texte} » porte un contexte, qui ne s'affiche jamais"
                   for texte in (fr, en) if CONTEXTE.search(texte)]
        cle = fr
        if nom in contextes:
            lus.add(nom)
            cle = f"{fr}|{contextes[nom]}"
            if forme(cle) not in idx:
                sortie.append(f"CONTEXTES : « {nom} » : « {cle} » n'est pas une clé du catalogue")
                continue
        admises = idx.get(forme(cle))
        if admises is None:
            continue
        confrontes += 1
        if forme(en) in admises:
            if nom in divergences:
                alignees.add(nom)
                sortie.append(f"DIVERGENCES : « {nom} » dit désormais ce que dit le site — retirer la déclaration")
            continue
        if nom in divergences:
            servies.add(nom)
            continue
        attendu = " » ou « ".join(sorted(admises))
        sortie.append(f"{lieu} : « {nom} » → « {en} » : le site dit « {attendu} » (catalogueAnglais) — "
                      "aligner, ou déclarer la divergence dans DIVERGENCES avec sa raison")
    sortie += [f"DIVERGENCES : « {n} » ne sert plus" for n in divergences
               if n not in servies and n not in alignees]
    sortie += [f"CONTEXTES : « {n} » ne sert plus" for n in contextes if n not in lus]
    return confrontes, sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    try:
        catalogue = json.loads((racine / TABLES).read_text(encoding="utf-8"))["tables"]["catalogueAnglais"]["valeur"]
        assert isinstance(catalogue, dict) and catalogue
    except (OSError, ValueError, KeyError, TypeError, AssertionError):
        return 2, [f"❓ INCONNU : catalogueAnglais illisible dans {TABLES}"]
    juge = _juge_des_traductions()
    simples = []
    for module in juge.MODULES:
        res = racine / module / "src/main/res"
        for source in sorted(res.glob("values/*.xml")):
            cible = res / "values-en" / source.name
            if not cible.exists():
                continue          # test_traductions.py le refuse
            anglais = juge.lire(cible)
            lieu = cible.relative_to(racine).as_posix()
            simples += [(lieu, nom, formes[""], anglais[nom][""]) for nom, formes in juge.lire(source).items()
                        if "" in formes and "" in anglais.get(nom, {})]
    confrontes, erreurs = fautes(simples, catalogue, DIVERGENCES, CONTEXTES)
    if not confrontes:
        return 2, ["❓ INCONNU : aucun texte de values/ n'est une clé du catalogue du site — le juge ne lit plus rien"]
    return (1 if erreurs else 0), erreurs + ([] if erreurs else [f"{confrontes} textes confrontés au site"])


def autotest() -> None:
    cat = {"Aucune annonce": "No ads", "L’accès": "Access", "Titre": "Title", "Titre|rubrique": "Heading"}
    cas = {
        "aligné": ([("x", "a", "Aucune annonce", "No ads")], {}, 0),
        "divergent": ([("x", "a", "Aucune annonce", "No listings")], {}, 1),
        "apostrophe": ([("x", "a", "L'accès", "Access")], {}, 0),
        "hors catalogue": ([("x", "a", "Bonjour", "Hello")], {}, 0),
        "déclaré": ([("x", "a", "Titre", "Heading")], {"a": "r"}, 0),
        "déclaré aligné": ([("x", "a", "Titre", "Title")], {"a": "r"}, 1),
        "déclaration morte": ([("x", "a", "Bonjour", "Hello")], {"b": "r"}, 1),
        "clé nue": ([("x", "a", "Titre", "Title")], {}, 0),
        "notion minoritaire sans contexte": ([("x", "a", "Titre", "Heading")], {}, 1),
        "contexte": ([("x", "a", "Titre", "Heading")], {}, 0, {"a": "rubrique"}),
        "contexte mal traduit": ([("x", "a", "Titre", "Title")], {}, 1, {"a": "rubrique"}),
        "contexte absent du catalogue": ([("x", "a", "Titre", "Heading")], {}, 1, {"a": "affiche"}),
        "contexte mort": ([("x", "a", "Bonjour", "Hello")], {}, 1, {"b": "rubrique"}),
        "contexte affiché": ([("x", "a", "Titre|rubrique", "Heading")], {}, 1),
        "barre entre deux mots": ([("x", "a", "A | B", "A | B")], {}, 0),
    }
    for nom, (simples, div, attendu, *ctx) in cas.items():
        trouve = len(fautes(simples, cat, div, *ctx)[1])
        assert trouve == attendu, f"autotest {nom} : {trouve} fautes, {attendu} attendue(s)"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
    print("✅ test_traductions_site --autotest : divergence au site refusée, déclaration morte refusée, "
          "contexte confronté à sa clé, jamais affiché")


def main() -> int:
    autotest()
    if "--autotest" in sys.argv:
        return 0
    code, messages = juger(RACINE)
    for m in messages[:-1] if code == 0 else messages:
        print(("❌ " if code == 1 else "") + m, file=sys.stderr)
    if code == 0:
        print(f"✅ traductions du site : values-en dit ce que dit le site ({messages[-1]}), "
              f"{len(CONTEXTES)} clés à contexte, {len(DIVERGENCES)} divergences déclarées")
    return code


if __name__ == "__main__":
    sys.exit(main())
