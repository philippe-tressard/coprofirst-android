#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'arrêt de l'émulateur de la CI, BORNÉ (#315).

`reactivecircus/android-emulator-runner` (v2.38.0) lance l'émulateur en arrière-plan, puis,
après le script, l'arrête par `adb emu kill` et rend la main quand ses processus ont lâché la
sortie du pas — sans délai. Le 23/11/2026, un émulateur a répondu « bye bye » sans s'arrêter :
qemu, netsimd et crashpad_handler ont tenu le pas jusqu'au `timeout-minutes` du job, et des
tests verts ont fini CANCELLED, 22 minutes plus tard.

Ce script s'intercale dans le script de l'émulateur, en UNE ligne (l'action s'arrête à la
première ligne en échec : une seconde ligne ne serait pas jouée sur des tests rouges) :

    script: python3 -I scripts/arreter_emulateur.py --borne 36 -- ./gradlew … :app:connectedDebugAndroidTest

Il joue la commande, garde son code, JUGE les rapports des tests (#477), puis arrête lui-même
l'émulateur. Le juge (`bilan_tests_interface.juger`) lit les rapports JUnit de chaque tâche
`:<module>:connected…AndroidTest` de la commande (`<module>/build/outputs/androidTest-results/
connected/`), écrits depuis le début de la commande : le code de Gradle ne fait pas foi — sur la
PR #476, une instrumentation tombée avant le premier test rendait 0. Aucun test joué, une
instrumentation tombée ou un test en échec : 1 ; aucune tâche reconnue, aucun rapport frais ou
un XML illisible : INCONNU (2), jamais 0. L'arrêt de l'émulateur se joue dans tous les cas : `adb emu kill` borné
(`BORNE_ADB`), une attente bornée de la fin de ses processus (`MOTIFS`, `DELAI`), puis SIGTERM,
puis SIGKILL après `GRACE`, et le serveur adb en dernier. En tout, moins d'une minute. Quand
l'action envoie ensuite son propre `adb emu kill`, il n'y a plus d'émulateur : adb répond
« device not found », l'action le journalise et rend la main. `scripts/verifier_ci.py` refuse
un émulateur dont le script ne passe pas par ici.

Un ou deux tests tombés se rejouent d'abord seuls, une fois, sur l'émulateur encore démarré
(`rejeu_instable.py`, #755) : passés, ils sont consignés et le job est vert.

Une suite qui dépasse sa borne (`--borne`, en minutes) est coupée ici, avant la limite du job : INCONNU (2),
dit en toutes lettres, sans juge ni rejeu (`borne_ci.py`, #844).

Sans rapport, l'annotation cite l'erreur que Gradle a donnée (`erreur_gradle.py`, #751).

Il ne tue qu'en CI (`GITHUB_ACTIONS=true`) : au poste partagé, un émulateur d'une autre
session porte les mêmes noms. Hors CI, seuls des motifs nommés (`--motifs`) se tuent — l'essai.

Non couvert : un échec AVANT le script (démarrage trop long) ; l'action arrête alors
l'émulateur elle-même, sans délai, et le `timeout-minutes` du job reste la borne.

Usage : arreter_emulateur.py [--borne MIN] [--motifs a,b] [--delai S] -- COMMANDE…
        arreter_emulateur.py --autotest   (un arrêt qui pend, simulé, coupé en temps borné ;
                                           le juge des rapports branché)
Sortie : celle de la commande, sinon celle du juge ; si un processus survit au SIGKILL, ou si
l'arrêt ne se vérifie pas, au moins 1 — jamais un vert sur un arrêt ou des tests non prouvés.
"""

from __future__ import annotations

import contextlib
import io
import os
import pathlib
import re
import select
import shlex
import signal
import subprocess
import sys
import tempfile
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))  # `python3 -I` ne l'y met pas
import bilan_tests_interface as rapports  # noqa: E402
import borne_ci  # noqa: E402
import erreur_gradle  # noqa: E402
import rejeu_instable  # noqa: E402

MOTIFS = ("qemu-system", "netsimd", "crashpad_handler", "emulator/emulator ")
SERIE = "emulator-5554"  # le port par défaut de l'action (`emulator-port`)
DELAI, GRACE, BORNE_ADB = 20, 5, 10
# Une tâche d'instrumentation de Gradle, et le dossier où elle écrit ses rapports JUnit.
TACHE = re.compile(r"^:([\w-]+):connected\w*AndroidTest$")
RAPPORTS = "{module}/build/outputs/androidTest-results/connected"


def juger_tests(commande: list[str], depuis: float, erreur: str | None = None) -> int:
    """Le verdict des rapports écrits par la commande (#477) : OK, REFUS ou INCONNU.
    `erreur` : ce que Gradle a dit en tombant, seule cause connue quand aucun rapport n'existe (#751)."""
    modules = [m.group(1) for m in map(TACHE.match, commande) if m]
    if not modules:
        print("::error::tests d'interface INCONNUS : aucune tâche :<module>:connected…AndroidTest dans la commande (#477)")
        return rapports.INCONNU
    pire = rapports.OK
    for module in modules:
        try:
            verdict, motifs = rapports.juger(pathlib.Path(RAPPORTS.format(module=module)), depuis)
        except OSError as e:  # l'arrêt de l'émulateur se joue quoi qu'il arrive
            verdict, motifs = rapports.INCONNU, [f"rapports illisibles ({e})"]
        if verdict == rapports.OK:
            print(f"tests d'interface de {module} : {motifs[0]}")
        else:
            etat = "REFUSÉS" if verdict == rapports.REFUS else "INCONNUS"
            if verdict == rapports.INCONNU and erreur:
                motifs = [f"{m} — Gradle s'est arrêté avant : {erreur}" for m in motifs]
            print("\n".join(f"::error::tests d'interface de {module} {etat} : {m}" for m in motifs))
        pire = rapports.REFUS if rapports.REFUS in (pire, verdict) else max(pire, verdict)
    return pire


def rejeu_passe(commande: list[str], depuis: float, jeton: str) -> bool:
    """Les tests tombés passent, rejoués seuls (#755) : une commande d'UN module, comme chaque job de la CI."""
    modules = [m.group(1) for m in map(TACHE.match, commande) if m]
    if len(modules) != 1:
        return False
    try:
        return rejeu_instable.rejouer(commande, pathlib.Path(RAPPORTS.format(module=modules[0])), depuis,
                                      lambda c: erreur_gradle.jouer(c, borne_ci.REJEU * 60)[0], {**os.environ, "GH_TOKEN": jeton})
    except OSError as e:  # l'arrêt de l'émulateur se joue quoi qu'il arrive
        print(f"rejeu du test tombé INCONNU ({e}) : le rouge reste")
        return False


def vivants(motifs) -> dict[int, str]:
    """Les processus dont la ligne de commande porte un motif (pgrep -f), sauf celui-ci."""
    trouves = {}
    for motif in motifs:
        r = subprocess.run(["pgrep", "-f", motif], capture_output=True, text=True, timeout=10)
        if r.returncode not in (0, 1):
            raise OSError(f"pgrep -f {motif} : sortie {r.returncode}")
        trouves.update({int(p): motif for p in r.stdout.split() if int(p) != os.getpid()})
    return trouves


def signaler_tous(pids, sig) -> None:
    for pid in pids:
        try:
            os.kill(pid, sig)
        except ProcessLookupError:
            pass


def attendre(motifs, secondes: float) -> dict[int, str]:
    fin = time.monotonic() + secondes
    restants = vivants(motifs)
    while restants and time.monotonic() < fin:
        time.sleep(0.5)
        restants = vivants(motifs)
    return restants


def borne(commande: list[str], secondes: float) -> None:
    try:
        subprocess.run(commande, timeout=secondes)
    except (OSError, subprocess.TimeoutExpired) as e:
        print(f"arrêt de l'émulateur : « {' '.join(commande)} » sans réponse ({e}), on poursuit")


def arreter(motifs, delai: float, grace: float, serie: str | None) -> tuple[list[str], list[str]]:
    """(forcés, survivants) : ce qu'il a fallu tuer, ce qui a survécu au SIGKILL."""
    if serie:
        borne(["adb", "-s", serie, "emu", "kill"], BORNE_ADB)
    restants = attendre(motifs, delai)
    forces = sorted(set(restants.values()))
    if restants:
        signaler_tous(restants, signal.SIGTERM)
        restants = attendre(motifs, grace)
        signaler_tous(restants, signal.SIGKILL)
        restants = attendre(motifs, 2)
        if serie:
            borne(["adb", "kill-server"], 5)
            borne(["pkill", "-KILL", "-x", "adb"], 5)
    return forces, sorted(set(restants.values()))


def principal(argv: list[str]) -> int:
    if "--" not in argv or argv.index("--") == len(argv) - 1:
        print("usage : arreter_emulateur.py [--borne MIN] [--motifs a,b] [--delai S] -- COMMANDE… | --autotest", file=sys.stderr)
        return 2
    options, commande = argv[:argv.index("--")], argv[argv.index("--") + 1:]
    motifs, delai, borne = None, DELAI, None
    while options:
        nom, valeur, options = options[0], options[1] if len(options) > 1 else "", options[2:]
        if nom == "--motifs" and valeur:
            motifs = tuple(valeur.split(","))
        elif nom == "--delai" and valeur.replace(".", "", 1).isdigit():
            delai = float(valeur)
        elif nom == "--borne" and valeur.replace(".", "", 1).isdigit():
            borne = float(valeur)
        else:
            print(f"option inconnue : {nom}", file=sys.stderr)
            return 2
    jeton = os.environ.pop("GH_TOKEN", "")  # le registre des tests instables se lit ici : Gradle n'en hérite pas
    debut_commande = time.time() - 2  # la granularité de l'horodatage des fichiers
    depart = time.monotonic()
    try:
        code, erreur = erreur_gradle.jouer(commande, borne and borne * 60)
    except OSError as e:
        print(f"commande introuvable : {e}")
        code, erreur = 127, None
    if borne and code == erreur_gradle.COUPEE:
        borne_ci.dire_coupure(borne, dict(os.environ))
        code = rapports.INCONNU
    else:
        if borne:
            borne_ci.prevenir(borne, time.monotonic() - depart)
        verdict = juger_tests(commande, debut_commande, erreur)  # rouge ou vert : le diagnostic au journal
        if verdict == rapports.REFUS and rejeu_passe(commande, debut_commande, jeton):
            code = verdict = 0
        code = code or verdict
    if motifs is None and os.environ.get("GITHUB_ACTIONS") != "true":
        print("arrêt de l'émulateur non joué hors CI : un émulateur du poste peut être celui d'une autre session")
        return code
    print("::group::Arrêt borné de l'émulateur (#315)")
    debut = time.monotonic()
    try:
        forces, survivants = arreter(motifs or MOTIFS, delai, GRACE, SERIE if motifs is None else None)
    except (OSError, subprocess.SubprocessError) as e:
        print(f"::error::arrêt de l'émulateur INCONNU ({e})\n::endgroup::")
        return code or 1
    duree = time.monotonic() - debut
    print(f"arrêt en {duree:.1f} s" + (f" — forcé : {', '.join(forces)}" if forces else ""))
    print("::endgroup::")
    if forces:
        print(f"::warning::l'émulateur ne s'arrêtait pas : {', '.join(forces)} tué(s) en {duree:.0f} s (#315)")
    if survivants:
        print(f"::error::survivent au SIGKILL : {', '.join(survivants)}")
        return code or 1
    return code


def pendre(marque: str, ignorer_term: bool) -> subprocess.Popen:
    """Un arrêt qui PEND, comme celui de #315 : un parent (ce test, à la place de l'action) lit
    une sortie qu'un petit-enfant détaché (à la place de qemu) a héritée ; le petit-enfant
    ignore SIGTERM et ne se trouve que par son motif, pas par un PID connu."""
    code = ("import signal, time\n" + ("signal.signal(signal.SIGTERM, signal.SIG_IGN)\n" if ignorer_term else "")
            + "time.sleep(300)")
    lancement = f"{shlex.quote(sys.executable)} -c {shlex.quote(code)} {shlex.quote(marque)} &"
    return subprocess.Popen(["sh", "-c", lancement], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)


def sortie_liberee(parent: subprocess.Popen, secondes: float) -> bool:
    """La sortie héritée est-elle fermée (fin de fichier) ? C'est ce qu'attendait l'action."""
    prets, _, _ = select.select([parent.stdout], [], [], secondes)
    return bool(prets) and parent.stdout.read() == b""


def essai_de_la_borne(cas, base: str, dossier: pathlib.Path, vert: str, tache: str) -> None:
    """#844 : une suite figée qui ignore SIGTERM, avec un enfant qui tient la sortie, est coupée — INCONNU, même
    si un rapport vert traîne ; une suite qui finit dans sa borne garde son verdict, et avertit si elle en approche."""
    fige = (f"import signal,subprocess,sys,time; signal.signal(signal.SIGTERM, signal.SIG_IGN); marque='{base}-fige';"
            "subprocess.Popen([sys.executable, '-c', 'import signal,time; signal.signal(signal.SIGTERM, signal.SIG_IGN); time.sleep(120)', marque]);"
            "time.sleep(120)")
    dossier.mkdir(parents=True, exist_ok=True)
    (dossier / "TEST-x.xml").write_text(vert, encoding="utf-8")
    gardees = {cle: os.environ.pop(cle, None) for cle in ("GITHUB_STEP_SUMMARY", "GITHUB_OUTPUT")}
    os.environ.update({"GITHUB_STEP_SUMMARY": "resume.md", "GITHUB_OUTPUT": "sorties.txt"})
    journal, debut = io.StringIO(), time.monotonic()
    with contextlib.redirect_stdout(journal):
        obtenu = principal(["--borne", "0.02", "--motifs", f"{base}-x", "--delai", "0", "--", sys.executable, "-c", fige, tache])
    cas("suite figée : INCONNU, malgré un rapport vert", obtenu, rapports.INCONNU)
    cas("suite figée : coupée en temps borné", time.monotonic() - debut < 40, True)
    cas("suite figée : son enfant ne survit pas", vivants((f"{base}-fige",)), {})
    for ou, texte in (("journal", journal.getvalue()), ("résumé", pathlib.Path("resume.md").read_text(encoding="utf-8"))):
        cas(f"suite figée : dite au {ou}", "coupés à 0.02 min, verdict INCONNU" in texte, True)
    cas("suite figée : la cause de l'alerte", pathlib.Path("sorties.txt").read_text(encoding="utf-8"), "cause=coupée à 0.02 min\n")
    for nom, borne, averti in (("large", "5", False), ("proche", "0.02", True)):
        ecriture = [sys.executable, "-c", "import os,sys,time; time.sleep(float(sys.argv[2])); os.utime(sys.argv[1])",
                    str(dossier / "TEST-x.xml"), "1.05" if averti else "0"]
        journal = io.StringIO()
        with contextlib.redirect_stdout(journal):
            obtenu = principal(["--borne", borne, "--motifs", f"{base}-x", "--delai", "0", "--", *ecriture, tache])
        cas(f"borne {nom} : le verdict des tests", obtenu, 0)
        cas(f"borne {nom} : avertissement", "::warning::la suite a pris" in journal.getvalue(), averti)
    for cle, valeur in gardees.items():
        os.environ.pop(cle, None)
        if valeur is not None:
            os.environ[cle] = valeur


def autotest() -> int:
    rates = []
    base = f"essai-arret-emulateur-{os.getpid()}-{time.time_ns()}"

    def cas(nom, obtenu, attendu):
        if obtenu != attendu:
            rates.append(nom)
            print(f"❌ {nom} : {obtenu!r} (attendu {attendu!r})")

    cas("cas zéro : rien à arrêter", arreter((f"{base}-absent",), 1, 1, None), ([], []))
    for nom, ignorer in (("pend (ignore SIGTERM)", True), ("cède au SIGTERM", False)):
        marque = f"{base}-{int(ignorer)}"
        parent = pendre(marque, ignorer)
        parent.wait(timeout=10)
        time.sleep(0.5)
        cas(f"{nom} : trouvé par son motif", list(vivants((marque,)).values()), [marque])
        cas(f"{nom} : la sortie reste tenue", sortie_liberee(parent, 0.5), False)
        debut = time.monotonic()
        cas(f"{nom} : forcé, rien ne survit", arreter((marque,), 1, 1, None), ([marque], []))
        cas(f"{nom} : coupé en moins de 60 s", time.monotonic() - debut < 60, True)
        cas(f"{nom} : la sortie est libérée", sortie_liberee(parent, 5), True)
    # Le code de la commande traverse l'arrêt ; une commande absente vaut 127.
    tache = ":app:connectedDebugAndroidTest"
    cas("le code de la commande est rendu", principal(["--motifs", f"{base}-x", "--delai", "0", "--",
                                                       sys.executable, "-c", "raise SystemExit(3)", tache]), 3)
    cas("commande introuvable : 127", principal(["--motifs", f"{base}-x", "--delai", "0", "--", f"{base}-absente"]), 127)
    with contextlib.redirect_stderr(io.StringIO()):
        cas("sans commande : usage", principal(["--motifs", "x"]), 2)
    # #477 : le juge des rapports est branché — la commande rend 0, son rapport décide.
    vert = '<testsuites><testsuite><testcase classname="a.T" name="t"/></testsuite></testsuites>'
    tombe = ('<testsuites><testsuite><testcase name="testRunFailed" classname="android-test"><failure>'
             'Test run failed to complete. Instrumentation run failed due to Process crashed.</failure>'
             '</testcase></testsuite></testsuites>')
    with tempfile.TemporaryDirectory() as d, contextlib.chdir(d):
        dossier = pathlib.Path(RAPPORTS.format(module="app")) / "debug"
        ecrire = "import pathlib,sys; d=pathlib.Path(sys.argv[1]); d.mkdir(parents=True, exist_ok=True); (d/'TEST-x.xml').write_text(sys.argv[2])"
        for nom, contenu, commande, attendu in (
            ("rapport vert : 0", vert, [tache], 0),
            ("instrumentation tombée (#476) : 1", tombe, [tache], 1),
            ("aucun rapport écrit : INCONNU", None, [tache], 2),
            ("aucune tâche reconnue : INCONNU", vert, [":app:assembleDebug"], 2),
        ):
            for vieux in dossier.glob("*.xml"):
                vieux.unlink()
            ecriture = [sys.executable, "-c", ecrire, str(dossier), contenu] if contenu else ["true"]
            with contextlib.redirect_stdout(io.StringIO()):
                obtenu = principal(["--motifs", f"{base}-x", "--delai", "0", "--", *ecriture, *commande])
            cas(nom, obtenu, attendu)
        # #755 : un test tombé, rejoué seul — son verdict devient celui du job ; Gradle ne reçoit jamais le jeton.
        seul = vert.replace("<testcase", '<testcase classname="a.T" name="u"><failure>x</failure></testcase><testcase', 1)
        recu, essaye = [], rejeu_instable.rejouer
        for nom, passe, attendu in (("rejoué et passé : 0", True, 0), ("rejoué et tombé : 1", False, 1)):
            rejeu_instable.rejouer = lambda *a, passe=passe: recu.append(a[4]["GH_TOKEN"]) or passe
            os.environ["GH_TOKEN"] = "essai"
            ecriture = [sys.executable, "-c", ecrire + "; import os; sys.exit(9 if 'GH_TOKEN' in os.environ else 1)", str(dossier), seul]
            with contextlib.redirect_stdout(io.StringIO()):
                cas(nom, principal(["--motifs", f"{base}-x", "--delai", "0", "--", *ecriture, tache]), attendu)
        rejeu_instable.rejouer = essaye
        cas("le jeton ne va qu'au rejeu", (recu, "GH_TOKEN" in os.environ), (["essai"] * 2, False))
        # #751 : Gradle tombé avant les tests — le job reste rouge, l'annotation en dit la cause.
        for vieux in dossier.glob("*.xml"):
            vieux.unlink()
        journal = io.StringIO()
        with contextlib.redirect_stdout(journal):
            obtenu = principal(["--motifs", f"{base}-x", "--delai", "0", "--", sys.executable, "-c",
                                "print('* What went wrong:\\nPanne.\\n> Refus 429\\n\\n* Try:'); raise SystemExit(1)", tache])
        cas("Gradle tombé avant les tests : son code", obtenu, 1)
        cas("Gradle tombé avant les tests : sa cause annotée", [li.split("avant : ")[-1] for li in journal.getvalue().splitlines()
                                                               if li.startswith("::error::tests")], ["Panne. — Refus 429"])
        essai_de_la_borne(cas, base, dossier, vert, tache)
    print("✅ arreter_emulateur : autotest" if not rates else f"❌ arreter_emulateur : {len(rates)} cas en échec")
    return 0 if not rates else 1


if __name__ == "__main__":
    sys.exit(autotest() if sys.argv[1:] == ["--autotest"] else principal(sys.argv[1:]))
