#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le test d'interface tombé se rejoue seul, une fois, et cela s'écrit (#755).

Décision de Philippe, 27/12/2026. Un test instable faisait relancer toute la suite, à la main, une
demi-heure plus tard. `arreter_emulateur.py` appelle `rejouer` sur l'émulateur encore démarré : le ou les
tests tombés, et eux seuls. Passés, le job est vert et chaque test se CONSIGNE ; tombés encore, il reste rouge.

Ne se rejoue pas, et reste rouge :
- plus de `REJOUABLES` tests tombés, ou une instrumentation tombée : ce n'est plus un test instable ;
- un test déjà consigné `SEUIL - 1` fois en `JOURS` jours : à sa troisième chute il se répare ;
- un registre illisible (sans jeton, API muette) : le compte est INCONNU, donc rien ne se rejoue.

Le registre : un artefact `instable-<Classe>.<méthode>` par test, gardé `JOURS` jours, qui porte le rapport
de la chute. Il se dépose par l'action `consigner-instables`, et se compte par l'API. Un échec que le
rejeu ne lève pas n'y entre pas : c'est un vrai rouge.

Usage : rejeu_instable.py --noms    (les tests consignés par ce job, pour GITHUB_OUTPUT)
        rejeu_instable.py --autotest
"""

from __future__ import annotations

import contextlib
import io
import os
import pathlib
import re
import shutil
import sys
import tempfile
import time
import urllib.parse
from collections.abc import Callable
from datetime import datetime, timedelta, timezone

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # `python3 -I` ne l'y met pas
import api_github  # noqa: E402
import bilan_tests_interface as rapports  # noqa: E402

REJOUABLES, SEUIL, JOURS = 2, 3, 14
CONSIGNES = pathlib.Path("build/instables")
#: Ce que les tests rendent à la CI (l'aperçu de la tuile) : Gradle vide ce dossier à chaque passage.
SORTIES = "connected_android_test_additional_output"
CLASSES = "-Pandroid.testInstrumentationRunnerArguments.class="
#: Un nom qui se redonne tel quel à l'exécuteur : pas de test paramétré (`t[0]`).
NOM = re.compile(r"[\w$]+(?:\.[\w$]+)+")


def tombes(dossier: pathlib.Path, depuis: float) -> list[str] | None:
    """Les tests tombés (« Classe.méthode ») ; None si ce n'est pas l'affaire de tests isolés."""
    lus, illisibles = rapports.rapports(dossier, depuis)
    noms = {f"{c.get('classname')}.{c.get('name')}" for r in lus.values() for c in r.iter("testcase")
            if rapports.en_echec(c) is not None}
    if illisibles or not 0 < len(noms) <= REJOUABLES or any(n.endswith("." + rapports.RUN_TOMBE) for n in noms):
        return None
    return sorted(noms) if all(NOM.fullmatch(n) for n in noms) else None


def commande_du_rejeu(commande: list[str], tests: list[str]) -> list[str]:
    """La même commande, réduite à ces tests : la sélection d'un échantillon (tablette) est remplacée."""
    choix = ",".join("#".join(t.rsplit(".", 1)) for t in tests)
    return [a for a in commande if not a.startswith(CLASSES)] + [CLASSES + choix]


def chutes(test: str, depot: str, lire: Callable[[str], dict], maintenant: datetime) -> int:
    nom = urllib.parse.quote(f"instable-{test}", safe="")
    artefacts = lire(f"repos/{depot}/actions/artifacts?name={nom}&per_page=100")["artifacts"]
    return sum(maintenant - datetime.fromisoformat(a["created_at"].replace("Z", "+00:00")) < timedelta(days=JOURS)
               for a in artefacts)


def refus(tests: list[str] | None, env: dict, lire: Callable[[str], dict], maintenant: datetime) -> str | None:
    """Pourquoi ces tests ne se rejouent pas ; None s'ils se rejouent."""
    if tests is None:
        return f"plus de {REJOUABLES} tests tombés, ou une suite interrompue"
    if not env.get("GH_TOKEN") or not env.get("GITHUB_REPOSITORY"):
        return "registre des tests instables INCONNU (ni jeton ni dépôt)"
    try:
        comptes = {t: chutes(t, env["GITHUB_REPOSITORY"], lire, maintenant) for t in tests}
    except api_github.ILLISIBLE as e:
        return f"registre des tests instables INCONNU ({type(e).__name__} : {e})"
    uses = [f"{t} ({n + 1}e chute en {JOURS} jours)" for t, n in comptes.items() if n >= SEUIL - 1]
    return f"à réparer, plus à rejouer : {', '.join(uses)}" if uses else None


