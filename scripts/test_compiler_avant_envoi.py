#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Rien ne part sans compiler, tests compris (#755) : `python3 -I scripts/test_compiler_avant_envoi.py`.

De vrais `git push`, vers un dépôt jetable, par le vrai pre-push ; seul `pipeline.sh` est remplacé, par
un script qui note ses tâches et rend le code voulu. Et chaque module de `settings.gradle.kts` a ses
tests dans TACHES : un module neuf ne se compilerait sinon qu'en CI.
"""
from __future__ import annotations

import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from test_hook_retard import environnement  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
COMPILER = RACINE / "scripts" / "compiler-avant-envoi.sh"


class AvantEnvoi(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = pathlib.Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        self.depot = self.tmp / "depot"
        for dossier in (".githooks", "scripts", "app"):
            (self.depot / dossier).mkdir(parents=True)
        shutil.copy(RACINE / ".githooks" / "pre-push", self.depot / ".githooks")
        shutil.copy(COMPILER, self.depot / "scripts")
        self.pipeline(0)
        self.git("init", "-q", "-b", "main")
        self.git("init", "-q", "--bare", str(self.tmp / "distant"))
        self.git("remote", "add", "origin", str(self.tmp / "distant"))
        self.commit("app/A.kt", "un")
        self.assertEqual(self.git("push", "-q", "origin", "main").returncode, 0)
        self.git("config", "core.hooksPath", ".githooks")
        self.git("switch", "-q", "-c", "lot")

    def pipeline(self, code: int) -> None:
        (self.depot / "scripts" / "pipeline.sh").write_text(
            f'#!/bin/sh\necho "$@" >> "{self.tmp / "taches"}"\nexit {code}\n', encoding="utf-8")

    def git(self, *args: str, **extra: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(["git", "-c", "commit.gpgsign=false", *args], cwd=self.depot, text=True,
                              capture_output=True, env=environnement(self.tmp / "accueil", **extra))

    def commit(self, chemin: str, texte: str) -> None:
        (self.depot / chemin).parent.mkdir(exist_ok=True)
        (self.depot / chemin).write_text(texte, encoding="utf-8")
        self.git("add", "-A")
        self.assertEqual(self.git("commit", "-q", "-m", chemin).returncode, 0)

    def envoi(self, *args: str, **extra: str) -> tuple[bool, int, str]:
        """(parti, compilations jouées depuis le début, message)."""
        r = self.git("push", "-q", "origin", *(args or ("lot",)), **extra)
        taches = self.tmp / "taches"
        return r.returncode == 0, len(taches.read_text().splitlines()) if taches.exists() else 0, r.stderr

    def test_ce_qui_compile_part_et_ne_se_recompile_pas(self) -> None:
        self.commit("app/A.kt", "deux")
        self.assertEqual(self.envoi()[:2], (True, 1))
        self.assertEqual(self.envoi("lot:autre")[:2], (True, 1))
        self.commit("app/A.kt", "trois")
        self.assertEqual(self.envoi()[:2], (True, 2))

    def test_ce_qui_ne_compile_pas_ne_part_pas(self) -> None:
        self.commit("scripts/pipeline.sh", f'#!/bin/sh\necho "$@" >> "{self.tmp / "taches"}"\nexit 1\n')
        self.assertEqual(self.envoi()[:2], (False, 1))
        self.assertEqual(self.envoi()[:2], (False, 2), "un refus ne se retient pas")
        self.assertTrue(self.envoi(ENVOI_SANS_COMPILER="essai")[0])
        self.assertIn("essai", (self.depot / ".git" / "envois-sans-compiler.log").read_text(encoding="utf-8"))

    def test_un_fichier_oublie_ou_un_autre_commit_est_refuse(self) -> None:
        self.commit("app/A.kt", "deux")
        (self.depot / "app" / "B.kt").write_text("oublié", encoding="utf-8")
        parti, joue, dit = self.envoi()
        self.assertEqual((parti, joue), (False, 0))
        self.assertIn("app/B.kt", dit)
        (self.depot / "app" / "B.kt").unlink()
        self.git("switch", "-q", "main")
        self.assertEqual(self.envoi()[:2], (False, 0))

    def test_rien_a_compiler(self) -> None:
        self.commit("docs/note.txt", "sans code")
        self.assertEqual(self.envoi()[:2], (True, 0))
        self.commit("app/A.kt", "deux")
        self.git("tag", "v1")
        self.assertEqual(self.envoi("refs/tags/v1")[:2], (True, 0))
        self.assertEqual(self.envoi("main:copie")[:2], (True, 0), "déjà sur origin/main")
        self.assertEqual(self.envoi(":lot")[:2], (True, 0), "un retrait de branche")
        shutil.copytree(self.depot / ".githooks", self.tmp / "crochets")
        self.git("config", "core.hooksPath", str(self.tmp / "crochets"))
        (self.depot / "scripts" / "compiler-avant-envoi.sh").unlink()
        self.commit("app/A.kt", "trois")
        self.assertEqual(self.envoi()[:2], (True, 0), "une branche d'avant la règle, sous les crochets du clone")

    def test_chaque_module_compile_ses_tests(self) -> None:
        modules = set(re.findall(r'"(:[\w-]+)"', (RACINE / "settings.gradle.kts").read_text(encoding="utf-8")))
        taches = re.search(r"^TACHES=\((.*?)\)", COMPILER.read_text(encoding="utf-8"), re.M | re.S).group(1).split()
        self.assertGreaterEqual(len(modules), 5, "relevé des modules vide")
        self.assertEqual({t.rsplit(":", 1)[0] for t in taches if "test" in t.lower()}, modules)
        interface = {f":{d.parts[-3]}" for d in RACINE.glob("*/src/androidTest")}
        self.assertEqual({t.rsplit(":", 1)[0] for t in taches if "AndroidTest" in t}, interface)


if __name__ == "__main__":
    unittest.main()
