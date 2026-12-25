#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Régénère `gradle/verification-metadata.xml` : l'empreinte sha256 de chaque artefact que le build
télécharge (#369). Dès que ce fichier existe, Gradle refuse un artefact dont l'empreinte manque ou diffère.

    python3 scripts/regenerer_empreintes.py

À jouer AU POSTE quand une dépendance change — une PR Dependabot comprise : la session qui la traite
régénère, relit le diff, committe et pousse sur la branche de la PR (aucun jeton, la CI part normalement).
Le fichier vaut pour le poste (macOS) et la CI (Linux) : l'outil aapt2, seul artefact propre à un système,
y entre pour les deux. Les tâches résolues sont celles de `scripts/pipeline.sh`, sous le verrou du poste.

Gradle y tourne sur un cache VIDE (`GRADLE_USER_HOME` jetable) : un POM parent ou un BOM déjà dans le cache du
poste ne se relit pas, donc ne s'écrit pas, et la CI, au cache froid, le refusait (PR 706 : cinq manquants).
Compter le téléchargement de toutes les dépendances, près d'un gigaoctet.

Il part d'un fichier vide, donc ce que le build ne demande plus s'en va. Deux refus, qui rendent le fichier
d'avant : Gradle en échec, ou un artefact d'une version DÉJÀ connue dont l'empreinte a changé — une version
publiée ne change pas, c'est ce que ce fichier garde.
"""

from __future__ import annotations

import contextlib
import os
import pathlib
import re
import shlex
import subprocess
import sys
import tempfile

RACINE = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RACINE / "scripts"))
from test_empreintes_gradle import FICHIER, SYSTEMES, Artefact, lire, versions_aapt2  # noqa: E402

VIDE = """<?xml version="1.0" encoding="UTF-8"?>
<verification-metadata xmlns="https://schema.gradle.org/dependency-verification">
   <configuration>
      <verify-metadata>true</verify-metadata>
      <verify-signatures>false</verify-signatures>
   </configuration>
   <components/>
</verification-metadata>
"""

#: Demande aapt2 pour chaque système, quel que soit celui du poste.
INIT_AAPT2 = """rootProject {
    tasks.register("aapt2DesDeuxSystemes") {
        val demandes = listOf(%s).map { dependencies.create(it) }
        val fichiers = configurations.detachedConfiguration(*demandes.toTypedArray()).apply { isTransitive = false }
        doLast { check(fichiers.files.size == demandes.size) { "aapt2 : ${fichiers.files}" } }
    }
}
"""


def taches(pipeline: str) -> list[str]:
    """Les tâches du passage complet de `pipeline.sh`, exclusions comprises : sa dernière commande Gradle."""
    commandes = re.findall(r"^\./gradlew (.*?)(?:\|\||$)", re.sub(r"\\\n\s*", " ", pipeline), re.M)
    mots = shlex.split(commandes[-1]) if commandes else []
    rendu = [m for m in mots if m.startswith(":") or m == "-x"]
    if not rendu:
        raise SystemExit("❓ INCONNU : scripts/pipeline.sh, aucune tâche lue")
    return rendu


def changees(avant: dict[Artefact, set[str]], apres: dict[Artefact, set[str]]) -> list[str]:
    """Les artefacts connus, à la même version, dont l'empreinte n'est plus celle d'avant."""
    return [":".join(a) for a in sorted(avant) if a in apres and avant[a] != apres[a]]


def gradle(*arguments: str) -> bool:
    commande = ["bash", "scripts/pipeline.sh", "--no-configuration-cache", "--write-verification-metadata", "sha256", *arguments]
    return subprocess.run(commande, cwd=RACINE).returncode == 0


@contextlib.contextmanager
def cache_vide():
    """Un `GRADLE_USER_HOME` jetable : aucune dépendance connue. Seule la distribution de Gradle vient du poste,
    déjà vérifiée par le wrapper (`distributionSha256Sum`). Son démon s'arrête avant que le dossier ne parte."""
    ancien = os.environ.get("GRADLE_USER_HOME")
    distribution = pathlib.Path(ancien or pathlib.Path.home() / ".gradle") / "wrapper"
    with tempfile.TemporaryDirectory(prefix="gradle-vide-", ignore_cleanup_errors=True) as dossier:
        if distribution.is_dir():
            (pathlib.Path(dossier) / "wrapper").symlink_to(distribution)
        os.environ["GRADLE_USER_HOME"] = dossier
        try:
            yield
        finally:
            subprocess.run(["./gradlew", "--stop"], cwd=RACINE, stdout=subprocess.DEVNULL)
            os.environ.pop("GRADLE_USER_HOME")
            if ancien:
                os.environ["GRADLE_USER_HOME"] = ancien


def ecrire() -> str | None:
    """Les deux passages de Gradle ; rend la phrase de l'échec."""
    if not gradle(*taches((RACINE / "scripts/pipeline.sh").read_text(encoding="utf-8"))):
        return "Gradle en échec sur les tâches de pipeline.sh"
    versions = versions_aapt2(lire((RACINE / FICHIER).read_text(encoding="utf-8")))
    if not versions:
        return "aucun aapt2 résolu : le build Android n'a pas été lu"
    demandes = ", ".join(f'"com.android.tools.build:aapt2:{v}:{s}@jar"' for v in sorted(versions) for s in SYSTEMES)
    with tempfile.TemporaryDirectory() as dossier:
        init = pathlib.Path(dossier) / "aapt2.init.gradle.kts"
        init.write_text(INIT_AAPT2 % demandes, encoding="utf-8")
        return None if gradle("--init-script", str(init), ":aapt2DesDeuxSystemes") else "aapt2 introuvable pour un des systèmes"


def main() -> int:
    if not os.environ.get("VERROU_POSTE_TENU"):
        os.chdir(RACINE)
        os.execvp("bash", ["bash", "scripts/sous-verrou.sh", "Empreintes Gradle", "--", sys.executable, "scripts/regenerer_empreintes.py"])
    fichier = RACINE / FICHIER
    ancien = fichier.read_text(encoding="utf-8") if fichier.exists() else None
    avant = lire(ancien) if ancien else {}
    fichier.write_text(VIDE, encoding="utf-8")
    refus = "interrompu"
    try:
        with cache_vide():
            refus = ecrire()
        apres = lire(fichier.read_text(encoding="utf-8"))
        if refus is None and (fautes := changees(avant, apres)):
            refus = "l'empreinte d'une version déjà connue a changé, à élucider avant tout : " + ", ".join(fautes)
    finally:
        if refus is not None:
            fichier.unlink() if ancien is None else fichier.write_text(ancien, encoding="utf-8")
    if refus is not None:
        print(f"❌ empreintes : {refus} — le fichier d'avant est rendu", file=sys.stderr)
        return 1
    composants = [{a[:3] for a in m} for m in (avant, apres)]
    for signe, liste in (("+", composants[1] - composants[0]), ("-", composants[0] - composants[1])):
        for c in sorted(liste) if avant else ():
            print(signe, ":".join(c))
    print(f"✅ {FICHIER} : {len(apres)} artefacts de {len(composants[1])} composants — relire le diff, puis committer")
    return 0


if __name__ == "__main__":
    sys.exit(main())
