#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Le contrôle avant CHAQUE envoi est dans le script de release, pas seulement dans le guide (#322).

`python3 -I scripts/test_release.py`. `construire-release.sh` construit les AAB, rejuge le
manifeste fusionné (#327), puis lance lui-même le contrôle avant soumission avec `--taguer`
(#4) ; sa dernière porte, `pret-a-envoyer.sh`, retire les AAB si le commit ne porte pas
l'étiquette `v<version>` que seul un contrôle vert pose. Ce test :

- joue `pret-a-envoyer.sh` dans un dépôt jetable : sans l'étiquette, refus et AAB retirés ;
  avec, AAB gardés ;
- pilote le contrôle : non déclarée dans coprofirst, ou illisible, aucune étiquette (#690) ;
- lit l'ordre de `construire-release.sh` : le build, puis le contrôle `--taguer`, puis la porte ;
- refuse qu'un texte versionné dise l'état PUBLIÉ lisible aux étiquettes (#410) : une étiquette
  dit « contrôlée et soumise » ; la publication se constate sur la piste, dans la Play Console
  (le pas « Constater la publication » du guide), que ce test exige aussi, aux libellés que la
  console affiche (lus le 19/12/2026) ;
- exige que l'invitation des testeurs fasse s'inscrire AVANT d'installer : Google compte les
  inscrits, et la console ne dit pas si un testeur entré par la fiche seule en est (#387).
"""

from __future__ import annotations

import contextlib
import io
import os
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import controle_avant_soumission as controle  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
INVITATION = RACINE / "docs" / "play-store" / "invitation-testeurs.md"
#: Ce que la Play Console affiche d'une version servie sur la piste (#410, lus le 19/12/2026).
LIBELLES_DE_LA_CONSOLE = ("« **Disponible pour certains testeurs** »", "« **Aucune modification non publiée** »")
LIENS = {"groupe": "[lien du groupe Google]", "inscription": "[lien d'inscription du test fermé]",
         "fiche": "[lien de la fiche du Play Store]"}


def ordre_des_liens(texte: str) -> list[str]:
    """Les liens de l'invitation, dans l'ordre où le testeur les ouvre (le premier de chacun)."""
    return sorted((n for n, lien in LIENS.items() if lien in texte), key=lambda n: texte.index(LIENS[n]))
PORTE = RACINE / "scripts" / "pret-a-envoyer.sh"
RELEASE = RACINE / "scripts" / "construire-release.sh"
GUIDE = RACINE / "docs" / "play-store" / "guide-philippe.md"
# « publié » et « étiquette » (ou `git tag`) dans la même phrase (un point suivi d'un blanc la finit), sans
# « jamais » entre les deux (#410). Seul « jamais » neutralise : écrire « en ligne » plutôt que « pas publiée ».
PUBLIE_AUX_ETIQUETTES = re.compile(
    r"(?i)(publi[ée]e?s?|état publié)(?:(?!jamais|\.\s|\n\n).){0,80}?(étiquette|git tag)"
    r"|(étiquette|git tag)(?:(?!jamais|\.\s|\n\n).){0,80}?(état publié|publi[ée]e?s?\b)", re.S)
# Joué par le pre-commit, git exporte GIT_DIR, GIT_INDEX_FILE… : le dépôt jetable ne doit pas les hériter.
SANS_GIT = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}


def git(dossier: pathlib.Path, *args: str) -> None:
    subprocess.run(["git", "-c", "user.name=essai", "-c", "user.email=essai@example.invalid", *args],
                   cwd=dossier, check=True, capture_output=True, env=SANS_GIT)


class PorteDEnvoi(unittest.TestCase):
    def setUp(self):
        self.dossier = pathlib.Path(tempfile.mkdtemp())
        git(self.dossier, "init", "-q")
        git(self.dossier, "commit", "-q", "--allow-empty", "-m", "essai")
        self.aab = self.dossier / "app-release.aab"
        self.aab.write_bytes(b"aab")

    def tearDown(self):
        shutil.rmtree(self.dossier)

    def porte(self, controle: str = "0") -> subprocess.CompletedProcess:
        return subprocess.run(["bash", str(PORTE), controle, "0.8.9", str(self.aab)], cwd=self.dossier,
                              capture_output=True, text=True, env=SANS_GIT)

    def test_vert_sans_etiquette_les_aab_sont_retires(self):
        self.assertEqual(self.porte().returncode, 1)
        self.assertFalse(self.aab.exists())

    def test_vert_avec_une_autre_etiquette_ne_suffit_pas(self):
        git(self.dossier, "tag", "v0.8.8")
        self.assertEqual(self.porte().returncode, 1)
        self.assertFalse(self.aab.exists())

    def test_rouge_avec_l_etiquette_les_aab_sont_retires(self):
        # Une relance sur un commit déjà étiqueté : « existe déjà », le contrôle sort rouge.
        git(self.dossier, "tag", "-a", "v0.8.9", "-m", "soumise")
        self.assertEqual(self.porte("1").returncode, 1)
        self.assertFalse(self.aab.exists())

    def test_inconnu_les_aab_sont_retires(self):
        git(self.dossier, "tag", "-a", "v0.8.9", "-m", "soumise")
        self.assertEqual(self.porte("2").returncode, 2)
        self.assertFalse(self.aab.exists())

    def test_vert_avec_l_etiquette_les_aab_restent(self):
        git(self.dossier, "tag", "-a", "v0.8.9", "-m", "soumise")
        self.assertEqual(self.porte("0").returncode, 0)
        self.assertTrue(self.aab.exists())


class EtiquetteApresDeclaration(unittest.TestCase):
    """L'étiquette ne se pose que sur une version déclarée dans coprofirst (#690), tout le reste vert."""

    def taguer_si(self, verdict: tuple[int, list[str]]) -> tuple[int, int]:
        vert = (controle.OK, ["vert"])
        with mock.patch.multiple(controle, commit_soumis=lambda: (controle.OK, ["commit"], "a" * 40),
                                 version=lambda: "0.8.9", executions_ci=lambda sha: [], verdict_ci=lambda *_: vert,
                                 verdict_script=lambda *_: vert, verdict_notes=lambda *_: vert,
                                 tickets_bloquants=lambda: vert, taguer=mock.DEFAULT) as doublures, \
                mock.patch.object(controle.declaration_serveur, "controler", return_value=verdict) as lue, \
                contextlib.redirect_stdout(io.StringIO()):
            doublures["taguer"].return_value = vert
            code = controle.main(["--taguer"])
        lue.assert_called_once_with("0.8.9", "a" * 40)
        return code, doublures["taguer"].call_count

    def test_declaree_l_etiquette_se_pose(self):
        self.assertEqual(self.taguer_si((controle.OK, ["déclarée"])), (controle.OK, 1))

    def test_non_declaree_ou_illisible_aucune_etiquette(self):
        for code in (controle.ROUGE, controle.INCONNU):
            with self.subTest(code=code):
                self.assertEqual(self.taguer_si((code, ["non"])), (code, 0))


class OrdreDeLaRelease(unittest.TestCase):
    def test_build_puis_controle_puis_porte(self):
        texte = RELEASE.read_text(encoding="utf-8")
        reperes = [":app:bundleRelease", "python3 -I scripts/controle_avant_soumission.py --taguer",
                   "bash scripts/pret-a-envoyer.sh"]
        positions = [texte.find(r) for r in reperes]
        self.assertNotIn(-1, positions, f"construire-release.sh ne porte pas {reperes}")
        self.assertEqual(positions, sorted(positions), "l'ordre doit être : build, contrôle --taguer, porte")



def textes_versionnes() -> list[pathlib.Path]:
    sortie = subprocess.run(["git", "ls-files", "*.md", ".claude/*.md"], cwd=RACINE, capture_output=True,
                            text=True, check=True, env=SANS_GIT).stdout.split()
    if not sortie:
        raise AssertionError("git ls-files n'a rien rendu : le contrôle ne prouverait rien (INCONNU)")
    return [RACINE / f for f in sortie if not f.startswith("contrat/") and (RACINE / f).exists()]


class PublicationConstatee(unittest.TestCase):
    """Une étiquette dit « soumise », jamais « publiée » (#410, pendant de coprofirst-ios#426)."""

    def test_le_motif_refuse_la_phrase_fautive_et_laisse_la_vraie(self):
        fautives = ["L'état publié se lit dans les étiquettes : `git tag -l 'v*'`",
                    "l'état publié : git tag -l 'v*'",
                    "Les étiquettes `v<version>` sont les versions publiées",
                    "L'état publié se lit, voir guide-philippe.md, dans les étiquettes v0.8.N"]
        justes = ["Une étiquette dit « contrôlée et soumise », jamais publiée : la publication se constate.",
                  "Les étiquettes `v<version>` sont les versions soumises, les seules que ces scripts lisent ;"]
        for f in fautives:
            self.assertRegex(f, PUBLIE_AUX_ETIQUETTES)
        for j in justes:
            self.assertNotRegex(j, PUBLIE_AUX_ETIQUETTES)

    def test_aucun_texte_ne_lit_la_publication_aux_etiquettes(self):
        fautes = [f"{f.relative_to(RACINE)}: {m.group(0)!r}" for f in textes_versionnes()
                  for m in PUBLIE_AUX_ETIQUETTES.finditer(f.read_text(encoding="utf-8"))]
        self.assertEqual(fautes, [], "une étiquette dit « soumise » ; la publication se constate (#410)")

    def test_le_guide_porte_le_pas_qui_constate(self):
        guide = " ".join(GUIDE.read_text(encoding="utf-8").split())
        self.assertIn("**Constater la publication**", guide)
        for libelle in LIBELLES_DE_LA_CONSOLE:
            self.assertIn(libelle, guide, "le libellé que la console affiche (#410)")

    def test_l_invitation_fait_s_inscrire_avant_d_installer(self):
        invitation = INVITATION.read_text(encoding="utf-8")
        self.assertEqual(ordre_des_liens(invitation), ["groupe", "inscription", "fiche"])
        self.assertEqual(ordre_des_liens("[lien du groupe Google] [lien de la fiche du Play Store] "
                                         "[lien d'inscription du test fermé]"), ["groupe", "fiche", "inscription"])


if __name__ == "__main__":
    unittest.main()
