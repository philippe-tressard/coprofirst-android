#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""L'annotation d'un Gradle tombé avant les tests dit sa cause, sans adresse ni jeton (#751)."""

from __future__ import annotations

import contextlib
import io
import os
import pathlib
import signal
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import erreur_gradle  # noqa: E402

# Le journal du 27/12/2026 (job 161124020328), réduit.
REFUS_DE_MAVEN = """FAILURE: Build failed with an exception.

* What went wrong:
A problem occurred configuring project ':buildSrc'.
> Could not resolve all artifacts for configuration 'classpath'.
   > Could not resolve org.jetbrains.kotlin:kotlin-stdlib:2.4.21.
      > Repository Gradle Central Plugin Repository is disabled due to earlier error below:
         > Could not GET 'https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/x.pom'.
            > Received status code 429 from server: Too Many Requests
> There are 5 more failures with identical causes.

* Try:
> Run with --stacktrace option to get the stack trace.
"""


def jouer(programme: str) -> tuple[int, str | None, str]:
    journal = io.StringIO()
    with contextlib.redirect_stdout(journal):
        code, erreur = erreur_gradle.jouer([sys.executable, "-c", programme])
    return code, erreur, journal.getvalue()


def survit(sig: signal.Signals) -> bool:
    """Le lanceur reçoit `sig` : la commande, qui a sa propre session, lui survit-elle ?"""
    fige = "import os, time; print(os.getpid(), flush=True); time.sleep(60)"
    lanceur = subprocess.Popen([sys.executable, "-c", f"import erreur_gradle, sys; erreur_gradle.jouer([sys.executable, '-c', {fige!r}])"],
                               cwd=pathlib.Path(__file__).parent, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
    commande = int(lanceur.stdout.readline())
    lanceur.send_signal(sig)
    lanceur.wait(20)
    try:
        os.kill(commande, signal.SIGKILL)
    except ProcessLookupError:
        return False
    return True


def main() -> int:
    code, erreur, journal = jouer(f"import sys; sys.stdout.write({REFUS_DE_MAVEN!r}); raise SystemExit(1)")
    assert code == 1 and journal == REFUS_DE_MAVEN, "le code ou le journal de la commande est perdu"
    assert erreur == ("A problem occurred configuring project ':buildSrc'. — "
                      "Received status code 429 from server: Too Many Requests"), erreur

    code, erreur, _ = jouer(f"print({REFUS_DE_MAVEN!r})")
    assert (code, erreur) == (0, None), "une commande réussie ne donne aucune erreur"
    assert jouer("raise SystemExit(3)")[:2] == (3, None), "sans bloc d'erreur, rien ne s'invente"

    for brute in ("Could not GET 'https://depot.exemple.test/a?token=abc'", "refus de depot.exemple.org:443", "hôte 192.0.2.7",
                  "en-tête ghp_" + "a" * 36, "Authorization: Bearer abc.def", "token=abc", "clé " + "Z9" * 20):
        propre = erreur_gradle.nettoyer(brute)
        assert not any(x in propre for x in ("exemple", "192.0", "aaaa", "abc", "Z9Z9")), f"{brute} → {propre}"
    for gardee in ("Execution failed for task ':app:compileDebugKotlin'.", "Could not resolve org.jetbrains.kotlin:kotlin-stdlib:2.4.21."):
        assert erreur_gradle.nettoyer(gardee) == gardee, "un nom de tâche ou de bibliothèque doit rester lisible"
    assert "\n" not in erreur_gradle.nettoyer("a\r\n::error::b") and erreur_gradle.nettoyer("5 %") == "5 %25"
    assert len(erreur_gradle.nettoyer("mot " * 200)) == erreur_gradle.LONGUEUR + 1

    # Un processus détaché garde la sortie ouverte (adb, #315) : la commande finie, on rend la main.
    debut = time.monotonic()
    code, _, _ = jouer("import subprocess, sys; subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(20)']); raise SystemExit(1)")
    assert code == 1 and time.monotonic() - debut < 15, "une sortie tenue par un autre processus bloque le pas"
    for sig in (signal.SIGINT, signal.SIGTERM):
        assert not survit(sig), f"interrompue par {sig.name}, la commande continue seule (#844)"
    print("✅ erreur de Gradle : dite à l'annotation, sans adresse ni jeton")
    return 0


if __name__ == "__main__":
    sys.exit(main())