def consigner(tests: list[str], premier: pathlib.Path, env: dict) -> None:
    for test in tests:
        shutil.copytree(premier, CONSIGNES / f"instable-{test}", dirs_exist_ok=True)
        print(f"::warning::{test} : tombé, puis passé seul au rejeu — consigné, à réparer à la {SEUIL}e chute en {JOURS} jours (#755)")
    if env.get("GITHUB_STEP_SUMMARY"):
        with open(env["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as resume:
            resume.write("### Tests instables, passés au rejeu\n" + "".join(f"- `{t}`\n" for t in tests) + "\n")


def rendre_les_sorties(gardees: pathlib.Path, sorties: pathlib.Path) -> None:
    """Ce que le premier passage avait rendu, et que le rejeu d'un seul test n'a pas réécrit."""
    for fichier in gardees.rglob("*"):
        cible = sorties / fichier.relative_to(gardees)
        if fichier.is_file() and not cible.exists():
            cible.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(fichier, cible)


def rejouer(commande: list[str], dossier: pathlib.Path, depuis: float, jouer: Callable[[list[str]], int],
            env: dict, lire: Callable[[str], dict] | None = None) -> bool:
    """Vrai si les tests tombés de `dossier` passent, rejoués seuls. Le premier rapport se range à côté."""
    tests = tombes(dossier, depuis)
    motif = refus(tests, env, lire or (lambda chemin: api_github.lire(chemin, env)), datetime.now(timezone.utc))
    if motif:
        print(f"rejeu du test tombé : non — {motif}")
        return False
    print(f"::group::Rejeu, une fois, de {', '.join(tests)} (#755)")
    premier = dossier.parent.parent / rapports.PREMIER_PASSAGE
    shutil.rmtree(premier, ignore_errors=True)
    shutil.move(dossier, premier)
    sorties, gardees = (premier.parent / d for d in (SORTIES, SORTIES + "_premier"))
    shutil.rmtree(gardees, ignore_errors=True)
    if sorties.is_dir():
        shutil.copytree(sorties, gardees)
    debut = time.time() - 2
    code = jouer(commande_du_rejeu(commande, tests))
    rendre_les_sorties(gardees, sorties)
    verdict, motifs = rapports.juger(dossier, debut)
    lus, _ = rapports.rapports(dossier, debut)
    joues = {f"{c.get('classname')}.{c.get('name')}" for r in lus.values() for c in r.iter("testcase") if c.find("skipped") is None}
    print("::endgroup::")
    if code or verdict != rapports.OK or joues != set(tests):
        print(f"::error::rejeu du test tombé : encore rouge — {'; '.join(motifs)}")
        return False
    consigner(tests, premier, env)
    return True


def noms() -> list[str]:
    """`un=` et `deux=` : les dossiers à déposer, un artefact par test (`consigner-instables`)."""
    trouves = sorted(d.name for d in CONSIGNES.glob("instable-*")) if CONSIGNES.is_dir() else []
    return [f"{cle}={nom}" for cle, nom in zip(("un", "deux"), trouves + ["", ""])]


def autotest() -> bool:
    env = {"GH_TOKEN": "x", "GITHUB_REPOSITORY": "x/y"}
    maintenant = datetime.now(timezone.utc)
    rates: list[str] = []

    def cas(nom: str, obtenu, attendu) -> None:
        if obtenu != attendu:
            rates.append(nom)
            print(f"❌ {nom} : {obtenu!r} (attendu {attendu!r})")

    def rapport(tests: dict[str, bool]) -> str:
        return "<testsuites><testsuite>" + "".join(
            f'<testcase classname="{n.rsplit(".", 1)[0]}" name="{n.rsplit(".", 1)[1]}">{"" if vert else "<failure>x</failure>"}</testcase>'
            for n, vert in tests.items()) + "</testsuite></testsuites>"

    def registre(ages: list[int]) -> Callable[[str], dict]:
        dates = [(maintenant - timedelta(days=j, hours=1)).isoformat().replace("+00:00", "Z") for j in ages]
        return lambda _: {"artifacts": [{"created_at": d} for d in dates]}

    def muet(_: str) -> dict:
        raise OSError("502")

    def essai(premier: dict[str, bool], second: dict[str, bool] | None, *, code=0, lire=registre([]), env=env):
        """(rejeu passé, commande rejouée, tests consignés)."""
        with tempfile.TemporaryDirectory() as d, contextlib.chdir(d), contextlib.redirect_stdout(io.StringIO()):
            dossier = pathlib.Path("app/build/outputs/androidTest-results/connected")
            jouees: list[list[str]] = []

            def ecrire(tests: dict[str, bool]) -> None:
                (dossier / "debug").mkdir(parents=True, exist_ok=True)
                (dossier / "debug/TEST-x.xml").write_text(rapport(tests), encoding="utf-8")

            def jouer(commande: list[str]) -> int:
                jouees.append(commande)
                if second is not None:
                    ecrire(second)
                return code
            ecrire(premier)
            commande = ["./gradlew", ":app:connectedDebugAndroidTest", CLASSES + "a.T,a.U"]
            passe = rejouer(commande, dossier, 0, jouer, env, lire)
            return passe, jouees, [li.split("=", 1)[1] for li in noms() if not li.endswith("=")]

    with tempfile.TemporaryDirectory() as d:
        avant, apres = pathlib.Path(d) / "avant", pathlib.Path(d) / "apres"
        for fichier, texte in ((avant / "x/tuile.png", "un"), (avant / "x/t.png", "un"), (apres / "x/t.png", "deux")):
            fichier.parent.mkdir(parents=True, exist_ok=True)
            fichier.write_text(texte, encoding="utf-8")
        rendre_les_sorties(avant, apres)
        rendre_les_sorties(pathlib.Path(d) / "absent", apres)
        cas("les sorties du premier passage restent, sauf celles du rejeu",
            {f.name: f.read_text(encoding="utf-8") for f in (apres / "x").iterdir()}, {"tuile.png": "un", "t.png": "deux"})
    rejouee = [["./gradlew", ":app:connectedDebugAndroidTest", CLASSES + "a.T#t"]]
    un = {"a.T.t": False, "a.T.u": True}
    cas("un test tombé, passé au rejeu", essai(un, {"a.T.t": True}), (True, rejouee, ["instable-a.T.t"]))
    cas("tombé encore : rouge, pas consigné", essai(un, {"a.T.t": False}, code=1), (False, rejouee, []))
    cas("Gradle tombé au rejeu", essai(un, {"a.T.t": True}, code=1), (False, rejouee, []))
    cas("rejeu sans rapport", essai(un, None), (False, rejouee, []))
    cas("le rejeu joue un autre test", essai(un, {"a.T.u": True}), (False, rejouee, []))
    cas("deux tests", essai({"a.T.t": False, "b.V.v": False}, {"a.T.t": True, "b.V.v": True})[2], ["instable-a.T.t", "instable-b.V.v"])
    cas("trois tests : rien ne se rejoue", essai({"a.T.t": False, "a.T.u": False, "a.T.v": False}, {}), (False, [], []))
    cas("instrumentation tombée", essai({"android-test.testRunFailed": False}, {}), (False, [], []))
    cas("test paramétré", essai({"a.T.t[0]": False}, {}), (False, [], []))
    cas("deuxième chute : rejouée", essai(un, {"a.T.t": True}, lire=registre([3]))[0], True)
    cas("troisième chute : bloquante", essai(un, {"a.T.t": True}, lire=registre([3, 9])), (False, [], []))
    cas("chutes de plus de 14 jours : oubliées", essai(un, {"a.T.t": True}, lire=registre([15, 20]))[0], True)
    cas("registre illisible", essai(un, {"a.T.t": True}, lire=muet), (False, [], []))
    cas("sans jeton", essai(un, {"a.T.t": True}, env={}), (False, [], []))
    print("✅ rejeu_instable : autotest" if not rates else f"❌ rejeu_instable : {len(rates)} cas en échec")
    return not rates


if __name__ == "__main__":
    if sys.argv[1:] == ["--autotest"]:
        sys.exit(0 if autotest() else 1)
    if sys.argv[1:] == ["--noms"]:
        print("\n".join(noms()))
        sys.exit(0)
    print("usage : rejeu_instable.py --noms | --autotest", file=sys.stderr)
    sys.exit(2)
