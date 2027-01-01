#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les tickets de la CI (`scripts/signaler_ci.py`), sur un dépôt simulé : création, complément,
silence par cause (coprofirst-ios#841), rapports de l'essai et jamais du dépôt (#745), course de deux jobs, étiquette absente, panne de `gh`, cas zéro."""

from __future__ import annotations

import json
import pathlib
import subprocess
import sys
import tempfile
from contextlib import contextmanager
from datetime import datetime, timedelta, timezone

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # `python3 -I` ne l'y met pas
import causes_ci  # noqa: E402
from signaler_ci import (  # noqa: E402
    A_MONTER, LIMITE, TITRE_A_MONTER, TITRE_PLANCHER, concordance, corps_rouge, decider_concordance,
    doit_signaler, geste, les_siens, signaler, titre_rouge)

class DepotSimule:
    """Un dépôt GitHub en mémoire, joué par `gh` : tickets, étiquettes, et les pannes à éprouver.

    Comme GitHub, il date chaque écriture à son `horloge`, en garde l'auteur, et tout commentaire,
    même écrit à la main, change la dernière modification du ticket."""

    def __init__(self, tickets=(), etiquettes=("bug", "priorité haute"), cache_au_premier=False, panne=False,
                 creation_perdue=False, liste_en_retard=False, histoire_illisible=False):
        self.tickets = [dict(t, commentaires=list(t.get("commentaires", []))) for t in tickets]
        self.horloge = datetime(2026, 11, 24, 12, tzinfo=timezone.utc)
        self.histoire_illisible = histoire_illisible
        self.etiquettes = set(etiquettes)
        self.cache_au_premier = cache_au_premier  # course : la 1re liste ne voit pas le ticket d'un autre job
        self.panne, self.creation_perdue, self.gestes = panne, creation_perdue, []
        # La liste de GitHub en retard sur l'écriture (26/11/2026, #396) : un ticket créé pendant le
        # passage n'y paraît pas encore ; lu par son numéro, il existe.
        self.liste_en_retard, self.crees = liste_en_retard, set()

    def ecrire(self, ticket: dict, corps: str, auteur: str) -> None:
        le = self.horloge.strftime("%Y-%m-%dT%H:%M:%SZ")
        ticket["commentaires"].append({"body": corps, "author": {"login": auteur}, "createdAt": le})
        ticket["updatedAt"] = le

    def __call__(self, args: list[str]) -> str:
        self.gestes.append(args[:2])
        if self.panne:
            raise subprocess.CalledProcessError(1, "gh")

        def option(nom):
            return args[args.index(nom) + 1] if nom in args else None

        if args[:2] == ["issue", "list"]:
            vus = [t for t in self.tickets if t["state"] == "open"
                   and (option("--label") is None or option("--label") in [e["name"] for e in t["labels"]])]
            if self.cache_au_premier:
                self.cache_au_premier, vus = False, []
            if self.liste_en_retard:
                vus = [t for t in vus if t["number"] not in self.crees]
            return json.dumps(vus)
        if args[:2] == ["issue", "create"]:
            noms = [args[i + 1] for i, a in enumerate(args) if a == "--label"]
            if any(n not in self.etiquettes for n in noms):
                raise subprocess.CalledProcessError(1, "gh")
            numero = max([t["number"] for t in self.tickets], default=0) + 1
            self.crees.add(numero)
            if not self.creation_perdue:
                self.tickets.append({"number": numero, "title": option("--title"), "state": "open",
                                     "body": option("--body"), "author": {"login": "app/github-actions"},
                                     **dict.fromkeys(("createdAt", "updatedAt"), self.horloge.strftime("%Y-%m-%dT%H:%M:%SZ")),
                                     "labels": [{"name": n} for n in noms], "commentaires": []})
            return f"https://github.com/o/d/issues/{numero}\n"
        if args[:2] == ["label", "list"]:
            return json.dumps([{"name": n} for n in sorted(self.etiquettes)])
        if args[:2] == ["label", "create"]:
            self.etiquettes.add(args[2])
            return ""
        ticket = next((t for t in self.tickets if str(t["number"]) == args[2]), None)
        if ticket is None:
            raise subprocess.CalledProcessError(1, "gh")  # « Could not resolve to an issue »
        if args[:2] == ["issue", "view"]:
            if "comments" in option("--json"):
                if self.histoire_illisible:
                    raise subprocess.CalledProcessError(1, "gh")
                return json.dumps({**{c: ticket.get(c) for c in ("author", "body", "createdAt")}, "comments": ticket["commentaires"]})
            return json.dumps({"number": ticket["number"], "title": ticket["title"],
                               "state": ticket["state"].upper(), "labels": ticket["labels"]})
        if args[:2] == ["issue", "comment"]:
            self.ecrire(ticket, option("--body"), "github-actions")
        elif args[:2] == ["issue", "edit"]:
            ticket["body"] = option("--body")
        elif args[:2] == ["issue", "close"]:
            ticket["state"] = "closed"
            if option("--comment"):
                self.ecrire(ticket, option("--comment"), "github-actions")
        return ""

    def ouverts(self, titre: str) -> list[dict]:
        return [t for t in self.tickets if t["state"] == "open" and t["title"] == titre]


def etapes(sorties: dict[str, str] = {}, **issues: str) -> str:
    """Le contexte `steps` de GitHub, tel que l'alerte le reçoit ; `sorties` : celles des étapes tombées."""
    return json.dumps({nom: {"outcome": issue, "conclusion": issue, "outputs": sorties if issue == "failure" else {}}
                       for nom, issue in issues.items()})


@contextmanager
def dossier_de(rapports: dict[str, str]):
    """Un dossier à l'essai, avec ces rapports de tests et eux seuls : ceux du dépôt disent le dernier passage du poste."""
    with tempfile.TemporaryDirectory() as dossier:
        for chemin, xml in rapports.items():
            fichier = pathlib.Path(dossier, chemin)
            fichier.parent.mkdir(parents=True)
            fichier.write_text(xml, encoding="utf-8")
        yield pathlib.Path(dossier)


def junit(*noms: str) -> str:
    """Un rapport : un test vert, et ceux-ci tombés."""
    return ("<testsuite><testcase classname='f.A' name='vert'/>"
            + "".join(f"<testcase classname='f.A' name='{n}'><failure>x</failure></testcase>" for n in noms) + "</testsuite>")


def rouge(env: dict, etat: str, gh, t: datetime, rapports: dict[str, str] = {}) -> int:
    """`signaler`, sur les rapports de l'essai : aucun par défaut."""
    with dossier_de(rapports) as racine:
        return signaler(env, etat, gh, t, racine)


def silence_par_cause(env: dict, t: datetime) -> list[str]:
    """coprofirst-ios#841 : 12 h de silence pour une MÊME cause, depuis son dernier signalement."""
    rates = []

    def ecritures(nom: str, attendu: int, *passages, **pannes) -> None:
        """Chaque passage : (heures depuis t, environnement du job) ou (heures, "à la main", texte)."""
        d = DepotSimule(**pannes)
        for heures, quoi, *texte in passages:
            d.horloge = t + timedelta(hours=heures)
            if quoi == "à la main":
                d.ecrire(d.tickets[0], texte[0], "une-personne")
            else:
                rouge(quoi, "failure", d, d.horloge)
        vues = len(d.tickets) + sum(c["author"]["login"] == "github-actions" for x in d.tickets for c in x["commentaires"])
        if vues != attendu:
            rates.append(nom)
            print(f"❌ {nom} : {vues} écriture(s) de l'alerte (attendu {attendu})")

    lint = dict(env, ETAPES=etapes(copie="success", lint="failure"))
    ecritures("deux causes en une heure", 2, (0, env), (1, lint))
    ecritures("deux jobs, la même étape", 2, (0, env), (0, dict(env, GITHUB_JOB="interface")))
    ecritures("deux variantes d'une matrice", 2, (0, dict(env, VARIANTE="python")), (0, dict(env, VARIANTE="actions")))
    ecritures("la même cause deux fois en une heure", 1, (0, env), (1, env))
    ecritures("la même cause, 13 h après", 2, (0, env), (13, env))
    ecritures("un commentaire à la main ne prolonge rien", 2, (0, env), (11, "à la main", "Cause trouvée."), (13, env))
    ecritures("une autre cause ne prolonge pas la première", 3, (0, env), (11, lint), (13, env))
    ecritures("une cause déjà dite, après une autre", 2, (0, env), (1, lint), (2, env))
    def tombe(*noms: str, **sorties: str) -> dict:
        return dict(env, ETAPES=etapes(sorties, copie="success", **dict.fromkeys(noms, "failure")))

    ecritures("deux étapes tombées, dont une neuve", 2, (0, tombe("a")), (1, tombe("a", "b")), (2, tombe("b")))
    ecritures("la même étape, un autre contrôle dedans", 2, (0, tombe("a", cause="x.py")), (1, tombe("a", cause="y.py")))
    # Un serveur distant en panne fait tomber une étape puis une autre : c'est la même cause.
    ecritures("panne distante sur trois étapes", 1, *((h, tombe(e, panne="oui")) for h, e in enumerate("abc")))
    ecritures("un écart pendant la panne", 2, (0, tombe("a", panne="oui")), (1, tombe("a", panne="oui", ecart="oui")))
    ecritures("panne, puis écart de la même étape", 2, (0, tombe("a", panne="oui")), (1, tombe("a")))
    ecritures("une marque recopiée à la main ne tait rien", 2, (0, lint),
              (1, "à la main", causes_ci.marque("build / gradle")), (2, env))
    ecritures("cause illisible : chaque rouge s'écrit", 2, (0, dict(env, ETAPES="")), (1, dict(env, ETAPES="")))
    ecritures("histoire du ticket illisible : le rouge s'écrit", 2, (0, env), (1, env), histoire_illisible=True)
    return rates


def lecture_des_causes(env: dict) -> list[str]:
    rates = []

    def lit(nom: str, attendu, rapports: dict[str, str] = {}, **autre) -> None:
        with dossier_de(rapports) as racine:
            try:
                obtenu = causes_ci.causes({**env, **autre}, racine)
            except causes_ci.CauseIllisible:
                obtenu = "illisible"
        if obtenu != attendu:
            rates.append(nom)
            print(f"❌ {nom} : {obtenu!r} (attendu {attendu!r})")

    unitaires, interface = "app/build/test-results/testDebugUnitTest/TEST-a.xml", "app/build/outputs/androidTest-results/connected/TEST-a.xml"
    lit("sans rapport : l'étape", ["build / gradle"])
    lit("tests verts : l'étape", ["build / gradle"], {interface: junit()})
    lit("un test tombé", ["build / f.A.b"], {interface: junit("b")})
    lit("deux tests, deux modules", ["build / f.A.b", "build / f.A.c"], {unitaires: junit("c"), interface: junit("b")})
    lit("panne d'ensemble : une seule cause", ["build / plus de 20 tests"], {interface: junit(*(f"t{n}" for n in range(21)))})
    lit("rapport tronqué", "illisible", {interface: "<testsuite>"})
    lit("étape coupée par le délai du job", ["build / tests (coupée)"], ETAPES=etapes(copie="success", tests="cancelled", bilan="skipped"))
    lit("une étape précise sa cause", ["build / verdict / vitrine=1"],
        ETAPES=etapes(verdict="failure", sorties={"cause": "vitrine=1"}))
    lit("deux étapes en échec", ["build / attendus", "build / verdict"], ETAPES=etapes(verdict="failure", attendus="failure"))
    lit("aucune étape en échec", "illisible", ETAPES=etapes(copie="success"))
    for forme, texte in (("vides", ""), ("pas du JSON", "{"), ("une liste", "[]"), ("aucune tombée", "{}")):
        lit(f"étapes {forme}", "illisible", ETAPES=texte)
    lit("étapes absentes", "illisible", ETAPES=None)
    lit("job inconnu", "illisible", GITHUB_JOB="")
    return rates


def autotest() -> int:
    rates = []

    def cas(nom, obtenu, attendu):
        if obtenu != attendu:
            rates.append(nom)
            print(f"❌ {nom} : {obtenu!r} (attendu {attendu!r})")

    t = datetime(2026, 11, 24, 12, tzinfo=timezone.utc)  # l'horloge est figée (standards/04 §11)
    ancien = {"number": 7, "title": titre_rouge("CI"), "state": "open", "updatedAt": "2026-11-23T06:00:00Z",
              "createdAt": "2026-11-23T06:00:00Z", "author": {"login": "app/github-actions"}, "body": "", "labels": []}
    # Quand signaler : jamais une PR ni une autre branche.
    cas("push sur main", doit_signaler("push", "refs/heads/main")[0], True)
    cas("passage planifié", doit_signaler("schedule", "refs/heads/main")[0], True)
    cas("lancé à la main sur main", doit_signaler("workflow_dispatch", "refs/heads/main")[0], True)
    cas("PR", doit_signaler("pull_request", "refs/pull/3/merge")[0], False)
    cas("lancé à la main sur une branche", doit_signaler("workflow_dispatch", "refs/heads/x")[0], False)
    cas("push sur une branche", doit_signaler("push", "refs/heads/claude/x")[0], False)
    # Le geste : créer, compléter ; le titre exact et l'étiquette reconnaissent.
    cas("aucun ticket (cas zéro)", geste([], "commenter"), ("creer", None))
    cas("ticket d'hier", geste([ancien], "commenter"), ("commenter", 7))
    cas("remplacer", geste([ancien], "remplacer"), ("remplacer", 7))
    cas("étiqueté a-monter par erreur, autre titre",
        les_siens([dict(ancien, labels=[{"name": "a-monter"}])], TITRE_A_MONTER, "a-monter"), [])
    cas("bon titre, sans l'étiquette", les_siens([dict(ancien, title=TITRE_A_MONTER)], TITRE_A_MONTER, "a-monter"), [])
    cas("concordance : écart", decider_concordance("1", "0"), ("tenir", "rien"))
    cas("concordance : vert et montée", decider_concordance("0", "3"), ("fermer", "tenir"))
    cas("concordance : une release au-dessus qui n'apporte rien", decider_concordance("0", "4"), ("fermer", "fermer"))
    cas("concordance : écart, et une release qui n'apporte rien", decider_concordance("1", "4"), ("tenir", "fermer"))
    for inconnu in ("2", ""):   # le plancher INCONNU ne ferme rien, a-monter compris (#863)
        cas(f"concordance : plancher « {inconnu} », rien à monter : rien ne se ferme", decider_concordance(inconnu, "4"), ("rien", "rien"))
    cas("concordance : INCONNU ne touche à rien", decider_concordance("2", "2"), ("rien", "rien"))
    cas("concordance : un pas sans code est INCONNU", decider_concordance("", ""), ("rien", "rien"))

    env = {"GITHUB_REPOSITORY": "o/d", "GITHUB_WORKFLOW": "CI", "GITHUB_EVENT_NAME": "push", "GITHUB_JOB": "build",
           "GITHUB_REF": "refs/heads/main", "GITHUB_RUN_ID": "42", "GITHUB_SHA": "abcdef0123",
           "ETAPES": etapes(copie="success", gradle="failure", bilan="skipped")}
    # --signaler, sur un dépôt simulé.
    d = DepotSimule()
    cas("rouge de main : un ticket ouvert", (rouge(env, "failure", d, t), len(d.ouverts(titre_rouge("CI")))), (0, 1))
    cas("son corps cite le passage", "/o/d/actions/runs/42" in d.ouverts(titre_rouge("CI"))[0]["body"], True)
    cas("annulation : dite comme telle", "annulé" in corps_rouge(env, "cancelled", []), True)
    d = DepotSimule()
    rouge(env, "failure", d, t, {"app/build/test-results/testDebugUnitTest/TEST-a.xml": junit("b")})
    cas("le ticket nomme le test tombé des rapports donnés, et lui seul",
        [ligne for ligne in d.tickets[0]["body"].splitlines() if ligne.startswith("- ")], ["- `build / f.A.b`"])
    d = DepotSimule([ancien])
    rouge(env, "failure", d, t)
    cas("ticket ouvert hier : complété, pas doublé",
        (len(d.ouverts(titre_rouge("CI"))), len(d.tickets[0]["commentaires"])), (1, 1))
    rates += silence_par_cause(env, t) + lecture_des_causes(env)
    d = DepotSimule()
    cas("PR : aucun geste sur le dépôt", (rouge(dict(env, GITHUB_EVENT_NAME="pull_request",
                                                     GITHUB_REF="refs/pull/3/merge"), "failure", d, t), d.gestes), (0, []))
    d = DepotSimule([ancien], cache_au_premier=True)
    rouge(env, "failure", d, t)
    cas("course de deux jobs : un seul ticket reste ouvert, et le rouge du doublon s'y dit",
        ([x["number"] for x in d.ouverts(titre_rouge("CI"))], len(d.tickets[0]["commentaires"])), ([7], 1))
    d = DepotSimule(etiquettes=())
    cas("étiquettes absentes : le ticket part sans elles",
        (rouge(env, "failure", d, t), len(d.ouverts(titre_rouge("CI")))), (0, 1))
    cas("gh en panne : sortie 1, jamais un faux succès", rouge(env, "failure", DepotSimule(panne=True), t), 1)
    cas("dépôt inconnu : sortie 1", rouge({}, "failure", DepotSimule(), t), 1)
    plein = DepotSimule([dict(ancien, number=n, title=f"t{n}") for n in range(1, LIMITE + 1)])
    cas("liste pleine : INCONNU, sortie 1", rouge(env, "failure", plein, t), 1)

    # --concordance : l'écart, le vert, la montée (#344).
    with tempfile.TemporaryDirectory() as dossier:
        rp, rm = pathlib.Path(dossier, "plancher.md"), pathlib.Path(dossier, "montee.md")
        rp.write_text("## Écart au plancher\n", encoding="utf-8")
        rm.write_text("## Montée possible\nRelease v9.9.9\n", encoding="utf-8")
        d = DepotSimule(etiquettes=())
        cas("montée : ouverte une fois, étiquette créée",
            (concordance(env, "0", "3", rp, rm, d), len(d.ouverts(TITRE_A_MONTER)), "a-monter" in d.etiquettes),
            (0, 1, True))
        rm.write_text("## Montée possible\nRelease v9.9.10\n", encoding="utf-8")
        concordance(env, "0", "3", rp, rm, d)
        a_monter = d.ouverts(TITRE_A_MONTER)
        cas("montée suivante : le même ticket, corps tenu à jour",
            (len(a_monter), "v9.9.10" in a_monter[0]["body"], a_monter[0]["commentaires"]), (1, True, []))
        cas("écart : ouvert", (concordance(env, "1", "0", rp, rm, d), len(d.ouverts(TITRE_PLANCHER))), (0, 1))
        concordance(env, "1", "0", rp, rm, d)
        cas("écart suivant : complété", [len(x["commentaires"]) for x in d.ouverts(TITRE_PLANCHER)], [1])
        cas("INCONNU : rien ne se ferme", (concordance(env, "2", "0", rp, rm, d), len(d.ouverts(TITRE_PLANCHER))), (0, 1))
        cas("vert : l'écart se ferme, a-monter reste",
            (concordance(env, "0", "0", rp, rm, d), len(d.ouverts(TITRE_PLANCHER)), len(d.ouverts(TITRE_A_MONTER))),
            (0, 0, 1))
        # Une release au-dessus qui n'apporte rien (#863) : aucun ticket ne la tient, et seul le sien se ferme.
        d = DepotSimule([dict(ancien, number=3, title=TITRE_A_MONTER, labels=[{"name": "a-monter"}]),
                         dict(ancien, number=4, title=TITRE_A_MONTER),
                         dict(ancien, number=5, title="Le stock d'un consommable", labels=[{"name": "a-monter"}])],
                        etiquettes=("a-monter",))
        cas("montée INCONNUE : a-monter reste", (concordance(env, "0", "2", rp, rm, d), d.tickets[0]["state"]), (0, "open"))
        rm.write_text("## Montée possible\nRelease v9.9.11 : rien à monter.\n", encoding="utf-8")
        cas("rien à monter : a-monter se ferme, lui seul, en disant pourquoi",
            (concordance(env, "0", "4", rp, rm, d), [x["number"] for x in d.tickets if x["state"] == "open"],
             ["v9.9.11 : rien à monter" in c["body"] and "/runs/42" in c["body"] for c in d.tickets[0]["commentaires"]]),
            (0, [4, 5], [True]))
        cas("rien à monter, aucun ticket (cas zéro) : rien ne s'ouvre", (concordance(env, "0", "4", rp, rm, d), len(d.tickets)), (0, 3))
        cas("la release suivante apporte : un ticket se rouvre",
            (concordance(env, "0", "3", rp, rm, d), [x["number"] for x in les_siens([x for x in d.tickets if x["state"] == "open"],
                                                                                   TITRE_A_MONTER, "a-monter")]), (0, [6]))
        cas("rien à monter, gh en panne : sortie 1", concordance(env, "0", "4", rp, rm, DepotSimule(panne=True)), 1)
        d = DepotSimule(etiquettes=("a-monter",), liste_en_retard=True)
        cas("montée, liste en retard sur la création : le ticket se prouve par son numéro (#396)",
            (concordance(env, "0", "3", rp, rm, d), len(d.ouverts(TITRE_A_MONTER))), (0, 1))
        d = DepotSimule([dict(ancien, number=3, title=TITRE_A_MONTER, labels=[{"name": "a-monter"}]),
                         dict(ancien, number=4, title=TITRE_A_MONTER, labels=[{"name": "a-monter"}])],
                        etiquettes=("a-monter",))
        cas("montée, deux tickets a-monter ouverts : sortie 1 (garde-fou)", concordance(env, "0", "3", rp, rm, d), 1)
        cas("montée sans ticket produit : sortie 1 (garde-fou)",
            concordance(env, "0", "3", rp, rm, DepotSimule(creation_perdue=True)), 1)
        cas("montée, gh en panne : sortie 1", concordance(env, "0", "3", rp, rm, DepotSimule(panne=True)), 1)
    print("✅ signaler_ci : tickets et silence par cause" if not rates else f"❌ signaler_ci : {len(rates)} cas en échec")
    return 0 if not rates else 1


if __name__ == "__main__":
    sys.exit(autotest())
