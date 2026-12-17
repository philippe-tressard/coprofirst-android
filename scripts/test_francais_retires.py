#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les mots FRANÇAIS que le serveur a retirés de son vocabulaire ne s'affichent plus (#596).

Depuis coprofirst v3.155.0 (coprofirst#3643), le serveur dit « Dossier » là où il disait « Affaire » :
le glossaire (`contrat/glossaire.json`, code `affaire`) le sert, et l'app suit. Ce juge lit, ENTIER,
chaque texte français que l'app écrit elle-même :
- chaque ressource de `values/` (chaque quantité d'un `<plurals>`) ;
- le premier argument de `selon("…", "…")` dans le Kotlin livré, la seule autre écriture d'un texte
  affiché que `test_litteraux.py` admet (`LibellesBarre`, les replis servis…).
Jamais ligne à ligne : un texte écrit sur plusieurs lignes se lit d'un tenant — c'est par là qu'un
renommage ligne à ligne avait laissé deux phrases en « affaire » côté iOS (coprofirst-ios#676).
Ce que le serveur sert (tables générées, glossaire, phrases des réponses) n'est pas lu : il suit seul.

- `FRANCAIS_RETIRES` : code du glossaire → (mot retiré, décision). Un texte affiché qui l'emploie
  (mot entier, pluriel, élision, casse indifférente) est refusé ; les noms de ressources et les
  identifiants (`affaire_titre`, `affaires_liees`) ne sont pas des textes et ne se lisent pas.
- La déclaration ne sert plus si le glossaire redit le mot : elle se retire (refusée sinon).

`fautes_francaises` est le jumeau de `scripts/regles_glossaire.py` de l'iOS (`jumeaux_ios.py`).
L'anglais garde « case » (#596) : `test_traductions.py` le juge au glossaire.
Sortie : 0 conforme, 1 refus, 2 INCONNU (aucun texte lu, glossaire illisible).
"""

from __future__ import annotations

import json
import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402
from test_litteraux import PORTEE  # noqa: E402
from test_traductions import GLOSSAIRE, MODULES, lire, normal  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
#: Le premier argument de `selon(…)`, sur une ligne ou après un saut (le juge lit le fichier entier).
SELON = re.compile(r'(?<![\w.])(?:LangueDeLInterface\.)?selon\(\s*"((?:[^"\\]|\\.)*)"')

#: Code du glossaire → (mot retiré, décision). La seule liste.
FRANCAIS_RETIRES: dict[str, tuple[str, str]] = {
    "affaire": ("affaire", "« Dossier » à la place d'« Affaire » (coprofirst#3643, v3.155.0)"),
}


def fautes_francaises(cles, glossaire: dict, retires: dict | None = None) -> list[str]:
    """Les textes qui emploient un mot français retiré, et les retraits que le glossaire dément."""
    retires = FRANCAIS_RETIRES if retires is None else retires
    erreurs = [f"❌ {code} : le glossaire dit encore « {mot} » — retirer ce mot de FRANCAIS_RETIRES"
               for code, (mot, _) in retires.items() if normal(glossaire.get(code, {}).get("fr", "")) == mot]
    for code, (mot, decision) in retires.items():
        motif = re.compile(rf"(?<![\w-]){re.escape(mot)}s?(?![\w-])")
        erreurs += [f"❌ « {cle} » : « {mot} » est retiré du vocabulaire du serveur — {decision}"
                    for cle in cles if motif.search(normal(cle))]
    return erreurs


def textes(racine: pathlib.Path) -> dict[str, str]:
    """`lieu → texte` : chaque ressource française traduisible des modules (`fichier:nom[quantité]`),
    puis chaque `selon("…"` du Kotlin livré (`fichier:ligne`)."""
    sortie = {}
    for module in MODULES:
        for source in sorted((racine / module / "src/main/res").glob("values/*.xml")):
            for nom, formes in lire(source).items():
                for quantite, texte in formes.items():
                    sortie[f"{source.relative_to(racine).as_posix()}:{nom}{f'[{quantite}]' if quantite else ''}"] = texte
    for portee in PORTEE:
        for source in sorted((racine / portee).rglob("*.kt")):
            code = source.read_text(encoding="utf-8")
            for m in SELON.finditer(code):
                sortie[f"{source.relative_to(racine).as_posix()}:{code.count(chr(10), 0, m.start()) + 1}"] = m.group(1)
    return sortie


def juger(racine: pathlib.Path) -> tuple[int, list[str]]:
    try:
        glossaire = json.loads((racine / GLOSSAIRE).read_text(encoding="utf-8"))["termes"]
    except (OSError, ValueError, KeyError):
        return 2, [f"❓ INCONNU : {GLOSSAIRE} illisible"]
    lus = textes(racine)
    if not lus:
        return 2, ["❓ INCONNU : aucun texte français lu"]
    # Les retraits démentis, une fois ; puis chaque texte refusé, précédé de son lieu.
    erreurs = [f.removeprefix("❌ ") for f in fautes_francaises([], glossaire)]
    for lieu, texte in lus.items():
        erreurs += [f"{lieu} → {f.removeprefix('❌ ')}" for f in fautes_francaises([texte], glossaire) if f.startswith("❌ « ")]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    g = {"affaire": {"fr": "dossier", "en": "case"}}
    r = {"affaire": ("affaire", "test")}
    assert len(fautes_francaises(["Mes affaires", "L'affaire close", "Affaire", "l’affaire"], g, r)) == 4, \
        "pluriel, élision, casse, apostrophe courbe"
    assert len(fautes_francaises(["Le détail de\n        l'affaire arrive."], g, r)) == 1, "un texte sur plusieurs lignes"
    assert fautes_francaises(["Mes dossiers", "affaire_suivie", "Les affairés", "co-affaire"], g, r) == [], "un mot entier"
    g["affaire"]["fr"] = "affaire"
    assert any("FRANCAIS_RETIRES" in f for f in fautes_francaises([], g, r)), "un retrait démenti ne sert plus"
    with tempfile.TemporaryDirectory() as d:
        assert juger(pathlib.Path(d))[0] == 2, "un juge qui ne lit rien ne prouve rien"
        racine = pathlib.Path(d)
        (racine / "contrat").mkdir()
        (racine / GLOSSAIRE).write_text(json.dumps({"termes": {"affaire": {"fr": "dossier", "en": "case"}}}), encoding="utf-8")
        valeurs = racine / "app/src/main/res/values"
        valeurs.mkdir(parents=True)
        (valeurs / "strings.xml").write_text(
            '<resources><string name="affaire_titre">Dossier</string>'
            '<plurals name="n"><item quantity="one">%d dossier</item><item quantity="other">%d affaires</item></plurals>'
            "<string name=\"d\">Le détail de\n    l\\'affaire arrive.</string></resources>", encoding="utf-8")
        kotlin = racine / "app/src/main/java/Barre.kt"
        kotlin.parent.mkdir(parents=True)
        kotlin.write_text('val a = selon("Dossiers", "Cases")\nval b = selon(\n    "Mes affaires", "My cases")\n'
                          'val c = "/suivi-affaires"\nval d = deselon("Affaires", "Cases")\nval e = LangueDeLInterface.selon("Affaire", "Case")\n', encoding="utf-8")
        code, erreurs = juger(racine)
        assert code == 1 and len(erreurs) == 4, f"une quantité, un texte sur deux lignes, deux selon : {erreurs}"
        assert sum(e.startswith("app/src/main/res/values/strings.xml:") for e in erreurs) == 2, erreurs
        assert any(e.startswith("app/src/main/java/Barre.kt:2 → ") for e in erreurs), erreurs
    print("✅ test_francais_retires --autotest : mot entier, pluriel, élision, plusieurs lignes, selon(…), retrait démenti")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ français : aucun texte affiché n'emploie un mot que le serveur a retiré"))
