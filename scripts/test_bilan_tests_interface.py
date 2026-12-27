#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du bilan des tests d'interface : `python3 -I scripts/test_bilan_tests_interface.py`."""

import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import bilan_tests_interface as b  # noqa: E402

RAPPORT = """<testsuite>
  <testcase classname="a.FilTest" name="vite" time="1.5"/>
  <testcase classname="a.FilTest" name="lent" time="12.25"><failure message="Condition still not satisfied after 10000 ms">x</failure></testcase>
  <testcase classname="a.ProfilTest" name="moyen" time="4"/>
</testsuite>"""


class Bilan(unittest.TestCase):
    def test_echecs_puis_les_plus_lents_et_le_delai(self):
        with tempfile.TemporaryDirectory() as d:
            (pathlib.Path(d) / "r.xml").write_text(RAPPORT, encoding="utf-8")
            texte = b.bilan(pathlib.Path(d), 10_000)
        self.assertIn("- `a.FilTest.lent` — Condition still not satisfied after 10000 ms", texte)
        self.assertIn("délai commun d'attente : 10 s", texte)
        lignes = [l for l in texte.splitlines() if l.startswith("| `")]
        self.assertEqual(["| `a.FilTest.lent` | 12.2 s |", "| `a.ProfilTest.moyen` | 4.0 s |", "| `a.FilTest.vite` | 1.5 s |"], lignes)

    def test_sans_rapport_inconnu(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertIn("INCONNU", b.bilan(pathlib.Path(d), 10_000))

    def test_un_test_passe_au_rejeu_se_dit_et_les_lents_du_premier_passage_restent(self):
        premier = '<testsuite><testcase classname="a.T" name="t" time="40"><failure>délai</failure></testcase>' \
                  '<testcase classname="a.T" name="lent" time="90"/></testsuite>'
        with tempfile.TemporaryDirectory() as d:
            for nom, contenu in (("androidTest-results", '<testsuite><testcase classname="a.T" name="t" time="4"/></testsuite>'),
                                 (b.PREMIER_PASSAGE, premier)):
                (pathlib.Path(d) / nom).mkdir()
                (pathlib.Path(d) / nom / "TEST-x.xml").write_text(contenu, encoding="utf-8")
            texte = b.bilan(pathlib.Path(d) / "androidTest-results")
        self.assertIn("- `a.T.t` — délai — **passé, rejoué seul**", texte)
        self.assertIn("| `a.T.lent` | 90.0 s |", texte)

    def test_le_delai_se_lit_dans_le_geste(self):
        self.assertIsNotNone(b.delai_commun_ms())


# Le rapport réel de la PR #476 (run 48611918076, job de la montre) : l'instrumentation tombée
# avant le premier test, Gradle à 0 (#477).
TOMBE_476 = """<?xml version='1.0' encoding='UTF-8' ?>
<testsuites tests="1" failures="1" errors="0" skipped="0" time="0.000">
  <testsuite name="android-test" tests="1" failures="1" errors="0" skipped="0" time="0.000">
    <testcase name="testRunFailed" classname="android-test" time="0.000">
      <failure>Test run failed to complete. Instrumentation run failed due to Process crashed.</failure>
    </testcase>
  </testsuite>
</testsuites>"""
VERTS = '<testsuites><testsuite tests="2"><testcase classname="a.T" name="un"/><testcase classname="a.T" name="deux"/></testsuite></testsuites>'


class Juge(unittest.TestCase):
    def juger(self, *contenus, depuis=None):
        with tempfile.TemporaryDirectory() as d:
            for i, contenu in enumerate(contenus):
                (pathlib.Path(d) / f"TEST-{i}.xml").write_text(contenu, encoding="utf-8")
            return b.juger(pathlib.Path(d), depuis)[0]

    def test_instrumentation_tombee_de_476_refusee(self):
        self.assertEqual(b.REFUS, self.juger(TOMBE_476))

    def test_zero_test_refuse(self):
        self.assertEqual(b.REFUS, self.juger('<testsuite tests="0" failures="0"></testsuite>'))

    def test_tout_saute_refuse(self):
        self.assertEqual(b.REFUS, self.juger('<testsuite><testcase classname="a" name="b"><skipped/></testcase></testsuite>'))

    def test_tests_verts_passent(self):
        self.assertEqual(b.OK, self.juger(VERTS))

    def test_verts_puis_instrumentation_tombee_refuse(self):
        self.assertEqual(b.REFUS, self.juger(VERTS.replace("</testsuite>", '<testcase name="testRunFailed" classname="android-test"><failure>x</failure></testcase></testsuite>')))

    def test_un_appareil_sans_test_parmi_d_autres_refuse(self):
        self.assertEqual(b.REFUS, self.juger(VERTS, '<testsuite tests="0"/>'))

    def test_un_echec_que_gradle_aurait_tu_refuse(self):
        self.assertEqual(b.REFUS, self.juger(RAPPORT))

    def test_sans_rapport_inconnu(self):
        self.assertEqual(b.INCONNU, self.juger())

    def test_dossier_absent_inconnu(self):
        self.assertEqual(b.INCONNU, b.juger(pathlib.Path("/dossier/absent"))[0])

    def test_xml_illisible_inconnu_jamais_ok(self):
        self.assertEqual(b.INCONNU, self.juger(VERTS, "<testsuite><testcase"))

    def test_rapport_d_une_autre_execution_ignore(self):
        self.assertEqual(b.INCONNU, self.juger(VERTS, depuis=4_000_000_000))


if __name__ == "__main__":
    unittest.main()
