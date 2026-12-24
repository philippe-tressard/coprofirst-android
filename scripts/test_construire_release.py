#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""`construire-release.sh` ne laisse AUCUN AAB non contrôlé, et juge le commit qu'il a construit (#643).

`python3 -I scripts/test_construire_release.py`. Constat du 21/12/2026 : un échec APRÈS le build
(manifeste INCONNU parce que `main` avait avancé dans le clone pendant le build) laissait les deux AAB
non contrôlés prêts à téléverser, et la version de référence se lisait après le build, sur un HEAD
qui n'était plus celui construit.

Ce test joue le VRAI script dans un dépôt jetable (un `origin` nu, un clone sur `main`, une clé
600) dont Gradle, le trousseau, `jarsigner`, `keytool` et les deux juges Python sont des doublures
qu'il pilote :

- toute sortie non verte après le début du build — Gradle en échec, HEAD qui bouge pendant le
  build, manifeste INCONNU ou refusé, contrôle rouge ou INCONNU — retire les AAB ;
- les AAB d'une release précédente ne survivent pas à un build qui n'en produit pas ;
- le manifeste est jugé à la version ÉPINGLÉE avant le build, jamais lue après sur un autre HEAD ;
- une version que coprofirst ne déclare pas pour ce commit ne se construit pas, et `--verifier` le dit
  (#690) ; le commit annoncé se construit même si `main` a avancé, un commit hors de `main` jamais ;
- le cas vert garde les AAB (le contrôle ne ment pas par excès de zèle).
"""

from __future__ import annotations

import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest

RACINE = pathlib.Path(__file__).resolve().parent.parent
# Joué par le pre-commit, git exporte GIT_DIR, GIT_INDEX_FILE… : le dépôt jetable ne doit pas les hériter.
SANS_GIT = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
AABS = ("app/build/outputs/bundle/release/app-release.aab", "montre/build/outputs/bundle/release/montre-release.aab")

GRADLEW = """#!/bin/bash
# Doublure de Gradle : produit les deux AAB, puis fait ce que le test demande.
if [ "${DOUBLURE_SANS_AAB:-}" != 1 ]; then for aab in %(aabs)s; do mkdir -p "$(dirname "$aab")"; echo aab > "$aab"; done; fi
[ "${DOUBLURE_AVANCE_MAIN:-}" = 1 ] && git -c user.name=autre -c user.email=autre@example.invalid commit -q --allow-empty -m "autre session"
exit "${DOUBLURE_GRADLE:-0}"
"""
# Le juge du manifeste enregistre la version qu'on lui demande ; son verdict est celui du test.
MANIFESTE = """import os, sys
open("build-version-jugee.txt", "w").write(sys.argv[sys.argv.index("--version") + 1])
sys.exit(int(os.environ.get("DOUBLURE_MANIFESTE", "0")))
"""
# Le contrôle avant soumission : vert, il pose l'étiquette `v<version>` ; sinon sa sortie du test.
CONTROLE = """import os, subprocess, sys
code = int(os.environ.get("DOUBLURE_CONTROLE", "0"))
if code == 0:
    version = open("build-version-jugee.txt").read()
    subprocess.run(["git", "-c", "user.name=c", "-c", "user.email=c@example.invalid", "tag", "-a", "v" + version, "-m", "soumise"], check=True)
sys.exit(code)
"""
# La déclaration dans coprofirst (#690) : enregistre ce qu'on lui demande ; son verdict est celui du test.
DECLARATION = """import os, sys
open("build-declaration-jugee.txt", "w").write(" ".join(sys.argv[1:]))
sys.exit(int(os.environ.get("DOUBLURE_DECLARATION", "0")))
"""
DOUBLURES_PATH = {
    "security": "#!/bin/bash\necho motdepasse\n",
    "jarsigner": "#!/bin/bash\nexit 0\n",
    "keytool": "#!/bin/bash\necho '   SHA256: AA:BB'\n",
    # Le script lit le mode de la clé par `stat -f` (macOS) puis `stat -c` (Linux) : sur Linux, `stat -f` réussit
    # et dit autre chose (le système de fichiers). Le mode n'est pas la notion de ce test : la doublure dit 600.
    "stat": "#!/bin/bash\necho 600\n",
}


def git(dossier: pathlib.Path, *args: str) -> str:
    return subprocess.run(["git", "-c", "user.name=essai", "-c", "user.email=essai@example.invalid", *args], cwd=dossier,
                          check=True, capture_output=True, text=True, env=SANS_GIT).stdout.strip()


def ecrire(chemin: pathlib.Path, texte: str, executable: bool = False) -> None:
    chemin.parent.mkdir(parents=True, exist_ok=True)
    chemin.write_text(texte, encoding="utf-8")
    if executable:
        chemin.chmod(0o755)


class ReleaseJetable(unittest.TestCase):
    def setUp(self):
        self.tmp = pathlib.Path(tempfile.mkdtemp())
        origine, self.clone, outils = self.tmp / "origin.git", self.tmp / "clone", self.tmp / "outils"
        subprocess.run(["git", "init", "-q", "--bare", "-b", "main", str(origine)], check=True, env=SANS_GIT)
        subprocess.run(["git", "clone", "-q", str(origine), str(self.clone)], check=True, capture_output=True, env=SANS_GIT)
        git(self.clone, "checkout", "-q", "-b", "main")
        ecrire(self.clone / "gradle.properties", "coprofirst.version.base=0.8\n")
        for nom in ("construire-release.sh", "pret-a-envoyer.sh"):
            (self.clone / "scripts").mkdir(exist_ok=True)
            shutil.copy(RACINE / "scripts" / nom, self.clone / "scripts" / nom)
        ecrire(self.clone / "scripts" / "verifier_manifeste_fusionne.py", MANIFESTE)
        ecrire(self.clone / "scripts" / "controle_avant_soumission.py", CONTROLE)
        ecrire(self.clone / "scripts" / "declaration_serveur.py", DECLARATION)
        ecrire(self.clone / "gradlew", GRADLEW % {"aabs": " ".join(AABS)}, executable=True)
        ecrire(self.clone / ".gitignore", "app/\nmontre/\nbuild/\nbuild-version-jugee.txt\nbuild-declaration-jugee.txt\n")
        git(self.clone, "add", "-A")
        git(self.clone, "commit", "-q", "-m", "départ")
        git(self.clone, "push", "-q", "origin", "main")
        for nom, texte in DOUBLURES_PATH.items():
            ecrire(outils / nom, texte, executable=True)
        self.cle = self.tmp / "televersement.jks"
        ecrire(self.cle, "cle")
        self.cle.chmod(0o600)
        self.env = {**SANS_GIT, "PATH": f"{outils}:{os.environ['PATH']}", "VERROU_POSTE_TENU": "1",
                    "COPROFIRST_CLE_TELEVERSEMENT": str(self.cle)}
        self.version_de_depart = f"0.8.{git(self.clone, 'rev-list', '--count', 'HEAD')}"

    def tearDown(self):
        shutil.rmtree(self.tmp)

    def aabs_restants(self) -> list[str]:
        return [a for a in AABS if (self.clone / a).exists()]

    def release(self, *options: str, **doublures: str) -> subprocess.CompletedProcess:
        env = {**self.env, **doublures}
        return subprocess.run(["bash", "scripts/construire-release.sh", *options], cwd=self.clone, capture_output=True, text=True, env=env)

    def test_le_cas_vert_garde_les_aab(self):
        sortie = self.release()
        self.assertEqual(sortie.returncode, 0, sortie.stderr + sortie.stdout)
        self.assertEqual(self.aabs_restants(), list(AABS))
        self.assertEqual((self.clone / "build-version-jugee.txt").read_text(), self.version_de_depart)

    def test_une_version_non_declaree_ne_se_construit_pas(self):
        for code, attendu in (("1", 1), ("2", 2)):
            for options in ((), ("--verifier",)):
                with self.subTest(declaration=code, options=options):
                    sortie = self.release(*options, DOUBLURE_DECLARATION=code)
                    self.assertEqual(sortie.returncode, attendu, sortie.stderr)
                    self.assertIn("#690", sortie.stderr)
                    self.assertEqual(self.aabs_restants(), [])
                    self.assertFalse((self.clone / "build-version-jugee.txt").exists(), "Gradle n'a pas à tourner")
                    self.assertEqual(git(self.clone, "tag", "-l"), "")
        commit = git(self.clone, "rev-parse", "HEAD")
        self.assertEqual((self.clone / "build-declaration-jugee.txt").read_text(), f"{self.version_de_depart} {commit}")

    def test_le_commit_annonce_se_construit_meme_si_main_a_avance(self):
        annonce = git(self.clone, "rev-parse", "HEAD")
        git(self.clone, "commit", "-q", "--allow-empty", "-m", "main avance")
        git(self.clone, "push", "-q", "origin", "main")
        git(self.clone, "switch", "-q", "--detach", annonce)
        sortie = self.release()
        self.assertEqual(sortie.returncode, 0, sortie.stderr + sortie.stdout)
        self.assertEqual(git(self.clone, "rev-parse", f"v{self.version_de_depart}^{{commit}}"), annonce)
        self.assertEqual(self.aabs_restants(), list(AABS))

    def test_un_commit_hors_de_main_ou_une_branche_est_refuse(self):
        git(self.clone, "switch", "-q", "--detach")
        git(self.clone, "commit", "-q", "--allow-empty", "-m", "jamais publié")
        self.assertIn("pas sur origin/main", self.release().stderr)
        git(self.clone, "switch", "-q", "-c", "lot")
        self.assertIn("pas sur main", self.release().stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_un_build_en_echec_ne_laisse_aucun_aab(self):
        # Gradle a eu le temps d'écrire des AAB avant de tomber : ils ne restent pas.
        sortie = self.release(DOUBLURE_GRADLE="1")
        self.assertEqual(sortie.returncode, 1, sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_un_manifeste_inconnu_ne_laisse_aucun_aab(self):
        sortie = self.release(DOUBLURE_MANIFESTE="2")
        self.assertEqual(sortie.returncode, 2, sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_un_manifeste_refuse_ne_laisse_aucun_aab(self):
        sortie = self.release(DOUBLURE_MANIFESTE="1")
        self.assertEqual(sortie.returncode, 1, sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_un_controle_rouge_ou_inconnu_ne_laisse_aucun_aab(self):
        for code, attendu in (("1", 1), ("2", 2)):
            with self.subTest(controle=code):
                sortie = self.release(DOUBLURE_CONTROLE=code)
                self.assertEqual(sortie.returncode, attendu, sortie.stderr)
                self.assertEqual(self.aabs_restants(), [])

    def test_head_qui_bouge_pendant_le_build_est_refuse_sans_aab(self):
        # Le constat du 21/12 : une autre session avance main dans le clone pendant le build.
        sortie = self.release(DOUBLURE_AVANCE_MAIN="1")
        self.assertEqual(sortie.returncode, 1, sortie.stderr + sortie.stdout)
        self.assertIn("HEAD a bougé", sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])
        self.assertFalse((self.clone / "build-version-jugee.txt").exists(), "le manifeste n'est pas jugé sur un autre commit")
        self.assertEqual(git(self.clone, "tag", "-l"), "", "aucune étiquette posée sur un build qu'on n'a pas contrôlé")

    def test_un_arbre_modifie_pendant_le_build_est_refuse_sans_aab(self):
        ecrire(self.clone / "gradlew", GRADLEW.replace("exit \"${DOUBLURE_GRADLE:-0}\"", "echo x >> gradle.properties\nexit 0") % {"aabs": " ".join(AABS)}, executable=True)
        git(self.clone, "commit", "-q", "-am", "gradlew modifié")
        git(self.clone, "push", "-q", "origin", "main")
        sortie = self.release()
        self.assertEqual(sortie.returncode, 1, sortie.stderr + sortie.stdout)
        self.assertIn("arbre a été modifié", sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_les_aab_d_une_release_precedente_ne_survivent_pas(self):
        # Un build qui échoue AVANT de produire un AAB ne laisse pas ceux de la veille, non contrôlés.
        for a in AABS:
            ecrire(self.clone / a, "ancien")
        sortie = self.release(DOUBLURE_GRADLE="1", DOUBLURE_SANS_AAB="1")
        self.assertEqual(sortie.returncode, 1, sortie.stderr)
        self.assertEqual(self.aabs_restants(), [])

    def test_le_script_arme_son_retrait_avant_le_build(self):
        texte = (RACINE / "scripts" / "construire-release.sh").read_text(encoding="utf-8")
        reperes = ["COMMIT=$(git rev-parse HEAD)", "scripts/declaration_serveur.py", "trap retirer_les_aab EXIT", "./gradlew", 'epingle "pendant le build"',
                   "scripts/verifier_manifeste_fusionne.py", 'epingle "avant le contrôle"', "scripts/controle_avant_soumission.py"]
        positions = [texte.find(r) for r in reperes]
        self.assertNotIn(-1, positions, f"construire-release.sh ne porte pas {reperes}")
        self.assertEqual(positions, sorted(positions), "l'ordre doit être : épingler, exiger la déclaration, armer le retrait, construire, vérifier HEAD, juger")


if __name__ == "__main__":
    unittest.main()
