#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""La fiche du Play Store tient dans les limites de Google (#31) :
`python3 -I scripts/test_fiche_play.py`.

Nom : 30 caractères ; description courte : 80 ; description complète : 4000. Une fiche
qui déborde serait refusée à la saisie : elle se refuse ici, avant. Et elle ne promet
pas ce que l'app ne tient pas : la mesure d'audience existe, elle se dit ; et ce que
l'app dit elle-même s'ajouter « depuis le site » (ses libellés, « s'ajoutent… site »)
ne se nomme, dans la fiche, qu'au fil d'un verbe de lecture — « avec photos et
documents » promettait de les joindre (#318).

La fiche anglaise (`fiche-en.md`, servie en en-GB et en-US, #591) suit la française : mêmes
limites, rien d'Apple, aucune traduction retirée du glossaire du serveur, chaque terme du
glossaire que dit un champ français dit dans le champ anglais par une forme admise (sauf
`HORS_GLOSSAIRE`, déclaré), autant de puces et de paragraphes — l'une ne change pas sans l'autre.
"""

import json
import pathlib
import re
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from test_traductions import GLOSSAIRE, formes_retirees, motif_anglais, normal, termes_employes  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent
FICHE = RACINE / "docs" / "play-store" / "fiche.md"
FICHE_EN = RACINE / "docs" / "play-store" / "fiche-en.md"
RESSOURCES = RACINE / "app" / "src" / "main" / "res" / "values"
# Ce qui se fait au site s'y dit ainsi : « Les photos et les documents s'ajoutent depuis le site. »
AJOUT_AU_SITE = re.compile(r"(?:Les?|La|L')\s*(\w+)(?: et (?:les?|la|l')\s*(\w+))? s\\?'ajoutent?\b[^<]*\bsite\b")
LECTURE = re.compile(r"\b(consultez|voyez|retrouvez|lisez|regardez|ouvrez)\b", re.I)
LIMITES = {"nom": 30, "courte": 80, "complete": 4000}
APPLE = ("Face ID", "iPhone", "iPad", "App Store")
#: (champ, code du glossaire) → pourquoi le mot français n'y dit pas la notion du glossaire.
HORS_GLOSSAIRE = {
    ("complete", "resolution"): "la fin d'une panne (« until it is resolved »), pas une décision d'assemblée",
}


def champs(texte: str) -> dict[str, str]:
    """Chaque bloc ``` qui suit une marque `<!-- champ:nom -->`, sans ses retours finaux."""
    return {m.group(1): m.group(2).rstrip("\n")
            for m in re.finditer(r"<!-- champ:([a-z]+) -->\s*```\n(.*?)```", texte, flags=re.S)}


def ajouts_au_site(ressources: str) -> set[str]:
    """Les noms que les libellés de l'app disent s'ajouter au site (photos, documents…)."""
    return {n.lower() for m in AJOUT_AU_SITE.finditer(ressources) for n in m.groups() if n}


def promesses(complete: str, noms: set[str]) -> list[str]:
    """Les propositions de la fiche qui nomment l'un d'eux sans verbe de lecture."""
    propositions = re.split(r"[,;:.\n•]", complete)
    return [p.strip() for p in propositions
            if any(re.search(rf"\b{n}\b", p, re.I) for n in noms) and not LECTURE.search(p)]


def termes_manquants(fr: str, en: str, glossaire: dict, champ: str, hors: dict) -> list[str]:
    """Les termes du glossaire qu'un champ français dit et que l'anglais ne dit par aucune forme admise."""
    texte = normal(en)
    return [code for code, _, admises in termes_employes(fr, glossaire)
            if (champ, code) not in hors and not any(motif_anglais(a).search(texte) for a in admises)]


def structure(texte: str) -> tuple[int, int]:
    """(puces, paragraphes) d'une description."""
    return texte.count("•"), len([p for p in texte.split("\n\n") if p.strip()])


def lire_ressources() -> str:
    fichiers = sorted(RESSOURCES.glob("strings*.xml"))
    if not fichiers:
        raise AssertionError(f"INCONNU : aucune ressource dans {RESSOURCES}")
    return "\n".join(f.read_text(encoding="utf-8") for f in fichiers)


class FichePlay(unittest.TestCase):
    def setUp(self):
        self.champs = champs(FICHE.read_text(encoding="utf-8"))
        self.anglais = champs(FICHE_EN.read_text(encoding="utf-8"))
        self.glossaire = json.loads((RACINE / GLOSSAIRE).read_text(encoding="utf-8"))["termes"]

    def test_chaque_champ_est_la_et_tient_dans_sa_limite(self):
        for fiche in (self.champs, self.anglais):
            self.assertEqual(set(fiche), set(LIMITES))
            for nom, limite in LIMITES.items():
                self.assertTrue(fiche[nom].strip(), nom)
                self.assertLessEqual(len(fiche[nom]), limite, nom)

    def test_rien_d_apple_ni_de_promesse_fausse(self):
        complete = self.champs["complete"]
        for mot in (*APPLE, "aucune mesure d'audience"):
            self.assertNotIn(mot, complete)
        self.assertIn("refuser dans votre profil", complete)
        for mot in (*APPLE, "no audience measurement"):
            self.assertNotIn(mot, self.anglais["complete"])
        self.assertIn("refuse this in your profile", self.anglais["complete"])

    def test_la_remontee_des_bugs_a_l_editeur_se_dit(self):
        """Un dossier « Bug » peut partir chez l'éditeur (#704) : la fiche ne dit jamais que rien n'y va."""
        for fiche, faux, exception in (
            (self.champs, "pas par l'éditeur", "un dossier « Bug » et vos réponses sont aussi transmis à l'éditeur"),
            (self.anglais, "not by the app's publisher", "a “Bug” case and your replies are also sent to the publisher"),
        ):
            self.assertNotIn(faux, fiche["complete"])
            self.assertIn(exception, fiche["complete"])

    def test_la_fiche_anglaise_suit_la_francaise(self):
        self.assertEqual(self.anglais["nom"], self.champs["nom"])
        self.assertEqual(structure(self.anglais["complete"]), structure(self.champs["complete"]))
        for champ in ("courte", "complete"):
            self.assertEqual(formes_retirees(self.anglais[champ], self.glossaire), [], champ)
            self.assertEqual(termes_manquants(self.champs[champ], self.anglais[champ], self.glossaire,
                                              champ, HORS_GLOSSAIRE), [], champ)
        servies = {(c, code) for c in ("courte", "complete") for code, _, _ in termes_employes(self.champs[c], self.glossaire)}
        self.assertEqual([h for h in HORS_GLOSSAIRE if h not in servies], [], "une exception qui ne sert plus")

    def test_un_ecart_de_l_anglais_se_voit(self):
        glossaire = {"badge": {"fr": "badge", "en": "access fob", "retirees": ["fob"]},
                     "affaire": {"fr": "dossier", "en": "case"}}
        self.assertEqual(termes_manquants("Dossiers et badges", "Cases and access fobs", glossaire, "c", {}), [])
        self.assertEqual(termes_manquants("Dossiers et badges", "Files and access fobs", glossaire, "c", {}), ["affaire"])
        self.assertEqual(formes_retirees("your fobs", glossaire), ["fob"])
        self.assertNotEqual(structure("A\n\n• b\n• c"), structure("A\n\n• b"))

    def test_rien_de_ce_qui_s_ajoute_au_site_n_est_promis(self):
        noms = ajouts_au_site(lire_ressources())
        self.assertTrue({"photos", "documents"} <= noms, noms)  # le contrôle lit bien les libellés
        self.assertEqual(promesses(self.champs["complete"], noms), [])

    def test_une_promesse_de_joindre_se_voit(self):
        noms = ajouts_au_site("<string name=\"x_au_site\">Les photos et les documents s\\'ajoutent depuis le site.</string>")
        self.assertEqual(noms, {"photos", "documents"})
        avant = "• Affaires : signalez une panne, suivez-la jusqu'à sa résolution, avec photos et documents."
        apres = "• Affaires : signalez une panne et suivez-la ; consultez ses photos et ses documents."
        self.assertEqual(promesses(avant, noms), ["avec photos et documents"])
        self.assertEqual(promesses(apres, noms), [])

    def test_un_champ_trop_long_se_voit(self):
        trop = champs("<!-- champ:nom -->\n```\n" + "x" * 31 + "\n```")
        self.assertGreater(len(trop["nom"]), LIMITES["nom"])


if __name__ == "__main__":
    unittest.main()
