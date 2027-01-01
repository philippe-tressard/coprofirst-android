#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La CONCORDANCE quotidienne avec coprofirst (#30 ; standards/09 §8, règle 2 : ce qu'un
client dérive du serveur se surveille chaque jour), comme `scripts/concordance.py` de
l'iOS. Elle ne lit que ce que coprofirst PUBLIE — les pièces jointes de ses releases et
`GET /config` des installations —, jamais son source (coprofirst-ios#237).

Deux verdicts, jamais confondus :

1. `--plancher` (défaut) — l'ÉCART AU PLANCHER, ROUGE (sortie 1) si :
   - une pièce de `contrat/` diffère de la release au plancher (`importer-contrat.sh
     --verifier`) : un fichier retouché à la main ;
   - une installation connue (`INSTALLATIONS` de `contrat/plancher.env`) SERT un contrat
     sous celui du plancher : l'app ne l'ouvrirait plus. Le plancher se MESURE ;
   - une porte LOGICIELLE vit (`sertLeLogiciel`) et une installation sert un logiciel sous celui
     du plancher : le build la jugerait morte à tort (#631). Sans porte, aucun effet.
2. `--montee` — une release publiée au-dessus du plancher : une INFORMATION (sortie 3),
   jamais un rouge. Le rapport dit ce que monter le plancher demanderait : la version du
   contrat, les routes que l'app appelle et qui disparaîtraient, les fichiers générés
   qui changeraient, les clés des tables et des constantes publiées au-dessus du plancher
   (que les générateurs liront quand il montera ; jusqu'à sa montée, ils tiennent leurs
   valeurs : la règle de #169) ;
   et si les installations connues servent déjà ce contrat. Sortie 0
   si la dernière release EST le plancher ; sortie 4 si, au-dessus, elle n'apporte RIEN (#863) :
   même contrat et les quatre listes vides — la prouver demande un contrat lisible, des générateurs
   qui tournent et aucune installation muette, sinon INCONNU.

3. `--branches` (#340) — les branches distantes de CE dépôt sans PR ouverte, hors `main` : une
   branche oubliée après sa fusion (la suppression à la fusion n'agit que depuis son réglage).
   Une information du résumé, jamais un rouge (sortie 0) ; une liste illisible, INCONNU.

4. `--jumeaux` (#534) — ce que ce dépôt et coprofirst-ios écrivent chacun à l'identique
   (`jumeaux_ios.py`, la seule liste) : ROUGE (sortie 1) sur une divergence non déclarée.

5. `--vitrine` (#600) — chaque copie embarquée de la vitrine contre ce que coprofirst.fr SERT
   (`vitrine_servie.py`) : ROUGE (sortie 1) dès que l'app y lirait autre chose ; ni une capture,
   ni un lien, ni la version du site, qu'elle ne lit pas (#622, #726).

Une release, une pièce ou une installation illisible : INCONNU (sortie 2), jamais vert.

   `--release vX.Y.Z` vise une release précise plutôt que la dernière (une montée
   qui s'arrête sous la dernière, parce qu'une installation ne la sert pas encore).

Usage : concordance.py [--plancher | --montee [--release vX.Y.Z] | --branches | --jumeaux | --vitrine | --autotest]
                       [--rapport FICHIER.md] [--simuler-ecart]
"""

from __future__ import annotations

import argparse
import json
import os
import pathlib
import re
import shlex
import subprocess
import sys
import tempfile
import urllib.request

RACINE = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
import jumeaux_ios  # noqa: E402
import vitrine_servie  # noqa: E402
DEPOT = "philippe-tressard/coprofirst"
PIECES = ("openapi.json", "tables-clients.json", "constantes-clients.json", "glossaire.json")
ROUGE, INCONNU, INFORMATION, RIEN = 1, 2, 3, 4
VERBES = ("get", "post", "patch", "put", "delete")


class Illisible(Exception):
    pass


def version(texte: str | None) -> tuple[int, int, int] | None:
    m = re.fullmatch(r"\s*v?(\d+)\.(\d+)\.(\d+)\s*", texte or "")
    return tuple(int(x) for x in m.groups()) if m else None


def lire_env(chemin: pathlib.Path) -> dict[str, str]:
    """Les clés de `plancher.env`, comme bash les lit (une valeur entre guillemets, sans eux)."""
    valeurs = {}
    for ligne in chemin.read_text(encoding="utf-8").splitlines():
        if "=" in ligne and not ligne.lstrip().startswith("#"):
            cle, valeur = ligne.split("=", 1)
            valeurs[cle.strip()] = " ".join(shlex.split(valeur))
    return valeurs


def _parcourir(contrat: dict):
    """(nom généré, `VERBE /chemin`, noms des paramètres) de chaque opération du contrat."""
    for chemin, verbes in contrat.get("paths", {}).items():
        for verbe, op in verbes.items():
            if verbe in VERBES and "operationId" in op:
                morceaux = [m for m in re.split(r"[^A-Za-z0-9]+", op["operationId"]) if m]
                nom = morceaux[0] + "".join(m[:1].upper() + m[1:] for m in morceaux[1:])
                yield nom, f"{verbe.upper()} {chemin}", tuple(p.get("name") for p in op.get("parameters", []))


def operations(contrat: dict) -> dict[str, str]:
    """Chaque opération du contrat : son nom généré (`postAuthLogin`) → `VERBE /chemin`."""
    return {nom: route for nom, route, _ in _parcourir(contrat)}


def parametres(contrat: dict) -> dict[str, tuple]:
    """Chaque opération : ses paramètres, dans l'ordre — ceux des fonctions générées."""
    return {nom: params for nom, _, params in _parcourir(contrat)}


def appelees(ops: dict[str, str], source: str) -> set[str]:
    """Les opérations que le code appelle, sous leurs trois formes générées (#290 : un appel à
    `…RequestConfig(null)` cassait à la montée, sans que la concordance le voie)."""
    return {nom for nom in ops if re.search(rf"\b{nom}(RequestConfig|WithHttpInfo)?\(", source)}


# Le code qui appelle le client généré : le téléphone, la montre et ce qu'ils partagent.
SOURCES = ("app/src/main/java", "montre/src/main/java", "partage/src/main/kotlin", "partage-android/src/main/kotlin")


def source_de_l_app() -> str:
    return "\n".join(p.read_text(encoding="utf-8") for dossier in SOURCES
                     for p in sorted((RACINE / dossier).rglob("*.kt")))


# ── Le plancher ────────────────────────────────────────────────────────────────────


def ecarts_au_plancher(plancher: tuple, servis: dict[str, tuple | None]) -> tuple[list[str], list[str]]:
    """(rouges, inconnus) : une installation sous le plancher ; une installation illisible."""
    rouges = [f"{h} sert le contrat {'.'.join(map(str, v))}, sous le plancher {'.'.join(map(str, plancher))} : "
              "l'app ne l'ouvre plus" for h, v in servis.items() if v is not None and v < plancher]
    inconnus = [f"{h} : contrat servi illisible" for h, v in servis.items() if v is None]
    return rouges, inconnus


def portes_logicielles(source: str) -> int:
    """Les appels d'une porte LOGICIELLE (`installation.sertLeLogiciel(…)`) ; sa définition n'en est pas un."""
    return len(re.findall(r"\.sertLeLogiciel\(", source))


def ecarts_logiciel(plancher: tuple | None, servis: dict[str, tuple | None], portes: int) -> tuple[list[str], list[str]]:
    """(rouges, inconnus) du #631 : `VERSION_LOGICIELLE_PLANCHER` (le logiciel de la release du plancher) PEUT
    dépasser le logiciel qu'une installation sert — le plancher se mesure sur le CONTRAT, comme l'iOS. Sans
    porte logicielle, aucun effet. Avec une, le build la jugerait « atteinte par le plancher », donc morte, alors
    que l'installation ne sert pas encore ce logiciel : ROUGE tant que l'écart dure ; un logiciel servi
    illisible, INCONNU. Une porte se juge sur le logiciel servi le plus ancien, jamais sur `PLANCHER`."""
    if not portes:
        return [], []
    if plancher is None:
        return [], ["PLANCHER illisible : la porte logicielle ne se juge pas"]
    rouges = [f"{h} sert le logiciel {'.'.join(map(str, v))}, sous le logiciel du plancher {'.'.join(map(str, plancher))} : "
              f"{portes} porte(s) logicielle(s) seraient jugées mortes à tort (#631)"
              for h, v in servis.items() if v is not None and v < plancher]
    inconnus = [f"{h} : logiciel servi illisible, une porte logicielle ne se juge pas" for h, v in servis.items() if v is None]
    return rouges, inconnus


# Un agent nommé, générique : la passerelle des installations refuse celui de Python (403).
AGENT = "CoproFirst-Android-concordance"


def lire_servi(adresse: str) -> bytes | None:
    """Ce qu'une adresse sert, sans cache intermédiaire ; illisible : None."""
    requete = urllib.request.Request(adresse, headers={"User-Agent": AGENT, "Cache-Control": "no-cache"})
    try:
        with urllib.request.urlopen(requete, timeout=20) as reponse:
            return reponse.read()
    except OSError:
        return None


def config_servie(hote: str) -> dict:
    """`GET /config` d'une installation ; illisible : un dictionnaire vide."""
    lu = lire_servi(f"https://{hote}/api/config")
    try:
        config = json.loads(lu) if lu is not None else {}
    except ValueError:
        return {}
    return config if isinstance(config, dict) else {}


def contrat_servi(hote: str) -> tuple | None:
    return version(config_servie(hote).get("version_contrat"))


def verdict_plancher(simuler: bool) -> tuple[int, list[str]]:
    env = lire_env(RACINE / "contrat/plancher.env")
    contrat = json.loads((RACINE / "contrat/openapi.json").read_text(encoding="utf-8"))
    plancher = version(contrat.get("info", {}).get("version"))
    hotes = env.get("INSTALLATIONS", "").split()
    if plancher is None or not hotes:
        raise Illisible("contrat du dépôt ou INSTALLATIONS illisibles")
    lignes = [f"Plancher : coprofirst {env.get('PLANCHER')} — contrat {'.'.join(map(str, plancher))}.", ""]
    pieces = subprocess.run(["bash", "scripts/importer-contrat.sh", "--verifier"], cwd=RACINE,
                            capture_output=True, text=True)
    sortie = (pieces.stdout + pieces.stderr).strip()
    lignes.append(f"- Pièces de `contrat/` : {sortie or 'aucune sortie'}")
    configs = {h: config_servie(h) for h in hotes}
    servis = {h: version(c.get("version_contrat")) for h, c in configs.items()}
    logiciels = {h: version(c.get("version_logicielle")) for h, c in configs.items()}
    if simuler:
        servis[hotes[0]] = (0, 0, 0)
    rouges, inconnus = ecarts_au_plancher(plancher, servis)
    for h, v in servis.items():
        lignes.append(f"- {h} : contrat servi {'.'.join(map(str, v)) if v else 'illisible'}, "
                      f"logiciel servi {'.'.join(map(str, logiciels[h])) if logiciels[h] else 'illisible'}")
    portes = portes_logicielles(source_de_l_app())
    r, i = ecarts_logiciel(version(env.get("PLANCHER")), logiciels, portes)
    rouges, inconnus = rouges + r, inconnus + i
    lignes.append(f"- Portes logicielles : {portes} (plancher {env.get('PLANCHER')}, #631)")
    if pieces.returncode == ROUGE:
        rouges.append("une pièce de contrat/ diffère de la release au plancher")
    if pieces.returncode not in (0, ROUGE):
        inconnus.append("pièces de la release illisibles (gh ?)")
    lignes += ["", *(f"❌ {r}" for r in rouges), *(f"❓ {i}" for i in inconnus)]
    code = ROUGE if rouges else INCONNU if inconnus else 0
    lignes.append("✅ Aucun écart au plancher." if code == 0 else "")
    return code, lignes


# ── La montée ──────────────────────────────────────────────────────────────────────


def derniere_release() -> str:
    sortie = subprocess.run(["gh", "release", "view", "-R", DEPOT, "--json", "tagName", "-q", ".tagName"],
                            capture_output=True, text=True)
    if sortie.returncode != 0 or not version(sortie.stdout):
        raise Illisible("dernière release de coprofirst illisible (gh auth status ?)")
    return sortie.stdout.strip()


def telecharger(tag: str, dossier: pathlib.Path) -> None:
    for piece in PIECES:
        if subprocess.run(["gh", "release", "download", tag, "-R", DEPOT, "-p", piece, "-D", str(dossier)],
                          capture_output=True).returncode != 0:
            raise Illisible(f"{piece} de {tag} illisible")


EN_ECHEC = " en échec"


def generes(tables: pathlib.Path, constantes: pathlib.Path, sortie: pathlib.Path) -> dict[str, str]:
    """Ce que les générateurs de tables et de constantes produisent de ces pièces. Un générateur qui les
    refuse se nomme (`… en échec`) : deux silences égaux ne sont pas « aucun changement » (#863)."""
    de_tables = sorted((RACINE / "scripts").glob("generer_tables*.py")) + [RACINE / "scripts/generer_charte.py"]
    lances = [(s, tables) for s in de_tables] + [(RACINE / "scripts/generer_constantes.py", constantes)]
    echecs = {f"{script.name}{EN_ECHEC}": "" for script, pieces in lances if subprocess.run(
        [sys.executable, "-I", str(script), str(pieces), str(sortie)], capture_output=True).returncode != 0}
    return echecs | {str(f.relative_to(sortie)): f.read_text(encoding="utf-8").split("\n", 2)[-1]
                     for f in sorted(sortie.rglob("*.kt"))}


def fichiers_changes(avant: dict[str, str], apres: dict[str, str]) -> list[str]:
    """Les fichiers générés qui changeraient ; une comparaison qui ne prouverait rien est INCONNUE."""
    if not avant or not apres or any(nom.endswith(EN_ECHEC) for nom in avant):
        raise Illisible("les générateurs n'ont rien produit, ou refusent les pièces du plancher : la comparaison ne prouverait rien")
    return sorted(f for f in set(avant) | set(apres) if avant.get(f) != apres.get(f))


def cles_neuves(ancien: dict, neuf: dict, rubrique: str) -> list[str]:
    """Les clés d'une rubrique (`tables`, `constantes`) publiées au-dessus du plancher."""
    return sorted(set(neuf.get(rubrique, {})) - set(ancien.get(rubrique, {})))


def termes_changes(ancien: dict, neuf: dict) -> list[str]:
    """Les termes du glossaire (`termes`) neufs, retirés ou dont la traduction change."""
    a, n = ancien.get("termes", {}), neuf.get("termes", {})
    return [f"`{code}` : {a.get(code, {}).get('en', '—')} → {n.get(code, {}).get('en', '—')}"
            for code in sorted(set(a) | set(n)) if a.get(code, {}).get("en") != n.get(code, {}).get("en")
            or a.get(code, {}).get("fr") != n.get(code, {}).get("fr")]


def ce_que_monter_demande(ancien: dict, neuf: dict, source: str) -> list[str]:
    """Les routes que l'app appelle et que le nouveau contrat n'a plus, ou dont les paramètres
    changent (les fonctions générées changent de signature : un appel positionnel casse)."""
    avant, apres = operations(ancien), operations(neuf)
    pa, pn = parametres(ancien), parametres(neuf)
    appels = appelees(avant, source)
    return [f"{nom} ({avant[nom]}) disparaît" for nom in sorted(appels - set(apres))] + [
        f"{nom} ({avant[nom]}) : paramètres {list(pa[nom])} → {list(pn[nom])}"
        for nom in sorted(appels & set(apres)) if pa[nom] != pn[nom]]


def ce_qu_elle_apporte(plancher: tuple | None, cible: tuple | None, listes, servis: dict[str, tuple | None]) -> int:
    """Le code d'une release au-dessus du plancher (#863) : INFORMATION dès que le contrat bouge ou qu'une liste
    n'est pas vide ; RIEN si tout est prouvé vide ; INCONNU si le contrat ou une installation ne se lit pas."""
    if any(listes) or (cible is not None and cible != plancher):
        return INFORMATION
    return RIEN if cible is not None and servis and None not in servis.values() else INCONNU


def verdict_montee(release: str | None = None) -> tuple[int, list[str]]:
    env = lire_env(RACINE / "contrat/plancher.env")
    if release is not None and not version(release):
        raise Illisible(f"release illisible : {release}")
    tag = release or derniere_release()
    if version(tag) == version(env.get("PLANCHER")):
        return 0, [f"La release visée ({tag}) est le plancher : rien à monter."]
    with tempfile.TemporaryDirectory() as tmp:
        dossier = pathlib.Path(tmp)
        telecharger(tag, dossier)
        ancien = json.loads((RACINE / "contrat/openapi.json").read_text(encoding="utf-8"))
        neuf = json.loads((dossier / "openapi.json").read_text(encoding="utf-8"))
        cible = version(neuf.get("info", {}).get("version"))
        neuves = [f"`{fichier}` › `{cle}`" for fichier, rubrique in (("tables-clients.json", "tables"),
                                                                     ("constantes-clients.json", "constantes"))
                  for cle in cles_neuves(json.loads((RACINE / "contrat" / fichier).read_text(encoding="utf-8")),
                                         json.loads((dossier / fichier).read_text(encoding="utf-8")), rubrique)]
        termes = termes_changes(json.loads((RACINE / "contrat/glossaire.json").read_text(encoding="utf-8")),
                                json.loads((dossier / "glossaire.json").read_text(encoding="utf-8")))
        avant = generes(RACINE / "contrat/tables-clients.json", RACINE / "contrat/constantes-clients.json", dossier / "avant")
        apres = generes(dossier / "tables-clients.json", dossier / "constantes-clients.json", dossier / "apres")
    disparues = ce_que_monter_demande(ancien, neuf, source_de_l_app())
    changes = fichiers_changes(avant, apres)
    servis = {h: contrat_servi(h) for h in env.get("INSTALLATIONS", "").split()}
    lignes = [f"Release {tag} au-dessus du plancher {env.get('PLANCHER')} — contrat "
              f"{'.'.join(map(str, cible)) if cible else 'illisible'}.", "",
              "**Routes appelées par l'app qui disparaîtraient ou changeraient de paramètres** :", *(f"- {d}" for d in disparues or ["aucune"]), "",
              "**Fichiers générés qui changeraient** :", *(f"- `{c}`" for c in changes or ["aucun"]), "",
              "**Clés publiées au-dessus du plancher** (lues dès qu'il montera ; jusque-là, les générateurs tiennent leurs valeurs : la règle de #169) :",
              *(f"- {n}" for n in neuves or ["aucune"]), "",
              "**Termes du glossaire neufs ou changés** (values-en les suit au montage : `scripts/test_traductions.py`, #470) :",
              *(f"- {t}" for t in termes or ["aucun"]), "",
              "**Contrat servi par les installations connues** :"]
    lignes += [f"- {h} : {'.'.join(map(str, v)) if v else 'illisible'}" for h, v in servis.items()]
    code = ce_qu_elle_apporte(version(ancien.get("info", {}).get("version")), cible, (disparues, changes, neuves, termes), servis)
    if code == RIEN:
        return RIEN, [*lignes, "", f"✅ Rien à monter : {tag} n'apporte rien à l'app (même contrat, les quatre listes vides). "
                      "Le ticket « a-monter » se ferme ; il s'en ouvre un dès qu'une release bouge l'un ou l'autre (#863)."]
    if code == INCONNU:
        return INCONNU, [*lignes, "", "❓ INCONNU : les listes sont vides, mais le contrat de la release ou celui d'une installation ne se lit pas."]
    possible = cible is not None and all(v is not None and v >= cible for v in servis.values())
    lignes += ["", "➡️ Monter le plancher à cette release est possible (toutes les installations la servent)."
               if possible else "⏸ Pas encore : une installation connue sert un contrat plus ancien (ou illisible)."]
    return code, lignes


# ── Les branches sans PR (#340) ────────────────────────────────────────────────────

LIMITE_PR = 500


def branches_sans_pr(branches: list[str], tetes: set[str]) -> list[str]:
    """Les branches distantes, hors `main`, qu'aucune PR ouverte ne porte."""
    return sorted(b for b in branches if b != "main" and b not in tetes)


def verdict_branches(depot: str) -> tuple[int, list[str]]:
    branches = subprocess.run(["gh", "api", "--paginate", f"repos/{depot}/branches?per_page=100", "-q", ".[].name"],
                              capture_output=True, text=True)
    prs = subprocess.run(["gh", "pr", "list", "-R", depot, "--state", "open", "--limit", str(LIMITE_PR),
                          "--json", "headRefName", "-q", ".[].headRefName"], capture_output=True, text=True)
    noms = branches.stdout.split()
    # `main` absente de la liste : elle est illisible, jamais « aucune branche » (standards/04 §1).
    if branches.returncode != 0 or prs.returncode != 0 or "main" not in noms:
        raise Illisible("branches ou PR du dépôt illisibles (gh auth status ?)")
    tetes = set(prs.stdout.split())
    if len(prs.stdout.split()) >= LIMITE_PR:
        raise Illisible(f"{LIMITE_PR} PR ouvertes ou plus : la liste est tronquée")
    seules = branches_sans_pr(noms, tetes)
    return 0, [f"{len(seules)} branche(s) distante(s) sans PR ouverte, hors `main` (information, jamais un rouge) :",
               *(f"- `{b}`" for b in seules)]


def lire_github(depot: str, chemin: str, format_lu: str = "application/vnd.github.raw") -> str:
    """Une route `repos/<depot>/…` de GitHub (`contents/<fichier>` : sa branche par défaut), par `gh` :
    jamais un clone local."""
    try:
        lu = subprocess.run(["gh", "api", f"repos/{depot}/{chemin}", "-H", f"Accept: {format_lu}"],
                            capture_output=True, text=True, timeout=60)
    except (OSError, subprocess.TimeoutExpired) as e:
        raise Illisible(f"{depot}:{chemin} illisible ({type(e).__name__})") from e
    if lu.returncode != 0 or not lu.stdout.strip():
        raise Illisible(f"{depot}:{chemin} illisible (gh auth status ?)")
    return lu.stdout


def lire_ios(chemin: str) -> str:
    """Un fichier de la branche `main` de l'iOS (#534)."""
    return lire_github(jumeaux_ios.DEPOT_IOS, f"contents/{chemin}")


# ── Autotest : un écart posé exprès est vu, un cas zéro passe ───────────────────────


def autotest() -> int:
    plancher = (2, 0, 0)
    assert ecarts_au_plancher(plancher, {"a": (2, 0, 0), "b": (2, 1, 0)}) == ([], [])
    rouges, _ = ecarts_au_plancher(plancher, {"a": (1, 9, 9)})
    assert rouges and "a sert le contrat 1.9.9" in rouges[0]
    assert ecarts_au_plancher(plancher, {"a": None})[1]
    ancien = {"paths": {"/x": {"get": {"operationId": "get_x"}}, "/y": {"post": {"operationId": "post_y-z"}}}}
    neuf = {"paths": {"/x": {"get": {"operationId": "get_x"}}}}
    assert ce_que_monter_demande(ancien, neuf, "api { postYZ(corps) }") == ["postYZ (POST /y) disparaît"]
    assert ce_que_monter_demande(ancien, ancien, "api { postYZ(corps) }") == []
    parametre = {"paths": {"/x": {"get": {"operationId": "get_x", "parameters": [{"name": "du"}]}}}}
    assert ce_que_monter_demande(neuf, parametre, "api.getXRequestConfig(null)") == ["getX (GET /x) : paramètres [] → ['du']"]
    assert ce_que_monter_demande(neuf, neuf, "api.getXWithHttpInfo()") == []
    assert version("v3.103.0") == (3, 103, 0) and version("x") is None
    assert cles_neuves({"tables": {"a": 1}}, {"tables": {"a": 1, "b": 2}}, "tables") == ["b"]
    assert cles_neuves({"tables": {"a": 1}}, {"tables": {"a": 1}}, "tables") == []
    # Ce qu'une release au-dessus du plancher apporte (#863) : rien ne se dit que prouvé.
    rien, sert = ([], [], [], []), {"a": (2, 0, 0)}
    assert ce_qu_elle_apporte(plancher, plancher, rien, sert) == RIEN
    assert ce_qu_elle_apporte(plancher, (2, 1, 0), rien, sert) == INFORMATION   # le contrat bouge
    for i in range(4):   # une liste, n'importe laquelle, n'est plus vide
        assert ce_qu_elle_apporte(plancher, plancher, [["x"] if j == i else [] for j in range(4)], sert) == INFORMATION
    assert ce_qu_elle_apporte(plancher, plancher, rien, {"a": (2, 0, 0), "b": None}) == INCONNU   # une installation muette
    assert ce_qu_elle_apporte(plancher, plancher, rien, {}) == INCONNU and ce_qu_elle_apporte(plancher, None, rien, sert) == INCONNU
    assert ce_qu_elle_apporte(plancher, (2, 1, 0), rien, {"a": None}) == INFORMATION   # ce qu'elle apporte se dit quand même
    with tempfile.TemporaryDirectory() as tmp:   # des pièces que les générateurs refusent : nommés, jamais un silence
        vide = pathlib.Path(tmp, "vide.json")
        vide.write_text("{}", encoding="utf-8")
        refus = generes(vide, vide, pathlib.Path(tmp, "sortie"))
    assert refus and all(nom.endswith(EN_ECHEC) for nom in refus)
    bon = {"T.kt": "a"}
    for avant, apres in ((refus, refus), (refus, bon), ({}, bon), (bon, {})):   # deux refus égaux ne disent pas « aucun changement »
        try:
            fichiers_changes(avant, apres)
            raise AssertionError("une comparaison sans preuve doit être INCONNUE")
        except Illisible:
            pass
    assert fichiers_changes(bon, bon) == [] and fichiers_changes(bon, {"T.kt": "b"}) == ["T.kt"]
    assert fichiers_changes(bon, bon | refus) == sorted(refus)   # la release refusée par un générateur se dit, le ticket reste
    logiciel = (4, 5, 0)
    assert ecarts_logiciel(logiciel, {"a": (4, 3, 3)}, 0) == ([], [])   # aucune porte : aucun effet
    rouges, _ = ecarts_logiciel(logiciel, {"a": (4, 3, 3), "b": (4, 9, 1)}, 1)
    assert len(rouges) == 1 and "a sert le logiciel 4.3.3" in rouges[0]
    assert ecarts_logiciel(logiciel, {"a": (4, 5, 0)}, 2) == ([], [])
    assert ecarts_logiciel(logiciel, {"a": None}, 1)[1] and ecarts_logiciel(None, {"a": (4, 5, 0)}, 1)[1]
    assert portes_logicielles("fun sertLeLogiciel(v: V) = 1") == 0 and portes_logicielles("i.sertLeLogiciel(P)") == 1
    assert branches_sans_pr(["main", "x", "y"], {"y"}) == ["x"]
    assert branches_sans_pr(["main"], set()) == []
    jumeaux_ios.autotest()
    vitrine_servie.autotest()
    print("✅ autotest : un écart posé exprès est vu, un cas zéro passe")
    return 0


def main(argv: list[str]) -> int:
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    mode = p.add_mutually_exclusive_group()
    mode.add_argument("--plancher", action="store_true")
    mode.add_argument("--montee", action="store_true")
    mode.add_argument("--branches", action="store_true")
    mode.add_argument("--jumeaux", action="store_true")
    mode.add_argument("--vitrine", action="store_true")
    mode.add_argument("--autotest", action="store_true")
    p.add_argument("--release", help="la release visée par --montee (défaut : la dernière)")
    p.add_argument("--rapport", type=pathlib.Path)
    p.add_argument("--simuler-ecart", action="store_true")
    args = p.parse_args(argv)
    if args.autotest:
        return autotest()
    try:
        if args.jumeaux:
            code, lignes = jumeaux_ios.verdict(RACINE, lire_ios)
        elif args.vitrine:
            code, lignes = vitrine_servie.verdict(RACINE, lire_servi)
        elif args.branches:
            code, lignes = verdict_branches(os.environ.get("GITHUB_REPOSITORY", "philippe-tressard/coprofirst-android"))
        else:
            code, lignes = verdict_montee(args.release) if args.montee else verdict_plancher(args.simuler_ecart)
    except (Illisible, OSError, ValueError, KeyError) as e:
        code, lignes = INCONNU, [f"❓ INCONNU : {e}"]
    titre = "Jumeaux de l'iOS" if args.jumeaux else "Vitrine servie" if args.vitrine else "Branches sans PR ouverte" if args.branches else "Montée possible" if args.montee else "Écart au plancher"
    texte = "\n".join(["## " + titre, "", *lignes, ""])
    print(texte)
    if args.rapport:
        args.rapport.write_text(texte, encoding="utf-8")
    return code


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
