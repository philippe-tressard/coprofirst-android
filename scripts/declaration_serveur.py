#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La version est-elle DÉCLARÉE dans coprofirst ? Sans quoi son étiquette ne se pose pas (#690).

La CI de coprofirst (`check_versions_en_circulation.py`) lit les étiquettes `v*` de ce dépôt : une
étiquette sans déclaration fait rougir toutes ses PR. C'est arrivé avec la 0.8.365 puis la 0.8.378.
Depuis coprofirst v4.36.0 (coprofirst#4008), une version se déclare AVANT son étiquette, en deux
lignes, lues ici sur la branche `main` de coprofirst, au même commit :

- son entrée dans `EN_CIRCULATION` (`versions_publiees.py`), au plancher de `contrat/plancher.env` ;
- son `Annonce` dans `ANNONCEES` (`annonces.py`), qui nomme le commit ENTIER à étiqueter.

Déclarée sur `dev` seulement, elle laisserait rouge une mise en ligne : elle ne compte pas. Les
greffes ne se comparent pas ici : la CI de coprofirst les relit elle-même, au commit annoncé. Une
annonce échue ne refuse rien : poser l'étiquette est ce qui la solde.

Une LECTURE du dépôt public de coprofirst, par `gh` comme les autres contrôles : ni jeton de plus,
ni copie de son code. Joué par `construire-release.sh` avant le build, et par
`controle_avant_soumission.py` juste avant l'étiquette.

Usage : declaration_serveur.py <version> <commit entier> | --autotest
Sortie : 0 déclarée, 1 refus (ce qui est à déclarer est imprimé), 2 INCONNU.
"""

from __future__ import annotations

import ast
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from concordance import Illisible, lire_env, lire_github  # noqa: E402

APP = "coprofirst-android"
DEPOT = "philippe-tressard/coprofirst"
VERSIONS = "api/app/contrat/versions_publiees.py"
ANNONCES = "api/app/contrat/annonces.py"
#: Les champs de chaque classe, dans l'ordre de leurs arguments chez coprofirst.
CHAMPS_VERSION = ("app", "version", "plancher", "preuve", "etiquette")
CHAMPS_ANNONCE = ("app", "etiquette", "commit", "le")
PLANCHER_ENV = pathlib.Path(__file__).resolve().parent.parent / "contrat" / "plancher.env"
OK, ROUGE, INCONNU = 0, 1, 2


def lire_liste(source: str, variable: str, classe: str, champs: tuple[str, ...]) -> list[dict[str, str]]:
    """Les `classe(…)` du tuple `variable`, par l'arbre syntaxique : rien de coprofirst ne s'exécute.
    Une forme inattendue est ILLISIBLE, jamais une liste vide."""
    try:
        arbre = ast.parse(source)
    except SyntaxError as e:
        raise Illisible(f"{variable} : source illisible ({e})") from e
    valeurs = [n.value for n in arbre.body if isinstance(n, ast.AnnAssign) and getattr(n.target, "id", "") == variable]
    valeurs += [n.value for n in arbre.body
                if isinstance(n, ast.Assign) and [getattr(c, "id", "") for c in n.targets] == [variable]]
    if len(valeurs) != 1 or not isinstance(valeurs[0], ast.Tuple):
        raise Illisible(f"{variable} n'est plus un tuple écrit une fois")
    lues = []
    for appel in valeurs[0].elts:
        if not isinstance(appel, ast.Call) or getattr(appel.func, "id", "") != classe:
            raise Illisible(f"{variable} porte autre chose que des {classe}(…)")
        donnes = {**dict(zip(champs, appel.args)), **{k.arg: k.value for k in appel.keywords}}
        try:
            lues.append({c: ast.literal_eval(donnes[c]) for c in champs})
        except (KeyError, ValueError) as e:
            raise Illisible(f"{variable} : un champ de {classe} ne se lit pas ({e})") from e
    return lues


def juger(versions: str, annonces: str, version: str, commit: str, plancher: str) -> tuple[int, list[str]]:
    """PURE. Le verdict, sur les deux sources de coprofirst."""
    etiquette = f"v{version}"
    try:
        toutes = lire_liste(versions, "EN_CIRCULATION", "VersionPubliee", CHAMPS_VERSION)
        if not toutes:
            raise Illisible("EN_CIRCULATION est vide")
        promises = lire_liste(annonces, "ANNONCEES", "Annonce", CHAMPS_ANNONCE)
    except Illisible as e:
        return INCONNU, [str(e)]
    entrees = [v for v in toutes if v["app"] == APP and etiquette == v["etiquette"]]
    siennes = [a for a in promises if a["app"] == APP and etiquette == a["etiquette"]]
    fautes = []
    if not entrees:
        fautes.append(f"{etiquette} sans entrée dans EN_CIRCULATION")
    fautes += [f"{etiquette} déclarée au plancher {v['plancher']}, l'app se génère au {plancher}"
               for v in entrees if v["plancher"] != plancher]
    if not siennes:
        fautes.append(f"{etiquette} sans Annonce dans ANNONCEES")
    fautes += [f"{etiquette} annoncée sur {a['commit']}, pas sur {commit} : corriger d'abord l'annonce"
               for a in siennes if a["commit"] != commit]
    return (ROUGE, fautes) if fautes else (OK, [f"{etiquette} déclarée au plancher {plancher}, annoncée sur {commit[:7]}"])


def a_declarer(version: str, commit: str, env: dict[str, str]) -> str:
    """Ce que la PR de coprofirst doit porter, prêt à coller."""
    plancher = env.get("PLANCHER") or "INCONNU"
    lignes = [f"→ À déclarer dans {DEPOT}, en une PR, jusqu'à sa branche `main`, AVANT l'étiquette :",
              f"  1. `EN_CIRCULATION` ({VERSIONS}) : {APP} {version}, plancher {plancher}, étiquette v{version}, "
              "et son contrat figé au plancher."]
    if env.get("ECARTEES"):
        lignes.append(f"     routes que l'app ne compile pas (coprofirst#3271) : {env['ECARTEES']}")
    if env.get("AU_DESSUS"):
        lignes += [f"     Greffe {env['AU_DESSUS']}, figée par `check_versions_en_circulation.py --figer-greffes` :",
                   f"     routes : {env.get('GREFFES') or 'aucune'}", f"     champs : {env.get('CHAMPS') or 'aucun'}",
                   f"     corps : {env.get('CORPS') or 'aucun'}", f"     paramètres : {env.get('PARAMETRES') or 'aucun'}",
                   f"     méthodes : {env.get('METHODES') or 'aucune'}",
                   f"     réponses : {env.get('REPONSES') or 'aucune'}",
                   f"     valeurs d'énumération : {env.get('VALEURS') or 'aucune'}"]
    return "\n".join([*lignes, f"  2. `ANNONCEES` ({ANNONCES}) : "
                      f'Annonce("{APP}", "v{version}", "{commit}", "<jour, AAAA-MM-JJ>")',
                      "  Puis étiqueter CE commit, sous 14 jours ; un autre commit : corriger d'abord l'annonce."])


def controler(version: str, commit: str) -> tuple[int, list[str]]:
    """Le verdict sur ce que `main` de coprofirst porte maintenant ; les deux fichiers au même commit."""
    try:
        tete = lire_github(DEPOT, "commits/main", "application/vnd.github.sha").strip()
        versions, annonces = (lire_github(DEPOT, f"contents/{f}?ref={tete}") for f in (VERSIONS, ANNONCES))
        plancher = lire_env(PLANCHER_ENV).get("PLANCHER")
    except (Illisible, OSError, ValueError) as e:
        return INCONNU, [f"déclaration illisible : {e}"]
    if not plancher:
        return INCONNU, ["PLANCHER illisible (contrat/plancher.env)"]
    code, details = juger(versions, annonces, version, commit, plancher)
    return code, [*details, f"lu sur main de coprofirst ({tete[:7]})"]


def autotest() -> None:
    commit, autre = "a" * 40, "b" * 40
    entree = 'VersionPubliee("coprofirst-android", "0.8.9", "{}", "preuve " "coupée", "v0.8.9", "test", greffes=(G(1),))'
    ios = 'VersionPubliee("coprofirst-ios", "0.8.9", "v1.0.0", "x", "v0.8.9", "App Store")'
    versions = "EN_CIRCULATION: tuple[VersionPubliee, ...] = ({},)\n"
    annonces = "ANNONCEES: tuple[Annonce, ...] = ({},)\n"
    annonce = 'Annonce("coprofirst-android", "v0.8.9", "{}", le="2026-01-01")'
    vide = "ANNONCEES: tuple[Annonce, ...] = ()\n"
    declaree = versions.format(f"{ios}, {entree.format('v1.0.0')}")
    annoncee = annonces.format(annonce.format(commit))

    def cas(quoi: str, attendu: int, v: str, a: str, fragment: str = "") -> None:
        code, details = juger(v, a, "0.8.9", commit, "v1.0.0")
        assert code == attendu and fragment in " ".join(details), f"{quoi} : {code}, {details}"

    cas("déclarée et annoncée", OK, declaree, annoncee)
    cas("rien de déclaré, sauf l'homonyme de l'iOS", ROUGE, versions.format(ios), vide, "sans entrée")
    cas("annoncée sans entrée", ROUGE, versions.format(ios), annoncee, "sans entrée")
    cas("entrée sans annonce", ROUGE, declaree, vide, "sans Annonce")
    cas("annoncée pour l'iOS seulement", ROUGE, declaree, annoncee.replace("-android", "-ios"), "sans Annonce")
    cas("autre plancher", ROUGE, versions.format(entree.format("v2.0.0")), annoncee, "v2.0.0")
    cas("autre commit", ROUGE, declaree, annonces.format(annonce.format(autre)), autre)
    cas("commit abrégé", ROUGE, declaree, annonces.format(annonce.format(commit[:7])), "corriger")
    for quoi, v, a in (("liste disparue", "X = 1\n", annoncee), ("liste vide", "EN_CIRCULATION = ()\n", annoncee),
                       ("liste calculée", "EN_CIRCULATION = tuple(charger())\n", annoncee),
                       ("élément calculé", versions.format("*charger()"), annoncee),
                       ("champ calculé", declaree, annonces.format('Annonce(APP, "v0.8.9", "c", "j")')),
                       ("source cassée", declaree, "ANNONCEES = (\n"), ("page d'erreur", "Not Found", annoncee)):
        cas(quoi, INCONNU, v, a)
    texte = a_declarer("0.8.9", commit, {"PLANCHER": "v1.0.0", "AU_DESSUS": "v1.1.0", "GREFFES": "/x /y", "CHAMPS": "A.b",
                                             "CORPS": "/z", "METHODES": "/m:delete", "REPONSES": "/r:get", "PARAMETRES": "/p?q", "VALEURS": "E.v", "ECARTEES": "/vieille"})
    for attendu in ("coprofirst-android 0.8.9, plancher v1.0.0", commit, "v1.1.0", "/x /y", "A.b", "/z", "/m:delete", "/r:get", "/p?q", "E.v", "/vieille", DEPOT):
        assert attendu in texte, attendu
    assert "Greffe" not in a_declarer("0.8.9", commit, {"PLANCHER": "v1.0.0"})
    # Le texte proposé, collé tel quel (le jour rempli), est accepté.
    propose = texte[texte.index("Annonce("):].splitlines()[0].replace("<jour, AAAA-MM-JJ>", "2026-01-01")
    cas("l'annonce proposée", OK, declaree, annonces.format(propose))


def main(argv: list[str]) -> int:
    if argv == ["--autotest"]:
        autotest()
        print("✅ autotest de la déclaration au serveur")
        return 0
    if len(argv) != 2:
        print("usage : declaration_serveur.py <version> <commit entier> | --autotest", file=sys.stderr)
        return INCONNU
    code, details = controler(*argv)
    print({OK: "✅", ROUGE: "❌", INCONNU: "❓ INCONNU :"}[code] + " " + " ; ".join(details))
    if code == ROUGE:
        print(a_declarer(*argv, lire_env(PLANCHER_ENV)))
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
