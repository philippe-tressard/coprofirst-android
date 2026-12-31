#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests de `scripts/tests-interface.sh` (#836) : `python3 -I scripts/test_tests_interface.py`.

Le 31/12/2026, le script a attendu 26 minutes un émulateur qui n'existait plus, en tenant le
verrou du poste. Ici, un faux SDK (adb, emulator) et un faux `ps` : l'émulateur meurt, se tait,
s'éteint ou refuse de s'arrêter, et le script rend la main en temps borné, avec sa raison.
"""

import os
import pathlib
import shutil
import signal
import subprocess
import tempfile
import threading
import unittest

SCRIPT = pathlib.Path(__file__).resolve().parent / "tests-interface.sh"
PATIENCE = 60  # secondes, large pour un poste chargé : l'ancien script attendait des dizaines de minutes
EXECUTEUR = "essai.Executeur"
# L'émulateur est le processus dont `pid` porte le numéro ; `repond` dit qu'adb le voit.
# Le faux `ps` coupe `comm` à 16 caractères, comme celui de macOS : c'est ce qui le cachait.
FAUX = {
    "bin/ps": """p=$(cat "$ETAT/pid" 2>/dev/null) && kill -0 "$p" 2>/dev/null && for c in $(tr ',' ' ' <<< "$*"); do
  q=/opt/homebrew/sdk/emulator/qemu-system-aarch64-headless
  case $c in pid=) printf '%s ' "$p" ;; comm=) printf '%.16s ' "$q" ;; args=) printf '%s -avd coprofirst\\n' "$q" ;; esac
done; true""",
    "sdk/emulator/emulator": """echo x >> "$ETAT/lancements"
[ "$SCENARIO" = meurt ] && { echo "PANIC: Missing AVD" >&2; exit 1; }
[ "$SCENARIO" = tenace ] && trap '' TERM
echo $$ > "$ETAT/pid"; touch "$ETAT/repond"
while :; do sleep 0.1; done""",
    "sdk/platform-tools/adb": """[ "$SCENARIO" = fige ] && exec sleep 120
kill -0 "$(cat "$ETAT/pid" 2>/dev/null)" 2>/dev/null && [ -e "$ETAT/repond" ] || { echo "error: no devices" >&2; exit 1; }
case "$*" in
  get-state) echo device ;;
  *sys.boot_completed*) echo 1 ;;
  *"am instrument"*) touch "$ETAT/joue"; [ "$SCENARIO" = tombe ] && kill -KILL "$(cat "$ETAT/pid")"; true ;;
  *"cat /data"*) [ -e "$ETAT/joue" ] && printf 'OK (1 test)\\nINSTRUMENTATION_CODE: -1\\n' ;;
  "emu kill") [ "$SCENARIO" = tenace ] || kill -TERM "$(cat "$ETAT/pid")" ;;
esac""",
    "gradlew": "true",
}


class TestsInterface(unittest.TestCase):
    def setUp(self):
        self.d = pathlib.Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.d, ignore_errors=True)
        for chemin, corps in FAUX.items():
            fichier = self.d / chemin
            fichier.parent.mkdir(parents=True, exist_ok=True)
            fichier.write_text("#!/bin/bash\n" + corps + "\n")
            fichier.chmod(0o755)
        (self.d / "scripts").mkdir()
        shutil.copy(SCRIPT, self.d / "scripts")
        (self.d / "app").mkdir()
        (self.d / "app/build.gradle.kts").write_text(f'testInstrumentationRunner = "{EXECUTEUR}"\n')
        self.etat = self.d / "etat"
        self.etat.mkdir()

    def autre_emulateur(self) -> subprocess.Popen:
        """Un émulateur déjà là, lancé par un autre, qui ne répond pas à adb."""
        p = subprocess.Popen(["sleep", "300"])
        self.addCleanup(p.wait)
        self.addCleanup(p.kill)
        (self.etat / "pid").write_text(str(p.pid))
        return p

    def jouer(self, scenario="", **bornes):
        env = {**os.environ, "PATH": f"{self.d}/bin:{os.environ['PATH']}", "ANDROID_HOME": f"{self.d}/sdk", "JAVA_HOME": "/",
               "VERROU_POSTE_TENU": "1", "ETAT": str(self.etat), "SCENARIO": scenario,
               "ATTENTE_EMULATEUR": "3", "ATTENTE_ARRET": "1", "ATTENTE_RESULTAT": "8", "ATTENTE_ADB": "1", **bornes}
        p = subprocess.Popen(["bash", "scripts/tests-interface.sh"], cwd=self.d, env=env, text=True,
                             stdout=subprocess.PIPE, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            sortie, _ = p.communicate(timeout=PATIENCE)
        except subprocess.TimeoutExpired:
            self.fail(f"« {scenario or 'nominal'} » : toujours en attente après {PATIENCE} s, verrou du poste tenu")
        finally:
            try:
                os.killpg(p.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
        return p.returncode, sortie

    def lancements(self) -> int:
        f = self.etat / "lancements"
        return len(f.read_text().split()) if f.exists() else 0

    def eteint(self) -> bool:
        try:
            os.kill(int((self.etat / "pid").read_text()), 0)
        except ProcessLookupError:
            return True
        return False

    def test_un_emulateur_qui_repond_joue_les_tests_puis_s_eteint(self):
        code, sortie = self.jouer()
        self.assertEqual(code, 0, sortie)
        self.assertEqual(self.lancements(), 1)
        self.assertTrue(self.eteint(), "le verrou n'est rendu qu'émulateur éteint : le suivant le croirait démarré")

    def test_un_emulateur_mort_au_lancement_se_dit_avec_sa_raison(self):
        code, sortie = self.jouer("meurt")
        self.assertEqual(code, 2, sortie)
        self.assertIn("PANIC: Missing AVD", sortie)
        self.assertEqual(self.lancements(), 1, "le relancer en boucle ne le répare pas")

    def test_un_emulateur_muet_arrete_l_attente_et_n_est_pas_tue(self):
        autre = self.autre_emulateur()
        code, sortie = self.jouer()
        self.assertEqual(code, 2, sortie)
        self.assertIn("sys.boot_completed", sortie)
        self.assertIsNone(autre.poll(), "il n'a pas été démarré ici")
        self.assertEqual(self.lancements(), 0, "deux émulateurs du même AVD ne tournent pas ensemble")

    def test_adb_fige_n_empeche_pas_la_borne(self):
        self.autre_emulateur()
        self.assertEqual(self.jouer("fige")[0], 2)

    def test_un_emulateur_qui_s_eteint_n_est_pas_pris_pour_demarre(self):
        autre = self.autre_emulateur()
        fin = threading.Timer(1.5, lambda: (autre.kill(), autre.wait()))
        fin.start()
        self.addCleanup(fin.join)
        code, sortie = self.jouer(ATTENTE_EMULATEUR="12")
        self.assertEqual((code, self.lancements()), (0, 1), sortie)

    def test_un_emulateur_tombe_pendant_les_tests_se_dit_aussitot(self):
        code, sortie = self.jouer("tombe", ATTENTE_RESULTAT="600")
        self.assertEqual(code, 2, sortie)
        self.assertIn("INCONNU", sortie)

    def test_un_emulateur_qui_refuse_l_arret_est_force(self):
        code, sortie = self.jouer("tenace")
        self.assertEqual(code, 0, sortie)
        self.assertTrue(self.eteint())


if __name__ == "__main__":
    unittest.main()
