#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le Profil n'écrit ni marge, ni écart, ni style de texte sur place (#797).

`python3 -I scripts/test_styles_profil.py` (joué par verifier-depot.sh ; `--autotest` seul pour les cas).

Ses écrans mêlaient deux bords gauches (20 et 24 dp), neuf écarts et trois styles pour un même rôle, chacun
écrit là où il servait. Un écran du Profil pose désormais des composants de rôle — `Libelle`, `TitreDeBloc`,
`Nom`, `Precision`, `TexteCourant`, `Note`, `LigneValeur`, `LigneAction` — et des écarts de `Mise`. Ce juge
refuse, dans `fonctions/profil` et les portes de la résidence (`entree/PorteDeResidence.kt`) :

- une mesure écrite sur place (`12.dp`, `14.sp`) ;
- un calcul sur une mesure commune (`Mise.marge + 4.dp`) : c'est ainsi que naît un second bord ;
- la marge de l'écran posée hors du conteneur qui la tient (`CorpsDeFormulaire`, `Section`) : elle s'ajoute à la sienne ;
- un style écrit sur place (`MaterialTheme.typography`, `fontWeight`, `fontSize`) ;
- un `Text(…)` à qui l'on donne sa couleur : c'est un rôle, il a son composant.

Une exception se déclare dans `DISPENSES`, avec sa raison ; une dispense qui ne sert plus est refusée.
Limite déclarée : un `Text(…)` nu passe (le libellé d'un bouton hérite du sien).

Zéro fichier lu : INCONNU (sortie 2), jamais conforme.
"""

from __future__ import annotations

import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from juges_communs import conduire  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
SOURCES = "app/src/main/java/fr/coprofirst/app"
PROFIL = f"{SOURCES}/fonctions/profil"
PORTES = (f"{SOURCES}/entree/PorteDeResidence.kt",)
COMMENTAIRE = re.compile(r"^\s*(//|\*|/\*)")
REGLES = (
    (re.compile(r"\b\d+(?:\.\d+)?f?\.(?:dp|sp)\b"), "une mesure écrite sur place : la prendre à `Mise`"),
    (re.compile(r"\bMise\.\w+\s*[-+*/]|[-+*/]\s*Mise\.\w+"), "un calcul sur une mesure commune : un second bord naît ainsi"),
    (re.compile(r"\bMaterialTheme\.typography\b|\bfontWeight\s*=|\bfontSize\s*="), "un style écrit sur place : prendre le composant du rôle"),
    (re.compile(r"\b(?:horizontal|start|end) = Mise\.marge\b"), "la marge de l'écran posée une seconde fois : son conteneur la tient"),
)
TEXTE = re.compile(r"(?<![\w.])Text\(")
#: (fichier, fragment de la ligne) → la raison.
DISPENSES = {
    ("ElementsProfil.kt", "style = if (discret)"): "`LigneAction` : le style d'une action, défini ici une fois",
    ("ElementsProfil.kt", "fontWeight = if (discret)"): "`LigneAction` : idem",
    ("ElementsProfil.kt", "Typo.titre(MaterialTheme.typography.headlineMedium)"): "le titre d'un formulaire, défini ici une fois",
    ("ElementsProfil.kt", "Text(geste.libelle, fontWeight"): "le geste d'une feuille, défini ici une fois",
    ("ElementsProfil.kt", "CircularProgressIndicator("): "la taille de la roue d'attente, comme les autres de l'app",
    ("ElementsProfil.kt", "Modifier.largeurDeLecture()"): "`CorpsDeFormulaire` : le conteneur qui tient la marge",
    ("SectionsAppareil.kt", "Box(Modifier.padding(horizontal = Mise.marge))"): "« Oublier toutes les résidences », hors de toute carte",
    ("MesTelevisions.kt", "verticalScroll"): "la colonne d'une `FeuillePleine`, qui ne tient pas la marge",
    ("PersonnesMasquees.kt", "verticalScroll"): "la colonne d'une `FeuillePleine`, qui ne tient pas la marge",
    ("AppareilsAppaires.kt", "FontFamily.Monospace"): "le code court se saisit à chasse fixe",
    ("AppareilsAppaires.kt", "televisions_retirer), color"): "« Retirer », le libellé d'un bouton rouge",
}


def appel(texte: str, debut: int) -> str:
    """L'appel entier, de sa parenthèse ouvrante à sa fermante."""
    niveau = 0
    for i in range(texte.index("(", debut), len(texte)):
        niveau += {"(": 1, ")": -1}.get(texte[i], 0)
        if niveau == 0:
            return texte[debut:i + 1]
    return texte[debut:]


def refus(chemin: str, texte: str, dispenses: dict[tuple[str, str], str], servies: set[tuple[str, str]]) -> list[str]:
    nom = chemin.rsplit("/", 1)[-1]
    lignes = ["" if COMMENTAIRE.match(x) or x.startswith("import ") else x.split(" // ", 1)[0] for x in texte.splitlines()]
    code = "\n".join(lignes)
    trouves = [(i, dit) for i, x in enumerate(lignes) for motif, dit in REGLES if motif.search(x)]
    for m in TEXTE.finditer(code):
        if re.search(r"\bcolor\s*=", appel(code, m.start())):
            trouves.append((code.count("\n", 0, m.start()), "un texte à qui l'on donne sa couleur : prendre le composant du rôle"))
    sortie = []
    for i, dit in sorted(trouves):
        cles = [c for c in dispenses if c[0] == nom and any(c[1] in x for x in lignes[i:i + (6 if "couleur" in dit else 1)])]
        servies.update(cles)
        if not cles:
            sortie.append(f"{chemin}:{i + 1} : {dit} (#797)")
    return sortie


def juger(racine: pathlib.Path, dispenses: dict[tuple[str, str], str] | None = None) -> tuple[int, list[str]]:
    dispenses = DISPENSES if dispenses is None else dispenses
    fichiers = sorted((racine / PROFIL).glob("*.kt"))
    portes = [racine / p for p in PORTES]
    if not fichiers or not all(p.is_file() for p in portes):
        return 2, ["❓ INCONNU : le Profil ou la porte de la résidence ne se lit pas là où ce juge les cherche"]
    erreurs: list[str] = []
    servies: set[tuple[str, str]] = set()
    for f in fichiers + portes:
        erreurs += refus(f.relative_to(racine).as_posix(), f.read_text(encoding="utf-8"), dispenses, servies)
    erreurs += [f"DISPENSES : {c} ne sert plus, à retirer" for c in dispenses if c not in servies]
    return (1 if erreurs else 0), erreurs


def autotest() -> None:
    cas = {
        "second bord": ("Note(t, Modifier.padding(horizontal = Mise.marge + 4.dp))", 3),
        "écart écrit": ("Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {", 1),
        "marge doublée": ("modifier = Modifier.padding(horizontal = Mise.marge),", 1),
        "écart du jeton": ("Column(verticalArrangement = Arrangement.spacedBy(Mise.proche)) {", 0),
        "style écrit": ("Text(nom, style = MaterialTheme.typography.titleMedium)", 1),
        "graisse écrite": ("Text(nom, fontWeight = FontWeight.SemiBold)", 1),
        "couleur sur deux lignes": ("Text(\n    stringResource(R.string.a),\n    color = c.text,\n)", 1),
        "libellé de bouton": ("TextButton(onClick = f) { Text(stringResource(R.string.a)) }", 0),
        "couleur d'une note": ("Note(t, couleur = couleurs.danger)", 0),
        "composant de rôle": ("TexteCourant(libelle, Modifier.padding(end = Mise.ecart))", 0),
        "commentaire": (" * une marge de `Mise.marge + 4.dp`", 0),
        "import": ("import androidx.compose.ui.unit.dp", 0),
    }
    for nom, (texte, attendu) in cas.items():
        trouve = len(refus("x.kt", texte, {}, set()))
        assert trouve == attendu, f"autotest {nom} : {trouve} refus, {attendu} attendu"
    with tempfile.TemporaryDirectory() as d:
        racine = pathlib.Path(d)
        assert juger(racine)[0] == 2, "un juge qui ne lit rien ne prouve rien"
        for p in (f"{PROFIL}/A.kt", *PORTES):
            (racine / p).parent.mkdir(parents=True, exist_ok=True)
            (racine / p).write_text("val a = 8.dp\n" if p.endswith("A.kt") else "", encoding="utf-8")
        assert juger(racine, {})[0] == 1, "une mesure écrite sur place doit être refusée"
        assert juger(racine, {("A.kt", "8.dp"): "essai"})[0] == 0, "une dispense qui sert passe"
        assert juger(racine, {("A.kt", "8.dp"): "essai", ("B.kt", "x"): "morte"})[0] == 1, "une dispense morte est refusée"
    print("✅ test_styles_profil --autotest : marge, écart et style écrits sur place refusés, composants de rôle permis")


if __name__ == "__main__":
    sys.exit(conduire(autotest, juger, RACINE, "✅ Profil : marges, écarts et styles pris aux composants communs"))
