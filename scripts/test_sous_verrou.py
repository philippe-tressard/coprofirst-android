#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests de `scripts/sous-verrou.sh` (#55) : `python3 -I scripts/test_sous_verrou.py`.

Deux tâches lourdes lancées en même temps sous le verrou commun du poste
(`~/.claude/bin/verrou_poste.py`, claude-config#552) passent l'une après l'autre ; sans le
verrou (la CI), la commande tourne telle quelle ; son code de sortie est rendu. Arrêtée par son pid, la
tâche emporte tout ce qu'elle a lancé avant de rendre le verrou (#853) : Gradle ou l'émulateur lui survivaient.
"""

import os
import pathlib
import re
import signal
import subprocess
import sys
import tempfile
import time
import unittest

RACINE = pathlib.Path(__file__).resolve().parent.parent
ENVELOPPE = RACINE / "scripts" / "sous-verrou.sh"
VERROU = pathlib.Path.home() / ".claude" / "bin" / "verrou_poste.py"
# Une tâche qui note son début et sa fin dans un journal, avec une seconde entre les deux.
TACHE = ("import sys,time;j=open(sys.argv[1],'a');j.write(f'debut {time.time()}\\n');j.flush();"
         "time.sleep(1);j.write(f'fin {time.time()}\\n')")
# Une tâche qui lance comme les nôtres : un fils détaché (l'émulateur) puis un fils attendu (Gradle), qui notent leur pid.
LANCE_DEUX = 'nohup sleep 60 >/dev/null 2>&1 & echo $! >> "$1"; bash -c \'echo $$ >> "$1"; exec sleep 60\' - "$1"; echo suite'
SOURD = "nohup bash -c 'trap \"\" TERM; for i in $(seq 1 300); do sleep 0.2; done'"  # n'obéit pas à l'arrêt


def vit(pid: int) -> bool:
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        return False
    return True


@unittest.skipUnless(VERROU.is_file(), "le verrou commun du poste est absent (la CI) : rien à prouver ici")
class SousVerrou(unittest.TestCase):
    def setUp(self):
        self.dossier = tempfile.mkdtemp()
        self.env = dict(os.environ, VERROU_POSTE_DIR=self.dossier, VERROU_POSTE_ATTENTE="0.05")
        self.env.pop("VERROU_POSTE_TENU", None)

    def lancer(self, journal, env=None):
        return subprocess.Popen(
            ["bash", str(ENVELOPPE), "essai", "--", sys.executable, "-c", TACHE, journal],
            env=env or self.env, cwd=RACINE)

    def test_deux_lancements_simultanes_passent_l_un_apres_l_autre(self):
        journal = os.path.join(self.dossier, "journal")
        a, b = self.lancer(journal), self.lancer(journal)
        self.assertEqual((a.wait(30), b.wait(30)), (0, 0))
        lignes = [l.split() for l in pathlib.Path(journal).read_text().splitlines()]
        self.assertEqual([m for m, _ in lignes], ["debut", "fin", "debut", "fin"], "aucun chevauchement")
        self.assertLessEqual(float(lignes[1][1]), float(lignes[2][1]), "la seconde attend la fin de la première")

    def test_le_code_de_la_commande_est_rendu(self):
        r = subprocess.run(["bash", str(ENVELOPPE), "essai", "--", "bash", "-c", "exit 7"], env=self.env, cwd=RACINE)
        self.assertEqual(r.returncode, 7)

    def test_la_commande_recoit_ctrl_c_comme_sans_le_verrou(self):
        """#853 : lancée par `&`, elle ignorait SIGINT et SIGQUIT, et tout ce qu'elle lance avec elle : les contrôles rejoués sous
        le verrou (`pipeline.sh`) tombaient, et un Ctrl-C n'atteignait plus Gradle."""
        r = subprocess.run(["bash", str(ENVELOPPE), "essai", "--", sys.executable, "-c",
                            "import signal as s; print(s.SIG_IGN in map(s.getsignal, (s.SIGINT, s.SIGQUIT)))"],
                           env=self.env, cwd=RACINE, capture_output=True, text=True, timeout=20)
        self.assertEqual((r.returncode, r.stdout.strip()), (0, "False"))

    def arreter_par_son_pid(self, tache: str, envoi: int, **env) -> tuple[int, list[int]]:
        """La tâche lancée, ses deux fils nés, puis le signal à son seul pid : son code, et les fils encore là à sa sortie."""
        pids = pathlib.Path(self.dossier) / f"pids-{envoi}"
        p = subprocess.Popen(["bash", str(ENVELOPPE), "essai", "--", "bash", "-c", tache, "-", str(pids)],
                             env={**self.env, **env}, cwd=RACINE, stdout=subprocess.DEVNULL, start_new_session=True)
        fils = []
        try:
            fin = time.monotonic() + 20
            while len(fils) < 2:
                self.assertLess(time.monotonic(), fin, "les deux fils ne sont pas nés")
                time.sleep(0.05)
                fils = [int(n) for n in pids.read_text().split()] if pids.exists() else []
            os.kill(p.pid, envoi)
            code = p.wait(20)
            return code, [n for n in fils if vit(n)]
        finally:
            for n in [p.pid, *fils]:
                if vit(n):
                    os.kill(n, signal.SIGKILL)

    def test_arretee_par_son_pid_elle_emporte_ce_qu_elle_a_lance(self):
        for envoi in (signal.SIGTERM, signal.SIGINT, signal.SIGHUP):
            with self.subTest(envoi.name):
                self.assertEqual(self.arreter_par_son_pid(LANCE_DEUX, envoi), (128 + envoi, []))
        r = subprocess.run(["bash", str(ENVELOPPE), "essai", "--", "true"], env=self.env, cwd=RACINE, timeout=20)
        self.assertEqual(r.returncode, 0, "le verrou est rendu")

    def test_un_descendant_qui_refuse_l_arret_est_force(self):
        sourde = LANCE_DEUX.replace("nohup sleep 60", SOURD)
        self.assertIn(SOURD, sourde)
        self.assertEqual(self.arreter_par_son_pid(sourde, signal.SIGTERM, ATTENTE_DESCENDANTS="1"), (143, []))


class SansVerrou(unittest.TestCase):
    def test_sans_le_verrou_la_commande_tourne_telle_quelle(self):
        env = dict(os.environ, VERROU_POSTE="/introuvable/verrou_poste.py")
        env.pop("VERROU_POSTE_TENU", None)
        r = subprocess.run(["bash", str(ENVELOPPE), "essai", "--", "bash", "-c", "echo seule; exit 3"],
                           env=env, cwd=RACINE, capture_output=True, text=True)
        self.assertEqual((r.returncode, r.stdout.strip()), (3, "seule"))


# Une ligne qui LANCE Gradle (une mention dans un texte ou un motif ne compte pas).
LANCE_GRADLE = re.compile(r"^[ \t]*(?:exec[ \t]+|\S.*(?:&&|\|\||;)[ \t]*)?(?:\w+=\S*[ \t]+)*\./gradlew\b", re.MULTILINE)


class TachesLourdes(unittest.TestCase):
    """Les scripts du dépôt qui lancent Gradle ou l'émulateur passent par l'enveloppe."""

    def test_chaque_tache_lourde_prend_le_verrou(self):
        # Découverts, pas listés : tout script qui lance Gradle (16/11/2026 : un Gradle en
        # direct a tourné pendant un xcodebuild). Les autres passent par l'un d'eux.
        lourds = sorted(f.name for f in (RACINE / "scripts").glob("*.sh")
                        if LANCE_GRADLE.search(f.read_text(encoding="utf-8")))
        self.assertEqual(["construire-release.sh", "pipeline.sh", "tests-interface.sh"], lourds)
        for script in lourds:
            texte = (RACINE / "scripts" / script).read_text(encoding="utf-8")
            self.assertIn(f"exec bash scripts/sous-verrou.sh", texte, script)
            self.assertIn(f"-- bash scripts/{script}", texte, f"{script} se relance lui-même sous le verrou")


if __name__ == "__main__":
    unittest.main()
