#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Une fusion ne rejoue pas ce que sa PR vient de juger vert, sur le même code (#755).

Sur les 40 fusions d'avant le 27/12/2026, 33 portaient exactement l'arbre que la PR venait de juger ;
les trois suites d'émulateur rejouaient chacune sur `main`, pour le même verdict.

Le premier job de la CI (`arbre`) appelle ce script :
- **une PR** rend l'arbre qu'elle juge (celui de la fusion que GitHub éprouve, pas celui de la branche) ;
  le pas suivant en dépose la marque, un artefact `arbre-juge-<arbre>`. La marque est un INDEX, jamais une preuve ;
- **un push de `main`** retrouve par elle l'exécution, puis relit à l'API que chaque job de `EPARGNES` y est
  VERT. Lui seul est épargné ; l'exécution doit être celle de CE workflow, d'une PR de CE dépôt (une PR venue
  d'ailleurs peut déposer n'importe quel nom).

Tout joue dans tous les autres cas : le passage de chaque nuit, une relance (`gh run rerun <n>` rejoue tout
sur ce commit : c'est le geste d'avant soumission, `controle_avant_soumission.py` exigeant une CI jouée sur le
commit exact), un arbre jamais jugé, une API illisible. Jamais un saut sur une PR. « Dépôt » et « Build »
jouent à chaque commit de `main` : le lint vital ne se joue que là (`build_ci.py`). `fautes_ci`, que
`verifier_ci.py` appelle, tient `ci.yml` à cette règle.

Prix déclaré : le cache des téléchargements d'un émulateur ne s'enregistre que sur `main` (`preparer-android`) ;
après une dépendance changée, il attend donc la nuit.

Usage : deja_juge.py            (écrit `arbre=` et `epargnes=` dans GITHUB_OUTPUT)
        deja_juge.py --autotest
"""

from __future__ import annotations

import json
import os
import pathlib
import re
import subprocess
import sys
from collections.abc import Callable

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # `python3 -I` ne l'y met pas
import api_github  # noqa: E402

WORKFLOW = ".github/workflows/ci.yml"
#: identifiant du job → son nom, tel que l'API le rend. `verifier_ci.py` les confronte à `ci.yml`.
EPARGNES = {
    "interface": "Interface (émulateur)",
    "interface-tablette": "Interface tablette (échantillon)",
    "interface-montre": "Interface montre (Wear OS)",
}


def marque(arbre: str) -> str:
    return f"arbre-juge-{arbre}"


def passage_eligible(env: dict) -> bool:
    """Un push de `main`, à son premier passage : seul cas où un job s'épargne."""
    return (env.get("GITHUB_EVENT_NAME"), env.get("GITHUB_REF"), env.get("GITHUB_RUN_ATTEMPT")) == \
        ("push", "refs/heads/main", "1")


def execution_recevable(execution: dict, depot: str) -> bool:
    return (execution.get("path") == WORKFLOW and execution.get("event") == "pull_request"
            and (execution.get("head_repository") or {}).get("full_name") == depot)


def verts(jobs: list[dict]) -> list[str]:
    """Les jobs de `EPARGNES` verts : chacun lu une fois au moins, et vert chaque fois."""
    conclusions = {cle: [j.get("conclusion") for j in jobs if j.get("name") == nom] for cle, nom in EPARGNES.items()}
    return [cle for cle, lues in conclusions.items() if lues and set(lues) == {"success"}]


def juger(arbre: str, depot: str, lire: Callable[[str], dict]) -> tuple[list[str], str]:
    """(jobs épargnés, pourquoi). `lire` lève une exception sur une API illisible : tout joue."""
    artefacts = lire(f"repos/{depot}/actions/artifacts?name={marque(arbre)}&per_page=20").get("artifacts", [])
    passages = sorted({a["workflow_run"]["id"] for a in artefacts if a.get("workflow_run")}, reverse=True)
    for passage in passages:
        if not execution_recevable(lire(f"repos/{depot}/actions/runs/{passage}"), depot):
            continue
        epargnes = verts(lire(f"repos/{depot}/actions/runs/{passage}/jobs?filter=latest&per_page=100").get("jobs", []))
        if epargnes:
            return epargnes, f"déjà verts sur cet arbre dans l'exécution {passage}"
    return [], "aucune PR n'a jugé cet arbre vert"


def fautes_ci(texte: str, blocs: dict[str, str]) -> list[str]:
    """`ci.yml` tient la règle : ces jobs-là s'épargnent, eux seuls, et la nuit joue tout."""
    fautes = [f"{WORKFLOW} : {quoi}" for motif, quoi in (
        (r"^  schedule:\n    - cron: ", "aucun passage de nuit — les jobs épargnés ne se rejoueraient plus sur main (#755)"),
        (r"^  actions: read\b", "« actions: read » absent — ni l'arbre jugé ni les tests instables ne se liraient (#755)"),
    ) if not re.search(motif, texte, re.M)]
    for cle, nom in EPARGNES.items():
        bloc = blocs.get(cle, "")
        condition = f"    if: ${{{{ !cancelled() && !contains(fromJSON(needs.arbre.outputs.epargnes || '[]'), '{cle}') }}}}\n"
        for attendu, quoi in ((f"    name: {nom}\n", "son nom, celui que l'API rend"), ("    needs: arbre\n", "needs: arbre"),
                              (condition, condition.strip()), ("uses: ./.github/actions/consigner-instables\n", "consigner-instables")):
            if attendu not in bloc:
                fautes.append(f"{WORKFLOW} : job « {cle} » sans « {quoi} » (#755)")
    fautes += [f"{WORKFLOW} : job « {cle} » épargné sans être dans EPARGNES (#755)" for cle, bloc in blocs.items()
               if "outputs.epargnes ||" in bloc and cle not in EPARGNES]
    return fautes


