#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les TICKETS de la CI : un résultat a un destinataire (`standards/07` §1 et §1 bis).

Une seule écriture des tickets, `tenir` : ouvrir un ticket, ou compléter celui qui est ouvert
sous le MÊME titre (et la même étiquette, quand elle est nommée) — jamais deux tickets pour un
même sujet. Deux usages, éprouvés par `scripts/test_signaler_ci.py` :

- `--signaler --etat ÉTAT` (#345) — le DERNIER pas de chaque job de chaque workflow, sous la
  garde `(failure() || cancelled()) && github.event_name != 'pull_request'`
  (`scripts/verifier_ci.py` refuse un job qui ne l'a pas). Un rouge, ou une annulation (un job
  coupé par son délai finit CANCELLED, #315), d'un push sur `main`, d'un passage planifié ou
  d'un lancement à la main sur `main` ouvre « CI rouge : <workflow> », ou le complète. Une MÊME
  cause (job et test, ou étape : `scripts/causes_ci.py`) se tait `DELAI_HEURES` après son dernier
  signalement ; une autre cause, ou une cause illisible, s'écrit tout de suite (`standards/07` §3,
  coprofirst-ios#841). Une PR ou une autre branche : rien, le rouge se voit sur la PR. Le
  ticket se ferme à la main, avec le passage revenu au vert qui le prouve.
- `--concordance PLANCHER MONTEE RAPPORT_PLANCHER RAPPORT_MONTEE` — les tickets de la
  concordance quotidienne, d'après les codes de `scripts/concordance.py` (0 rien, 1 écart,
  2 INCONNU, 3 montée possible, 4 une release au-dessus qui n'apporte rien) : un écart au plancher ouvre ou complète le sien, un vert le
  ferme ; une montée possible (#344, comme l'iOS) ouvre UNE fois le ticket `a-monter`, puis en
  remplace le corps — une information tenue à jour, jamais un rouge ; il se ferme seul quand la
  dernière release n'apporte rien (#863), à la main quand le plancher monte. Sortie 1 si la montée n'a ni produit ni trouvé son ticket. Un
  INCONNU ne touche à aucun ticket : il rougit le job, et l'alerte de `--signaler` le porte.

Deux jobs qui rougissent à la même seconde peuvent créer chacun le ticket : après une
création, la liste est relue, les doublons se ferment sur le plus ancien, et chacun y dit son rouge.

Réécrit d'après le comportement de `scripts/signaler-echec-ci.py` de coprofirst-site (licence
AGPL-3.0-or-later, sans la permission des magasins) : rien n'en est recopié.
"""

from __future__ import annotations

import json
import os
import pathlib
import subprocess
import sys
from collections.abc import Callable
from datetime import datetime, timedelta, timezone

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # `python3 -I` ne l'y met pas
import causes_ci  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
DELAI_HEURES = 12
LIMITE = 500  # une liste pleine est INCONNUE : un ticket au-delà échapperait au dédoublonnage
ETIQUETTES_ROUGE = ("bug", "priorité haute")
TITRE_PLANCHER = "Concordance avec CoproFirst : écart au plancher"
# Le ticket de la montée, son titre et son étiquette À L'IDENTIQUE de l'iOS (coprofirst-ios) :
# il se reconnaît au titre ET à l'étiquette (un ticket étiqueté par erreur n'est pas le sien).
TITRE_A_MONTER = "CoproFirst : une version publiée au-dessus du plancher de l'app"
A_MONTER = ("a-monter", "0E8A16", "Une version de coprofirst publiée au-dessus du plancher de l'app (#20)")


class Illisible(Exception):
    pass


# ── Les décisions (pures) ──────────────────────────────────────────────────────────


def titre_rouge(workflow: str) -> str:
    return f"CI rouge : {workflow}"


def doit_signaler(evenement: str, ref: str) -> tuple[bool, str]:
    """Un passage planifié, ou un push ou un lancement à la main sur `main` ; jamais une PR."""
    if evenement == "schedule" or (evenement in ("push", "workflow_dispatch") and ref == "refs/heads/main"):
        return True, f"{evenement} sur {ref}"
    return False, f"{evenement} sur {ref} : le rouge se voit là où l'on travaille, aucun ticket"


def les_siens(ouverts: list[dict], titre: str, etiquette: str | None = None) -> list[dict]:
    """Les tickets ouverts qui portent CE titre (et l'étiquette nommée), du plus ancien au plus récent."""
    return sorted((t for t in ouverts if t.get("title") == titre
                   and (etiquette is None or etiquette in [e.get("name") for e in t.get("labels", [])])),
                  key=lambda t: t["number"])


def geste(siens: list[dict], mode: str) -> tuple[str, int | None]:
    """("creer", None) | ("commenter" ou "remplacer", n).

    mode : « commenter » (un rouge s'ajoute au fil) ou « remplacer » (le corps est l'état du jour)."""
    return (mode, siens[0]["number"]) if siens else ("creer", None)


def decider_concordance(plancher: str, montee: str) -> tuple[str, str]:
    """(geste du ticket d'écart, geste du ticket a-monter). Un INCONNU (2, ou un code vide) ne
    touche à rien : ce qui n'a pas pu être comparé n'est pas un vert, et ne ferme rien."""
    ecart = {"1": "tenir", "0": "fermer"}.get(plancher, "rien")
    if montee == "4":   # rien à monter : une fermeture se prouve, un plancher INCONNU ne ferme rien (#863)
        return ecart, "rien" if ecart == "rien" else "fermer"
    return ecart, "tenir" if montee == "3" else "rien"


# ── Les gestes (gh injecté : le vrai en CI, un dépôt simulé dans l'autotest) ─────


def gh_reel(args: list[str]) -> str:
    return subprocess.run(["gh", *args], capture_output=True, text=True, check=True, timeout=60).stdout


def lister(gh, depot: str, etiquette: str | None = None) -> list[dict]:
    args = ["issue", "list", "-R", depot, "--state", "open", "--limit", str(LIMITE),
            "--json", "number,title,labels"]
    tickets = json.loads(gh(args + (["--label", etiquette] if etiquette else [])))
    if not isinstance(tickets, list) or len(tickets) >= LIMITE:
        raise Illisible(f"liste des tickets ouverts illisible ou pleine ({LIMITE}) : le dédoublonnage ne se prouverait pas")
    return tickets


def numero_de(url: str) -> int:
    try:
        return int(url.strip().rstrip("/").rsplit("/", 1)[1])
    except (IndexError, ValueError) as e:
        raise Illisible(f"numéro du ticket créé illisible : {url!r}") from e


def deja_dit(gh, depot: str, numero: int, causes: list[str], maintenant: datetime) -> bool:
    """TOUTES ces causes ont été signalées sur ce ticket depuis moins de `DELAI_HEURES`. Une histoire
    illisible ne prouve aucun signalement : le rouge s'écrit."""
    try:
        ticket = json.loads(gh(["issue", "view", str(numero), "-R", depot, "--json", "author,body,createdAt,comments"]))
        return bool(causes) and causes_ci.deja_dites(ticket, causes, maintenant, timedelta(hours=DELAI_HEURES)) == causes
    except (AttributeError, KeyError, TypeError, ValueError, subprocess.SubprocessError) as e:
        print(f"::warning::signaler_ci : histoire du ticket #{numero} illisible ({e}), le rouge s'écrit")
        return False


def tenir(gh, depot: str, titre: str, corps: str, *, mode: str, etiquettes: tuple[str, ...] = (),
          filtre: str | None = None, tait: Callable[[int], bool] = lambda _: False) -> int:
    """LA fonction qui ouvre ou complète un ticket. Rend son numéro. `tait(numéro)` : ce ticket le dit déjà."""
    action, numero = geste(les_siens(lister(gh, depot, filtre), titre, filtre), mode)
    if numero is not None and tait(numero):
        print(f"ticket #{numero} : même cause signalée il y a moins de {DELAI_HEURES} h, rien de plus")
        return numero
    if action == "commenter":
        gh(["issue", "comment", str(numero), "-R", depot, "--body", corps])
        print(f"ticket #{numero} complété")
        return numero
    if action == "remplacer":
        gh(["issue", "edit", str(numero), "-R", depot, "--body", corps])
        print(f"ticket #{numero} tenu à jour")
        return numero
    base = ["issue", "create", "-R", depot, "--title", titre, "--body", corps]
    try:
        numero = numero_de(gh(base + [a for e in etiquettes for a in ("--label", e)]))
    except subprocess.CalledProcessError:
        if filtre:
            raise  # l'étiquette EST la reconnaissance du ticket : sans elle, il ne serait jamais retrouvé
        numero = numero_de(gh(base))  # une étiquette renommée ne tait pas l'alerte
    siens = les_siens(lister(gh, depot, filtre), titre, filtre)
    for doublon in siens[1:]:
        gh(["issue", "close", str(doublon["number"]), "-R", depot, "--reason", "not planned",
            "--comment", f"Doublon de #{siens[0]['number']} (deux jobs ont rougi ensemble)."])
    garde = siens[0]["number"] if siens else numero
    if garde != numero and mode == "commenter":
        gh(["issue", "comment", str(garde), "-R", depot, "--body", corps])  # le rouge du doublon fermé
    print(f"ticket #{garde} ouvert")
    return garde


def seul_ouvert(gh, depot: str, numero: int, titre: str, etiquette: str) -> bool:
    """Le ticket `numero` est ouvert, sous ce titre et cette étiquette, et aucun AUTRE ne l'est.

    Il se relit par son numéro, jamais par la liste : celle-ci peut ne pas montrer encore un ticket
    créé une seconde plus tôt (26/11/2026, #396 — le garde-fou rougissait sur un ticket bien ouvert).
    La liste ne sert qu'à voir un second ticket, plus ancien, donc déjà listé."""
    vu = json.loads(gh(["issue", "view", str(numero), "-R", depot, "--json", "number,title,state,labels"]))
    if not isinstance(vu, dict):
        raise Illisible(f"ticket #{numero} illisible")
    le_sien = (vu.get("state") == "OPEN" and vu.get("title") == titre
               and etiquette in [e.get("name") for e in vu.get("labels", [])])
    autres = [x for x in les_siens(lister(gh, depot, etiquette), titre, etiquette) if x["number"] != numero]
    return le_sien and not autres


def fermer(gh, depot: str, titre: str, commentaire: str, filtre: str | None = None) -> None:
    for t in les_siens(lister(gh, depot, filtre), titre, filtre):
        gh(["issue", "close", str(t["number"]), "-R", depot, "--reason", "completed", "--comment", commentaire])
        print(f"ticket #{t['number']} fermé")


def assurer_etiquette(gh, depot: str, nom: str, couleur: str, description: str) -> None:
    """Créée si elle manque, à l'identique ; jamais modifiée si elle existe."""
    noms = [e.get("name") for e in json.loads(gh(["label", "list", "-R", depot, "--limit", "200", "--json", "name"]))]
    if nom not in noms:
        gh(["label", "create", nom, "-R", depot, "--color", couleur, "--description", description])
        print(f"étiquette « {nom} » créée")


def passage(env: dict) -> str:
    return (f"{env.get('GITHUB_SERVER_URL', 'https://github.com')}/{env.get('GITHUB_REPOSITORY', '?')}"
            f"/actions/runs/{env.get('GITHUB_RUN_ID', '?')}")


def corps_rouge(env: dict, etat: str, causes: list[str], illisible: str = "") -> str:
    """L'exécution courante, et elle seule (`standards/04` §8) ; ses causes, en clair puis en marque."""
    quoi = "annulé — un délai de job dépassé, ou une annulation à la main" if etat == "cancelled" else "en échec"
    return (f"Le job « {env.get('GITHUB_JOB', '?')} » du workflow « {env.get('GITHUB_WORKFLOW', '?')} » est {quoi} "
            f"({env.get('GITHUB_EVENT_NAME', '?')} sur {env.get('GITHUB_REF', '?')}, commit "
            f"{env.get('GITHUB_SHA', '?')[:7]}) : {passage(env)}\n\n"
            + "Cause :\n" + ("".join(f"- `{c}`\n" for c in causes) or f"- illisible ({illisible}) : signalé sans délai\n") + "\n"
            "Signalé par `scripts/signaler_ci.py --signaler`, le dernier pas de chaque job. Un rouge suivant "
            f"du même workflow s'ajoute ici ; la même cause se tait {DELAI_HEURES} h après son dernier signalement. "
            "Fermer à la main, avec le passage revenu au vert qui le prouve.\n\n" + "\n".join(map(causes_ci.marque, causes)))


def signaler(env: dict, etat: str, gh, maintenant: datetime, racine: pathlib.Path) -> int:
    """`racine` : où chercher les rapports de tests. Sans défaut : un essai lirait ceux du dépôt."""
    depot, workflow = env.get("GITHUB_REPOSITORY", ""), env.get("GITHUB_WORKFLOW", "")
    if not depot or not workflow:
        print("::error::signaler_ci : GITHUB_REPOSITORY ou GITHUB_WORKFLOW absent — rien n'a été signalé")
        return 1
    oui, raison = doit_signaler(env.get("GITHUB_EVENT_NAME", ""), env.get("GITHUB_REF", ""))
    if not oui:
        print(f"signaler_ci : {raison}")
        return 0
    causes, illisible = [], ""
    try:
        causes = causes_ci.causes(env, racine)
    except (OSError, causes_ci.CauseIllisible) as e:
        illisible = str(e)
    print(f"signaler_ci : {' ; '.join(causes) or 'cause illisible, ' + illisible}")
    try:
        tenir(gh, depot, titre_rouge(workflow), corps_rouge(env, etat, causes, illisible), mode="commenter",
              etiquettes=ETIQUETTES_ROUGE, tait=lambda numero: deja_dit(gh, depot, numero, causes, maintenant))
        return 0
    except (OSError, ValueError, Illisible, subprocess.SubprocessError) as e:
        print(f"::error::signaler_ci : le ticket n'a pas pu être ouvert ni complété ({e})")
        return 1


def concordance(env: dict, plancher: str, montee: str, rapport_plancher: pathlib.Path,
                rapport_montee: pathlib.Path, gh) -> int:
    depot = env.get("GITHUB_REPOSITORY", "")
    if not depot:
        print("::error::signaler_ci : GITHUB_REPOSITORY absent")
        return 1
    ecart, a_monter = decider_concordance(plancher, montee)
    print(f"plancher={plancher!r} montee={montee!r} → écart : {ecart}, a-monter : {a_monter}")
    try:
        if ecart == "tenir":
            corps = rapport_plancher.read_text(encoding="utf-8") + f"\nExécution : {passage(env)}\n"
            tenir(gh, depot, TITRE_PLANCHER, corps, mode="commenter")
        elif ecart == "fermer":
            fermer(gh, depot, TITRE_PLANCHER, f"Retour au vert : {passage(env)}")
        if a_monter == "tenir":
            assurer_etiquette(gh, depot, *A_MONTER)
            corps = rapport_montee.read_text(encoding="utf-8") + f"\nMis à jour par {passage(env)}\n"
            numero = tenir(gh, depot, TITRE_A_MONTER, corps, mode="remplacer",
                           etiquettes=(A_MONTER[0],), filtre=A_MONTER[0])
            # Le garde-fou de #344 : une montée possible a UN ticket, relu après coup.
            if not seul_ouvert(gh, depot, numero, TITRE_A_MONTER, A_MONTER[0]):
                print(f"::error::montée possible sans ticket « {A_MONTER[0]} » unique, relu après coup")
                return 1
        elif a_monter == "fermer":
            fermer(gh, depot, TITRE_A_MONTER, rapport_montee.read_text(encoding="utf-8") + f"\nFermé par {passage(env)}\n", A_MONTER[0])
        return 0
    except (OSError, ValueError, Illisible, subprocess.SubprocessError) as e:
        print(f"::error::signaler_ci : tickets de la concordance non tenus ({e})")
        return 1


def main(argv: list[str]) -> int:
    if len(argv) == 3 and argv[:2] == ["--signaler", "--etat"]:
        return signaler(dict(os.environ), argv[2], gh_reel, datetime.now(timezone.utc), RACINE)
    if len(argv) == 5 and argv[0] == "--concordance":
        return concordance(dict(os.environ), argv[1], argv[2], pathlib.Path(argv[3]), pathlib.Path(argv[4]), gh_reel)
    print("usage : signaler_ci.py --signaler --etat ÉTAT | --concordance PLANCHER MONTEE RAPPORT_PLANCHER "
          "RAPPORT_MONTEE", file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
