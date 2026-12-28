# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les JUMEAUX de l'iOS (#534) : ce que ce dépôt et coprofirst-ios écrivent chacun, à l'identique,
faute de pouvoir le partager — la seule liste, que la concordance quotidienne compare
(`concordance.py --jumeaux`).

Les deux apps ne partagent que ce que coprofirst publie (CLAUDE.md) : une règle commune de leurs
outils s'écrit deux fois, et deux copies divergent en silence. Chaque jumeau se compare :
- `Fonctions` : des fonctions Python, par leur empreinte (`empreintes.py` : arbre normalisé, noms,
  messages et docstring effacés) ;
- `Lignes` : un fragment de script shell, de sa ligne `debut` à sa ligne `fin` ici, dont chaque
  ligne doit se lire dans le fichier de l'iOS.
Une différence voulue se déclare (`divergences`, avec sa raison) ; une divergence qui ne sert plus
est refusée. L'iOS se lit par GitHub (sa branche `main`), jamais par un clone local ; illisible,
INCONNU — jamais vert.
"""

from __future__ import annotations

import pathlib
import sys
from dataclasses import dataclass, field

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from empreintes import empreinte, fonctions  # noqa: E402

DEPOT_IOS = "philippe-tressard/coprofirst-ios"
ROUGE, INCONNU = 1, 2


@dataclass(frozen=True)
class Fonctions:
    android: str
    ios: str
    noms: tuple[str, ...]


@dataclass(frozen=True)
class Lignes:
    android: str
    ios: str
    debut: str
    fin: str
    #: ligne d'ici, sans ses blancs → pourquoi elle n'est pas dans le fichier de l'iOS.
    divergences: dict[str, str] = field(default_factory=dict)


JUMEAUX: tuple[Fonctions | Lignes, ...] = (
    # Les bornes du lot de mesure d'audience lues dans le contrat (#29 ; iOS #229).
    Fonctions("scripts/generer_limites_audience.py", "scripts/generateurs/audience.py", ("_nombre", "bornes")),
    # Les mots français que le serveur a retirés de son vocabulaire (« affaire », #596 ; iOS #667).
    Fonctions("scripts/test_francais_retires.py", "scripts/regles_glossaire.py", ("fautes_francaises",)),
    # La copie embarquée de la vitrine sans le lien vers une release, qui la daterait (#622 ; iOS #359),
    # et sa mise en forme (#725).
    Fonctions("scripts/vitrine_servie.py", "scripts/generateurs/vitrine.py", ("sans_mention_de_version", "une_section_par_ligne")),
    # Une fusion n'épargne que ce que sa PR a jugé vert sur le même arbre (#755 ; iOS #856) : ce qui fait
    # preuve, et ce qui joue tout. Ce que chaque CI épargne (`verts`, `principal`) lui est propre.
    Fonctions("scripts/deja_juge.py", "scripts/deja_juge.py", ("marque", "passage_eligible", "execution_recevable", "juger")),
    Fonctions("scripts/api_github.py", "scripts/api_github.py", ("lire",)),
    # Le test tombé, rejoué une fois : quand il ne se rejoue pas, et ce qui se compte (#755 ; iOS #856).
    Fonctions("scripts/rejeu_instable.py", "scripts/rejeu_instable.py", ("chutes", "refus", "noms")),
    # La licence réassemblée depuis LICENSES/, puis le compteur des refus.
    Lignes("scripts/verifier-depot.sh", "scripts/verifier-depot.sh", "PERMISSION=", "echec() {", {
        "PERMISSION=LICENSES/LicenseRef-CoproFirst-Magasins.txt":
            "la permission des magasins d'Android (GPL §7), la sienne côté iOS",
        'echec() { echo "❌ $*"; ECHECS=$((ECHECS + 1)); }':
            "l'iOS y note en plus la cause du rouge (`causes_ci.py`, son #841), que ce dépôt n'a pas",
    }),
    # Longueur, BOM et fins de ligne de chaque fichier suivi.
    Lignes("scripts/verifier-depot.sh", "scripts/verifier-depot.sh",
           'if ! [[ "$f" =~ $DISPENSES_LONGUEUR ]]', 'done <<< "$FICHIERS"'),
    # Les modes : un script a son bit d'exécution, rien d'autre ne l'a.
    Lignes("scripts/verifier-depot.sh", "scripts/verifier-depot.sh", "# `git ls-files --stage`",
           "done < <(git ls-files --stage)", {
               'if [[ "$f" == *.sh || "$f" == .githooks/* || "$f" == gradlew ]]; then':
                   "le lanceur Gradle (`gradlew`), qui n'existe que dans ce dépôt",
           }),
)


def fragment(texte: str, debut: str, fin: str) -> list[str]:
    """Les lignes, sans leurs blancs, de la première qui commence par `debut` à la suivante par `fin`."""
    lignes = [l.strip() for l in texte.splitlines()]
    try:
        i = next(k for k, l in enumerate(lignes) if l.startswith(debut))
        j = next(k for k in range(i, len(lignes)) if lignes[k].startswith(fin))
    except StopIteration:
        raise ValueError(f"fragment « {debut} » … « {fin} » introuvable") from None
    return [l for l in lignes[i:j + 1] if l]


def ecarts(jumeau: Fonctions | Lignes, ici: str, ios: str) -> list[str]:
    nom = f"{jumeau.android} ⇄ {DEPOT_IOS}:{jumeau.ios}"
    if isinstance(jumeau, Fonctions):
        de_ici = {f.name: empreinte(f) for f in fonctions(ici)}
        de_ios = {f.name: empreinte(f) for f in fonctions(ios)}
        sortie = []
        for n in jumeau.noms:
            if n not in de_ici or n not in de_ios:
                sortie.append(f"{nom} : `{n}` absente {'ici' if n not in de_ici else 'côté iOS'}")
            elif de_ici[n] != de_ios[n]:
                sortie.append(f"{nom} : `{n}` diverge — aligner les deux, ou déclarer pourquoi")
        return sortie
    lues = fragment(ici, jumeau.debut, jumeau.fin)
    presentes = {l.strip() for l in ios.splitlines()}
    sortie = [f"{nom} : « {l} » absente côté iOS — aligner, ou la déclarer" for l in lues
              if l not in presentes and l not in jumeau.divergences]
    sortie += [f"{nom} : la divergence « {l} » ne sert plus — la retirer" for l in jumeau.divergences
               if l not in lues or l in presentes]
    return sortie


def verdict(racine: pathlib.Path, lire_ios) -> tuple[int, list[str]]:
    """`lire_ios(chemin)` rend le texte du fichier de l'iOS, ou lève une exception (INCONNU)."""
    if not JUMEAUX:
        return INCONNU, ["❓ INCONNU : aucun jumeau déclaré"]
    erreurs = []
    for jumeau in JUMEAUX:
        erreurs += ecarts(jumeau, (racine / jumeau.android).read_text(encoding="utf-8"), lire_ios(jumeau.ios))
    if erreurs:
        return ROUGE, [f"- ❌ {e}" for e in erreurs]
    return 0, [f"{len(JUMEAUX)} jumeaux de l'iOS, à l'identique ou leurs divergences déclarées."]


