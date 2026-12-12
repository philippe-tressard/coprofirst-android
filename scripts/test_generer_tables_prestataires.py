#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du générateur des tables de « Prestataires » :
`python3 -I scripts/test_generer_tables_prestataires.py`."""

import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import generer_tables_prestataires as g  # noqa: E402
from catalogue_de_test import RECOPIE  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent


def t(v):
    return {"source": "test", "valeur": v}


def notations(**remplace):
    base = {"etats": ["mauvais", "neutre", "excellent"],
            "parEtat": {"mauvais": {"libelle": "Mauvais", "badge": "badge-red"},
                        "neutre": {"libelle": "Neutre", "badge": "badge-gray"},
                        "excellent": {"libelle": "Excellent", "badge": "badge-green"}},
            "seuilsDeMoyenne": [{"borne": 2.5, "etat": "mauvais"}, {"borne": 4, "etat": "neutre"}],
            "etatAuDela": "excellent"}
    base.update(remplace)
    return base


def commentaire(**remplace):
    base = {"pointsForts": ["délai respecté", "travail soigné"], "pointsFaibles": ["retard"],
            "forme": {"prefixeForts": "Points forts : ", "prefixeFaibles": "Points faibles : ", "entreMotifs": ", ",
                      "finDeGroupe": ".", "entreGroupes": " ", "avantLibre": "\n"}}
    base.update(remplace)
    return base


RENDU = {"traduits": ["prefixeForts", "prefixeFaibles", "pointsForts", "pointsFaibles"],
         "prefixeSansEspaceFinale": True, "libreTelQuel": True}
CATALOGUE = {"Points forts :": "Strengths:", "Points faibles :": "Weaknesses:", "délai respecté": "on time",
             "travail soigné": "high-quality workmanship", "retard": "late",
             # Les libellés des tables de la fiche (#474), traduits par le même catalogue.
             "🏗️ Travaux": "🏗️ Works", "Interventions \"importantes\"": "\"Major\" works", "📄 Sous contrat": "📄 Under contract",
             "Mauvais": "Poor", "Neutre": "Neutral", "Excellent": "Excellent"}


def tables(**remplace):
    base = {
        "catalogueAnglais": RECOPIE,
        "typesPrestataire": t([{"val": "travaux", "label": "🏗️ Travaux", "desc": "Interventions \"importantes\""}]),
        "filtresContrat": t([{"val": "sous_contrat", "label": "📄 Sous contrat"}]),
        "notations": t(notations()),
        "commentaireAvis": t(commentaire()),
    }
    base.update(remplace)
    return base


class TablesPrestataires(unittest.TestCase):
    def test_les_deux_tables(self):
        texte = g.kotlin(tables(), "test.json")
        self.assertIn('TypePrestataire("travaux", "🏗️ Travaux", "Interventions \\"importantes\\""),', texte)
        self.assertIn('"sous_contrat" to "📄 Sous contrat",', texte)

    def test_ce_qui_change_de_forme_arrete(self):
        for casse in ({"typesPrestataire": t([])}, {"typesPrestataire": t([{"val": "x", "label": "X"}])},
                      {"filtresContrat": t(None)}, {"filtresContrat": t([{"label": "X"}])}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                g.kotlin(tables(**casse), "t")

    def test_les_notations(self):
        """#229 : libellé et teinte de chaque état, seuils de la moyenne, état au-delà."""
        texte = g.kotlin(tables(), "t")
        self.assertIn('"mauvais" to LibelleTeinte("Mauvais", "badge-red"),', texte)
        self.assertIn("4.0 to \"neutre\",", texte)
        self.assertIn('const val ETAT_AU_DELA = "excellent"', texte)

    def test_des_notations_mal_formees_arretent(self):
        for casse in ({"etats": []}, {"etats": ["mauvais", "mauvais"]},
                      {"parEtat": {"mauvais": {"libelle": "Mauvais", "badge": "badge-red"}}},
                      {"parEtat": {e: {"libelle": "X", "badge": "rouge"} for e in ("mauvais", "neutre", "excellent")}},
                      {"seuilsDeMoyenne": [{"borne": 4, "etat": "neutre"}, {"borne": 2.5, "etat": "mauvais"}]},
                      {"seuilsDeMoyenne": [{"borne": 2.5, "etat": "inconnu"}]}, {"etatAuDela": "parfait"}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                g.kotlin(tables(notations=t(notations(**casse))), "t")

    def test_les_motifs_et_la_forme_de_la_phrase(self):
        """#229 : les motifs à cocher et la forme de la phrase qu'ils composent (commentaireAvis)."""
        texte = g.kotlin(tables(), "t")
        self.assertIn('val pointsForts: List<String> = listOf("délai respecté", "travail soigné")', texte)
        self.assertIn('const val PREFIXE_FAIBLES = "Points faibles : "', texte)
        self.assertIn('const val AVANT_LIBRE = "\\n"', texte)

    def test_un_commentaire_mal_forme_arrete(self):
        forme = commentaire()["forme"]
        for casse in ({"pointsForts": []}, {"pointsFaibles": ["retard", "retard"]},
                      {"pointsForts": ["délai, respecté"]}, {"pointsFaibles": ["fini."]},
                      {"forme": {k: v for k, v in forme.items() if k != "avantLibre"}},
                      {"forme": dict(forme, prefixeForts="")}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                g.kotlin(tables(commentaireAvis=t(commentaire(**casse))), "t")

    def test_le_rendu_dans_la_langue_du_lecteur(self):
        """#483 : la règle publiée (`rendu`, RENDU_COMMENTAIRE) donne la pièce anglaise de chaque
        pièce française — le préfixe traduit SANS son espace finale, qui revient ensuite."""
        texte = g.kotlin(tables(commentaireAvis=t(commentaire(rendu=RENDU)), catalogueAnglais=t(CATALOGUE)), "t")
        for attendu in ('"Points forts : " to "Strengths: ",', '"Points faibles : " to "Weaknesses: ",',
                        '"délai respecté" to "on time",', '"retard" to "late",'):
            self.assertIn(attendu, texte)

    def test_ce_que_la_regle_ne_traduit_pas_reste_francais(self):
        """La table couvre chaque pièce de la phrase : ce que `traduits` ne nomme pas se rend tel quel."""
        texte = g.kotlin(tables(commentaireAvis=t(commentaire(rendu=dict(RENDU, traduits=["pointsForts"]))),
                                catalogueAnglais=t(CATALOGUE)), "t")
        for attendu in ('"délai respecté" to "on time",', '"retard" to "retard",',
                        '"Points forts : " to "Points forts : ",', '"Points faibles : " to "Points faibles : ",'):
            self.assertIn(attendu, texte)

    def test_sans_regle_publiee_le_rendu_est_vide(self):
        """#483 : une table d'avant la règle (tables < 1.16.0) : le commentaire se lit tel qu'enregistré."""
        self.assertIn("val renduAnglais: Map<String, String> = emptyMap()", g.kotlin(tables(), "t"))
        # La règle n'ajoute que `renduAnglais` : le reste de la génération est identique, à l'octet.
        avec = g.kotlin(tables(commentaireAvis=t(commentaire(rendu=RENDU)), catalogueAnglais=t(CATALOGUE)), "t")
        sans = g.kotlin(tables(catalogueAnglais=t(CATALOGUE)), "t")
        coupe = lambda texte: texte[:texte.index("    val renduAnglais")]  # noqa: E731
        self.assertEqual(coupe(sans), coupe(avec))

    def test_une_regle_inattendue_arrete(self):
        for rendu, catalogue in ((dict(RENDU, libreTelQuel=False), CATALOGUE),
                                 (dict(RENDU, traduits=["prefixeForts", "entreMotifs"]), CATALOGUE),
                                 (dict(RENDU, traduits=["pointsForts", "pointsForts"]), CATALOGUE),
                                 (dict(RENDU, prefixeSansEspaceFinale="oui"), CATALOGUE),
                                 (dict(RENDU, inconnu=True), CATALOGUE),
                                 (RENDU, {k: v for k, v in CATALOGUE.items() if k != "retard"}),
                                 (RENDU, dict(CATALOGUE, retard="")), (RENDU, None)):
            with self.assertRaises(g.TableInattendue, msg=f"{rendu} {catalogue}"):
                g.kotlin(tables(commentaireAvis=t(commentaire(rendu=rendu)), catalogueAnglais=t(catalogue)), "t")

    def test_un_motif_des_deux_listes_arrete_le_rendu(self):
        """Une pièce = une entrée : un motif fort ET faible n'aurait qu'une traduction."""
        with self.assertRaises(g.TableInattendue):
            g.kotlin(tables(commentaireAvis=t(commentaire(pointsFaibles=["retard", "travail soigné"], rendu=RENDU)),
                            catalogueAnglais=t(CATALOGUE)), "t")

    def test_le_plancher_se_genere(self):
        publiees = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        texte = g.kotlin(publiees, "tables-clients.json")
        for attendu in ('TypePrestataire("maintenance_depannage", ', 'TypePrestataire("gestion", ',
                        '"sans_contrat" to '):
            self.assertIn(attendu, texte)


if __name__ == "__main__":
    unittest.main()
