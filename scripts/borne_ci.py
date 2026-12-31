# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La borne d'une suite d'émulateur, sous la limite de son job (#844).

Le 31/12/2026, « Interface (émulateur) » a été coupé à sa limite de 30 min, sans un test rouge : GitHub le
dit « annulé », comme une poussée qui remplace la précédente, et saute le rapport et le bilan. Mesuré sur les
dix derniers passages verts : de 6 à 9 min avant le premier test selon la machine (image, démarrage,
compilation), puis de 2 à 2,5 s par test — 416 tests la veille, 500 ce jour-là, 29 min 52 s au plus.

`arreter_emulateur.py --borne N` coupe donc lui-même la suite, `N` minutes après son lancement, et le dit :
verdict INCONNU, dans une annotation, au résumé du job et dans la cause de l'alerte. L'émulateur s'arrête
ensuite comme toujours. Le job garde `MARGE` minutes de plus : la préparation et le démarrage avant, le rejeu
d'un test instable (`REJEU`) et l'arrêt après ; `verifier_ci.py` le tient (`faute`). Une suite qui approche de
sa borne (`SEUIL`) avertit avant d'être coupée : il est temps de la découper.
"""

from __future__ import annotations

import re

REJEU = 5  # minutes, pour un ou deux tests rejoués seuls (#755)
MARGE = 9  # minutes : 3 avant la suite, `REJEU`, puis 1 pour l'arrêt de l'émulateur
SEUIL = 0.85
OPTION = re.compile(r"^python3 -I scripts/arreter_emulateur\.py --borne (\d+(?:\.\d+)?) -- ")


def ecrire(chemin: str | None, texte: str) -> None:
    if chemin:
        with open(chemin, "a", encoding="utf-8") as fichier:
            fichier.write(texte)


def dire_coupure(minutes: float, env: dict) -> None:
    phrase = f"coupés à {minutes:g} min, verdict INCONNU"
    print(f"::error::tests d'interface {phrase} : la suite n'a pas fini, aucun test n'est en cause (#844)")
    ecrire(env.get("GITHUB_STEP_SUMMARY"), f"### Tests d'interface {phrase}\n"
           "La suite n'a pas fini dans sa borne : ni vert ni rouge, rien n'est dit du code. À relancer ; si la coupure "
           "revient, l'émulateur est figé ou la suite est à découper (#844).\n\n")
    ecrire(env.get("GITHUB_OUTPUT"), f"cause=coupée à {minutes:g} min\n")


def prevenir(minutes: float, secondes: float) -> None:
    if secondes >= SEUIL * minutes * 60:
        print(f"::warning::la suite a pris {secondes / 60:.0f} min sur les {minutes:g} de sa borne : la découper avant qu'elle soit coupée (#844)")


def faute(bloc: str, script: str) -> str | None:
    """Ce job d'émulateur borne-t-il sa suite, sous sa propre limite ? `script` : la ligne de l'émulateur."""
    borne = OPTION.match(script)
    if not borne:
        return "la suite de l'émulateur n'a pas sa borne (« arreter_emulateur.py --borne N -- », #844)"
    limite = re.search(r"^    timeout-minutes: (\d+)(?:\s+#.*)?$", bloc, re.M)
    if not limite:
        return "aucun « timeout-minutes » : la borne de la suite ne se compare à rien (#844)"
    if int(limite.group(1)) < float(borne.group(1)) + MARGE:
        return (f"limite de {limite.group(1)} min pour une suite bornée à {borne.group(1)} : il en faut {MARGE} de plus, "
                "sinon GitHub coupe avant elle, sans verdict (#844)")
    return None