def autotest() -> None:
    fn = "def borne(v, quoi):\n    if v < 1:\n        raise {}(f\"{{quoi}} {}\")\n    return v\n"
    ici, ios = fn.format("TableInattendue", "hors borne"), fn.format("SystemExit", "❌ trop petit")
    assert ecarts(Fonctions("a", "b", ("borne",)), ici, ios) == [], "le message et l'exception ne comptent pas"
    assert ecarts(Fonctions("a", "b", ("borne",)), ici, ios.replace("v < 1", "v < 2")), "un seuil changé diverge"
    assert ecarts(Fonctions("a", "b", ("borne",)), ici, ""), "une fonction absente diverge"
    sh = "x\nA=1\nf() {\n  echo $A\n}\ny\n"
    assert ecarts(Lignes("a", "b", "A=", "}"), sh, sh) == []
    assert ecarts(Lignes("a", "b", "A=", "}"), sh, sh.replace("A=1", "A=2")), "une ligne absente diverge"
    assert ecarts(Lignes("a", "b", "A=", "}", {"A=1": "r"}), sh, sh.replace("A=1", "A=2")) == []
    assert ecarts(Lignes("a", "b", "A=", "}", {"A=1": "r"}), sh, sh), "une divergence qui ne sert plus est refusée"
    try:
        fragment(sh, "Z=", "}")
        raise AssertionError("un fragment introuvable doit lever")
    except ValueError:
        pass