def principal(env: dict, arbre: str, lire: Callable[[str], dict]) -> dict[str, str]:
    epargnes, raison = [], "ce passage joue tout"
    if passage_eligible(env):
        try:
            epargnes, raison = juger(arbre, env["GITHUB_REPOSITORY"], lire)
        except api_github.ILLISIBLE as e:
            epargnes, raison = [], f"INCONNU ({type(e).__name__} : {e}) — tout joue"
    print(f"Arbre {arbre[:12]} : {', '.join(epargnes) or 'aucun job'} épargné — {raison}")
    return {"arbre": arbre, "epargnes": json.dumps(epargnes)}


def autotest() -> bool:
    depot, tous = "x/y", list(EPARGNES)
    run = {"path": WORKFLOW, "event": "pull_request", "head_repository": {"full_name": depot}}
    jobs = [{"name": n, "conclusion": "success"} for n in EPARGNES.values()]
    push = {"GITHUB_EVENT_NAME": "push", "GITHUB_REF": "refs/heads/main", "GITHUB_RUN_ATTEMPT": "1", "GITHUB_REPOSITORY": depot}

    def rendu(env=push, execution=run, les_jobs=jobs, marques=(7,)) -> list[str]:
        def lire(chemin: str) -> dict:
            if "/artifacts?" in chemin:
                assert chemin.count("name=arbre-juge-abc&") == 1, chemin
                return {"artifacts": [{"workflow_run": {"id": i}} for i in marques]}
            return {"jobs": les_jobs} if "/jobs?" in chemin else execution
        return json.loads(principal(env, "abc", lire)["epargnes"])

    def illisible(_: str) -> dict:
        raise OSError("403")

    cas = {
        "la PR a tout jugé vert": (rendu(), tous),
        "une PR ne s'épargne rien": (rendu({**push, "GITHUB_EVENT_NAME": "pull_request"}), []),
        "la nuit joue tout": (rendu({**push, "GITHUB_EVENT_NAME": "schedule"}), []),
        "une relance joue tout": (rendu({**push, "GITHUB_RUN_ATTEMPT": "2"}), []),
        "une autre branche joue tout": (rendu({**push, "GITHUB_REF": "refs/heads/x"}), []),
        "arbre jamais jugé": (rendu(marques=()), []),
        "marque d'un autre dépôt": (rendu(execution={**run, "head_repository": {"full_name": "z/y"}}), []),
        "marque d'un autre workflow": (rendu(execution={**run, "path": ".github/workflows/x.yml"}), []),
        "un job rouge joue seul": (rendu(les_jobs=[{**jobs[0], "conclusion": "failure"}, *jobs[1:]]), tous[1:]),
        "un job sauté n'est pas vert": (rendu(les_jobs=[{**jobs[0], "conclusion": "skipped"}, *jobs[1:]]), tous[1:]),
        "un job absent joue": (rendu(les_jobs=jobs[1:]), tous[1:]),
        "un job en cours joue": (rendu(les_jobs=[{**jobs[0], "conclusion": None}, *jobs[1:]]), tous[1:]),
        "API illisible : tout joue": (json.loads(principal(push, "abc", illisible)["epargnes"]), []),
    }
    entete = "on:\n  schedule:\n    - cron: \"1 2 * * *\"\npermissions:\n  actions: read\n"
    blocs = {c: f"    name: {n}\n    needs: arbre\n    if: ${{{{ !cancelled() && !contains(fromJSON(needs.arbre.outputs.epargnes || '[]'), "
                f"'{c}') }}}}\n    steps:\n      - uses: ./.github/actions/consigner-instables\n" for c, n in EPARGNES.items()}
    un = tous[0]
    cas |= {f"règle : {nom}": (len(fautes_ci(texte, b)), attendu) for nom, texte, b, attendu in (
        ("conforme", entete, blocs, 0),
        ("sans passage de nuit", entete.replace("schedule", "push"), blocs, 1),
        ("sans actions: read", entete.replace("actions", "contents"), blocs, 1),
        ("job renommé", entete, {**blocs, un: blocs[un].replace("name: ", "name: X ")}, 1),
        ("condition d'un autre job", entete, {**blocs, un: blocs[un].replace(f"'{un}'", "'autre'")}, 1),
        ("sauté aussi si le job « arbre » échoue", entete, {**blocs, un: blocs[un].replace("!cancelled() && ", "")}, 1),
        ("test instable non consigné", entete, {**blocs, un: blocs[un].replace("consigner", "taire")}, 1),
        ("un autre job épargné", entete, {**blocs, "build": blocs[un]}, 1),
    )}
    for nom, (obtenu, attendu) in cas.items():
        if obtenu != attendu:
            print(f"❌ {nom} : {obtenu} (attendu {attendu})")
    return all(o == a for o, a in cas.values())


if __name__ == "__main__":
    if sys.argv[1:] == ["--autotest"]:
        bon = autotest()
        print("✅ deja_juge : autotest" if bon else "❌ deja_juge : autotest en échec")
        sys.exit(0 if bon else 1)
    juge = subprocess.run(["git", "rev-parse", "HEAD^{tree}"], capture_output=True, text=True, check=True).stdout.strip()
    with pathlib.Path(os.environ["GITHUB_OUTPUT"]).open("a", encoding="utf-8") as sortie:
        sortie.writelines(f"{cle}={valeur}\n" for cle, valeur in principal(dict(os.environ), juge, api_github.lire).items())
