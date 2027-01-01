#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du juge des réponses simulées : `python3 -I scripts/test_verifier_fixtures.py`."""

import json
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import verifier_fixtures as v  # noqa: E402

SCHEMAS = {
    "Lot": {"type": "object", "required": ["id", "type"], "properties": {
        "id": {"type": "integer"}, "type": {"type": "string", "enum": ["appartement", "cave"]},
        "etage": {"anyOf": [{"type": "integer"}, {"type": "null"}]},
        "cree_le": {"type": "string", "format": "date-time"},
        "livre_le": {"anyOf": [{"type": "string", "format": "date-time"}, {"type": "null"}]},
        "note": {"type": "string"}}},
}


def fichier(declaration: str, corps: str) -> dict[str, str]:
    return {"F.kt": f'    /** GET /lots {declaration}. */\n    const val LOTS = """{corps}"""\n'}


class JugeDesFixtures(unittest.TestCase):
    def test_conforme(self):
        self.assertEqual(v.verifier(fichier("→ `[Lot]`", '[{"id": 1, "type": "cave", "etage": null}]'), SCHEMAS), [])
        self.assertEqual(v.verifier(fichier("→ erreur", '{"detail": "Non."}'), SCHEMAS), [])

    def test_ce_que_le_serveur_ne_sert_pas_echoue(self):
        cas = {
            "champ inconnu": ("→ `Lot`", '{"id": 1, "type": "cave", "nom": "x"}'),
            "requis absent": ("→ `Lot`", '{"id": 1}'),
            "hors énumération": ("→ `Lot`", '{"id": 1, "type": "garage"}'),
            "type faux": ("→ `Lot`", '{"id": "1", "type": "cave"}'),
            "booléen pour un entier": ("→ `Lot`", '{"id": true, "type": "cave"}'),
            "liste pour un objet": ("→ `Lot`", '[{"id": 1, "type": "cave"}]'),
            "sans déclaration": ("", '{"id": 1, "type": "cave"}'),
            "schéma inconnu": ("→ `Inconnu`", "{}"),
            "erreur sans detail": ("→ erreur", '{"message": "x"}'),
            "modèle Kotlin": ("→ `Lot`", '{"id": $id, "type": "cave"}'),
            "JSON illisible": ("→ `Lot`", "{id: 1}"),
        }
        for nom, (declaration, corps) in cas.items():
            self.assertTrue(v.verifier(fichier(declaration, corps), SCHEMAS), nom)

    def test_un_horodatage_se_sert_avec_son_fuseau(self):
        # #552 : le serveur ajoute « Z » à toute date ; un horodatage nu ne se sert pas, champ date-time ou texte.
        for valeur in ("2026-11-12T09:00:00Z", "2026-11-12T09:00:00.123456Z", "2026-11-12T10:00:00+01:00"):
            self.assertEqual(v.verifier(fichier("→ `Lot`", f'{{"id": 1, "type": "cave", "cree_le": "{valeur}"}}'), SCHEMAS), [], valeur)
        self.assertEqual(v.verifier(fichier("→ `Lot`", '{"id": 1, "type": "cave", "note": "2026-11-12"}'), SCHEMAS), [])
        for champ in ("cree_le", "livre_le", "note"):
            for valeur in ("2026-11-12T09:00:00", "2026-11-12T09:00"):
                erreurs = v.verifier(fichier("→ `Lot`", f'{{"id": 1, "type": "cave", "{champ}": "{valeur}"}}'), SCHEMAS)
                self.assertEqual(len(erreurs), 1, (champ, valeur, erreurs))
                self.assertIn("sans fuseau", erreurs[0])

    def test_un_horodatage_nu_se_refuse_aussi_hors_des_reponses(self):
        nus = ['compte(1, "2026-11-06T08:00:00", aide = null)', 'jour("2026-06-02T18:40")',
               '"cree_le": "2026-11-0${id}T09:00:00",']
        for ligne in nus:
            self.assertEqual(len(v.horodatages_nus({"F.kt": ligne})), 1, ligne)
        # Une réponse jugée ne se signale qu'une fois, par le juge des réponses ; la ligne d'après garde son numéro.
        texte = '    /** → `Lot`. */\n    const val A = """{"id": 1,\n "cree_le": "2026-11-06T08:00:00"}"""\n x("2026-11-06T08:00")\n'
        self.assertEqual([e.split(" : ")[1] for e in v.horodatages_nus({"F.kt": texte})], ["4"])
        for ligne in ('compte(1, "2026-11-06T08:00:00Z")', '"cree_le": "2026-11-0${id}T09:00:00Z"', 'jour("2027-03-31")',
                      'jour("2026-06-02T18:40:00+02:00")'):
            self.assertEqual(v.horodatages_nus({"F.kt": ligne}), [], ligne)

    def test_une_reponse_du_meme_fichier_se_cite(self):
        texte = ('    /** → `Lot`. */\n    const val A = """{"id": 1, "type": "cave"}"""\n'
                 '    /** → `[Lot]`. */\n    const val B = """[$A, ${A}]"""\n')
        self.assertEqual(v.verifier({"F.kt": texte}, SCHEMAS), [])

    def test_un_champ_greffe_se_juge_au_contrat_d_au_dessus(self):
        """#577 : un champ de `CHAMPS` est servi au-dessus du plancher ; il se juge à son schéma d'en haut."""
        haut = {"components": {"schemas": {"Lot": {"properties": {"nb": {"anyOf": [{"type": "integer"}, {"type": "null"}]}}}}}}
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps(haut), encoding="utf-8")
            greffes = v.greffer(SCHEMAS, {"CHAMPS": "Lot.nb"}, chemin)
        corps = '{"id": 1, "type": "cave", "nb": 2}'
        self.assertTrue(v.verifier(fichier("→ `Lot`", corps), SCHEMAS), "au plancher seul, le champ est inconnu")
        self.assertEqual(v.verifier(fichier("→ `Lot`", corps), greffes), [])
        self.assertTrue(v.verifier(fichier("→ `Lot`", '{"id": 1, "type": "cave", "nb": "2"}'), greffes), "son type se juge")
        self.assertNotIn("nb", SCHEMAS["Lot"]["properties"], "le plancher n'est pas réécrit")
        self.assertIs(v.greffer(SCHEMAS, {"CHAMPS": ""}, pathlib.Path("absent")), SCHEMAS)

    def test_un_champ_greffe_porte_les_schemas_qu_il_cite(self):
        """#632 : un champ greffé qui cite un schéma neuf (`personne_exterieure` → `PersonneExterieureOut`)
        l'apporte, et ce qu'il cite à son tour ; un schéma du plancher n'est pas remplacé."""
        ref = {"$ref": "#/components/schemas/Personne"}
        haut = {"components": {"schemas": {
            "Lot": {"properties": {"tiers": {"anyOf": [ref, {"type": "null"}]}}},
            "Personne": {"type": "object", "required": ["nom"], "properties": {
                "nom": {"type": "string"}, "lot": {"$ref": "#/components/schemas/Lot"},
                "adresse": {"$ref": "#/components/schemas/Adresse"}}},
            "Adresse": {"type": "object", "properties": {"ville": {"type": "string"}}},
        }}}
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps(haut), encoding="utf-8")
            greffes = v.greffer(SCHEMAS, {"CHAMPS": "Lot.tiers"}, chemin)
        corps = '{"id": 1, "type": "cave", "tiers": {"nom": "Alix", "adresse": {"ville": "Lyon"}}}'
        self.assertEqual(v.verifier(fichier("→ `Lot`", corps), greffes), [])
        self.assertTrue(v.verifier(fichier("→ `Lot`", '{"id": 1, "type": "cave", "tiers": {"nom": 3}}'), greffes), "il se juge")
        self.assertIn("required", greffes["Lot"], "le Lot du plancher reste celui du plancher")

    def test_une_route_greffee_porte_les_schemas_qu_elle_cite(self):
        """#636 : une route de `GREFFES` sert des schémas neufs (`BailArrivantOut`) : ils se jugent, avec ce qu'ils citent ;
        un schéma du plancher n'est pas remplacé."""
        haut = {"paths": {"/x": {"get": {"responses": {"200": {"content": {"application/json": {"schema": {
            "type": "array", "items": {"$ref": "#/components/schemas/Arrivee"}}}}}}}}},
            "components": {"schemas": {
                "Lot": {"required": ["jamais"]},
                "Arrivee": {"type": "object", "required": ["nom"], "properties": {"nom": {"type": "string"}, "lot": {"$ref": "#/components/schemas/Lot"}}},
            }}}
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps(haut), encoding="utf-8")
            greffes = v.greffer(SCHEMAS, {"GREFFES": "/x", "CHAMPS": ""}, chemin)
        self.assertEqual(v.verifier(fichier("→ `Arrivee`", '{"nom": "Alix", "lot": {"id": 1, "type": "cave"}}'), greffes), [])
        self.assertTrue(v.verifier(fichier("→ `Arrivee`", '{"nom": 3}'), greffes), "il se juge")
        self.assertNotIn("jamais", greffes["Lot"].get("required", []), "le Lot du plancher reste celui du plancher")
        self.assertTrue(v.verifier(fichier("→ `Arrivee`", '{"nom": "Alix"}'), SCHEMAS), "sans la greffe, le schéma est inconnu")

    def test_un_champ_facultatif_declare_n_est_plus_requis(self):
        """#661 : `locataire_cle`, né après la porte de sa route : l'installation que la porte ouvre ne le sert pas."""
        haut = {"paths": {"/x": {"get": {"schema": {"$ref": "#/components/schemas/Bail"}}}}, "components": {"schemas": {
            "Bail": {"type": "object", "required": ["id", "cle"], "properties": {"id": {"type": "integer"}, "cle": {"type": "string"}}}}}}
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps(haut), encoding="utf-8")
            requis = v.greffer(SCHEMAS, {"GREFFES": "/x"}, chemin)
            facultatif = v.greffer(SCHEMAS, {"GREFFES": "/x", "FACULTATIFS": "Bail.cle"}, chemin)
        self.assertTrue(v.verifier(fichier("→ `Bail`", '{"id": 1}'), requis))
        self.assertEqual(v.verifier(fichier("→ `Bail`", '{"id": 1}'), facultatif), [])
        self.assertTrue(v.verifier(fichier("→ `Bail`", '{"cle": "x"}'), facultatif), "les autres champs requis le restent")

    def test_un_champ_requis_d_en_haut_greffe_au_plancher_reste_facultatif(self):
        """#664 : `BailOut.locataire_cle`, requis au-dessus, greffé par `CHAMPS` : la fixture d'une plus ancienne passe."""
        nom = next(iter(SCHEMAS))
        haut = json.loads(json.dumps(SCHEMAS))
        haut[nom].setdefault("properties", {})["cle"] = {"type": "string"}
        haut[nom]["required"] = [*haut[nom].get("required", []), "cle"]
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps({"paths": {}, "components": {"schemas": haut}}), encoding="utf-8")
            greffes = v.greffer(SCHEMAS, {"CHAMPS": f"{nom}.cle", "FACULTATIFS": f"{nom}.cle"}, chemin)
        self.assertIn("cle", greffes[nom]["properties"])
        self.assertNotIn("cle", greffes[nom].get("required", []))

    def test_une_valeur_greffee_se_sert_et_nulle_autre(self):
        """#803 : `Lot.type` gagne « consommable » par `VALEURS`, comme au build ; les schémas du plancher restent les leurs."""
        bas = {"Lot": {"type": "object", "properties": {"type": {"enum": ["cave"]}}}, "Etat": {"enum": ["clos"]}}
        with tempfile.TemporaryDirectory() as d:
            chemin = pathlib.Path(d, "openapi.json")
            chemin.write_text(json.dumps({"paths": {}, "components": {"schemas": bas}}), encoding="utf-8")
            greffes = v.greffer(bas, {"VALEURS": "Lot.type.consommable Etat.ouvert /lots?type.consommable"}, chemin)
        self.assertEqual(v.verifier(fichier("→ `Lot`", '{"type": "consommable"}'), greffes), [])
        self.assertTrue(v.verifier(fichier("→ `Lot`", '{"type": "autre"}'), greffes), "la seule valeur nommée")
        self.assertTrue(v.verifier(fichier("→ `Lot`", '{"type": "consommable"}'), bas), "sans la greffe, elle est refusée")
        self.assertEqual(greffes["Etat"]["enum"], ["clos", "ouvert"])

    def test_le_depot_est_conforme(self):
        self.assertEqual(v.main(["x"]), 0)


if __name__ == "__main__":
    unittest.main()
