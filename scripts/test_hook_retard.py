#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le pre-commit APPELLE le contrôle de retard de claude-config (#649) : `python3 -I scripts/test_hook_retard.py`.

Le retard sur `origin/main` n'a qu'une source, `skills/nouveau-projet/retard-amont.sh` de claude-config
(claude-config#836), éprouvée là-bas par de vrais `git commit`. Absente de la CI, elle est ici
remplacée par un faux script : le hook est EXÉCUTÉ par un vrai `git commit` dans un dépôt jetable, et
l'on vérifie qu'il l'appelle avec « main », qu'il en suit le verdict, qu'il dit INCONNU quand le script
manque, et qu'il n'en garde aucune copie.
"""
from __future__ import annotations

import os
import pathlib
import re
import shutil
import subprocess
import tempfile
import unittest

RACINE = pathlib.Path(__file__).resolve().parent.parent
HOOK = RACINE / ".githooks" / "pre-commit"
FAUX = '#!/bin/sh\necho "$@" > "{appel}"\n[ {code} = 0 ] || echo "refus du faux script" >&2\nexit {code}\n'
COPIE = re.compile(r"git\s+fetch|rev-list\s+--count|@\{u(?:pstream)?\}")


def environnement(accueil: pathlib.Path, **extra: str) -> dict[str, str]:
    """Rien de celui du poste : ni GIT_* (le test tourne aussi sous le pre-commit), ni CLAUDE_CONFIG_DIR."""
    env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_") and k != "CLAUDE_CONFIG_DIR"}
    env.update(HOME=str(accueil), GIT_CONFIG_NOSYSTEM="1", GIT_CONFIG_GLOBAL=os.devnull,
               GIT_AUTHOR_NAME="essai", GIT_AUTHOR_EMAIL="essai@example.invalid",
               GIT_COMMITTER_NAME="essai", GIT_COMMITTER_EMAIL="essai@example.invalid", **extra)
    return env


class HookRetard(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = pathlib.Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        self.depot = self.tmp / "depot"
        (self.depot / ".githooks").mkdir(parents=True)
        (self.depot / "scripts").mkdir()
        shutil.copy(HOOK, self.depot / ".githooks" / "pre-commit")
        for gardefou in ("verifier-depot.sh", "reuse-au-poste.sh"):   # les garde-fous du dépôt ne sont pas l'objet ici
            (self.depot / "scripts" / gardefou).write_text("#!/bin/sh\nexit 0\n", encoding="utf-8")
        self.git("init", "-q", "-b", "main")
        self.git("config", "core.hooksPath", ".githooks")
        (self.depot / "f").write_text("x\n", encoding="utf-8")
        self.git("add", "-A")

    def git(self, *args: str, **extra: str) -> subprocess.CompletedProcess[str]:
        return subprocess.run(["git", "-c", "commit.gpgsign=false", *args], cwd=self.depot, text=True,
                              capture_output=True, env=environnement(self.tmp / "accueil", **extra))

    def config(self, code: int) -> pathlib.Path:
        script = self.tmp / "config" / "skills" / "nouveau-projet" / "retard-amont.sh"
        script.parent.mkdir(parents=True)
        script.write_text(FAUX.format(appel=self.tmp / "appel", code=code), encoding="utf-8")
        script.chmod(0o755)
        return self.tmp / "config"

    def test_le_refus_du_script_partage_refuse_le_commit(self) -> None:
        fait = self.git("commit", "-q", "-m", "x", CLAUDE_CONFIG_DIR=str(self.config(1)))
        self.assertNotEqual(fait.returncode, 0)
        self.assertIn("refus du faux script", fait.stderr)

    def test_l_acceptation_laisse_passer_et_la_branche_est_transmise(self) -> None:
        fait = self.git("commit", "-q", "-m", "x", CLAUDE_CONFIG_DIR=str(self.config(0)))
        self.assertEqual(fait.returncode, 0, fait.stderr)
        self.assertEqual((self.tmp / "appel").read_text(encoding="utf-8").strip(), "main")

    def test_script_absent_se_dit_inconnu_sans_bloquer(self) -> None:
        fait = self.git("commit", "-q", "-m", "x", CLAUDE_CONFIG_DIR=str(self.tmp / "vide"))
        self.assertEqual(fait.returncode, 0, fait.stderr)
        self.assertIn("NON mesuré (INCONNU)", fait.stderr)

    def test_le_hook_ne_garde_aucune_copie_du_controle(self) -> None:
        code = [l for l in HOOK.read_text(encoding="utf-8").splitlines() if l.strip() and not l.lstrip().startswith("#")]
        self.assertTrue(any("retard-amont.sh" in l for l in code))
        self.assertEqual([l for l in code if COPIE.search(l)], [])


if __name__ == "__main__":
    unittest.main()
