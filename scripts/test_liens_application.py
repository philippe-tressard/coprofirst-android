#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Les liens d'application du manifeste suivent leurs sources (#335) : `python3 -I scripts/test_liens_application.py`.

Le filtre des liens d'application (`app/src/main/AndroidManifest.xml`) ne peut pas lire une
table : il s'écrit à la main. Il se confronte donc ici à ce qu'il recopie —

- ses hôtes sont exactement `INSTALLATIONS` de `contrat/plancher.env`, les installations
  dont la concordance quotidienne mesure le contrat servi : un hôte ajouté d'un seul côté
  échapperait à la mesure, ou ne s'ouvrirait pas dans l'app ;
- la page des affaires qu'il ouvre (`/tickets` et `/tickets/…`) est la route de la page
  `mes-demandes` de la table GÉNÉRÉE (`contrat/tables-clients.json`), celle que lit
  `CheminDuSite.affaires` ;
- l'adresse du QR code d'une étiquette (#816) est la route de l'onglet `materiel` de cette table ;
- le retour de la connexion par le navigateur (#698) a son PROPRE filtre — hôtes et chemins d'un même filtre se
  croisent —, qui réclame l'adresse que l'app attend (`DemandeNavigateur`), et rien d'autre.

Une lecture vide (aucun hôte, aucune route) est un échec, jamais un succès.
"""

import json
import pathlib
import re
import unittest
import xml.etree.ElementTree as ET

RACINE = pathlib.Path(__file__).resolve().parent.parent
ANDROID = "{http://schemas.android.com/apk/res/android}"
RETOUR = "app/src/main/java/fr/coprofirst/app/entree/DemandeNavigateur.kt"


def filtres_verifies(manifeste: str) -> list[tuple[set[str], set[str]]]:
    """Les hôtes et les chemins (`path`, `pathPrefix`) de chaque filtre vérifié du manifeste."""
    filtres = []
    for filtre in ET.fromstring(manifeste).iter("intent-filter"):
        if filtre.get(f"{ANDROID}autoVerify") != "true":
            continue
        hotes, chemins = set(), set()
        for donnee in filtre.iter("data"):
            if donnee.get(f"{ANDROID}host"):
                hotes.add(donnee.get(f"{ANDROID}host"))
            for attribut in ("path", "pathPrefix"):
                if donnee.get(f"{ANDROID}{attribut}"):
                    chemins.add(donnee.get(f"{ANDROID}{attribut}"))
        filtres.append((hotes, chemins))
    return filtres


def adresse_de_retour(kotlin: str) -> tuple[str, str]:
    """L'hôte et le chemin que l'app attend au retour du navigateur (`DemandeNavigateur`)."""
    lus = [re.search(rf'const val {nom} = "([^"]+)"', kotlin) for nom in ("HOTE_RETOUR", "CHEMIN_RETOUR")]
    if not all(lus):
        raise AssertionError("INCONNU : l'adresse de retour est introuvable dans DemandeNavigateur.kt")
    return lus[0].group(1), lus[1].group(1)


def filtre_des_liens(manifeste: str, retour: str = "") -> tuple[set[str], set[str]]:
    """Le filtre des liens d'application : le seul vérifié, hors celui de l'hôte `retour`."""
    filtres = [f for f in filtres_verifies(manifeste) if not retour or retour not in f[0]]
    if len(filtres) != 1 or not filtres[0][0]:
        raise AssertionError(f"INCONNU : {len(filtres)} filtre(s) des liens d'application, un seul attendu, avec ses hôtes")
    return filtres[0]


def installations(plancher: str) -> set[str]:
    m = re.search(r'^INSTALLATIONS="([^"]*)"', plancher, flags=re.M)
    if not m or not m.group(1).split():
        raise AssertionError("INCONNU : INSTALLATIONS introuvable ou vide dans contrat/plancher.env")
    return set(m.group(1).split())


def route_des_affaires(tables: dict) -> str:
    pages = tables["tables"]["pages"]["valeur"]
    route = next((p.get("href") for p in pages if p.get("id") == "mes-demandes"), None)
    if not route:
        raise AssertionError("INCONNU : la page mes-demandes n'a pas de route dans tables-clients.json")
    return route


def route_du_materiel(tables: dict) -> str:
    onglets = [o for p in tables["tables"]["pages"]["valeur"] if p.get("id") == "espace-cs" for o in p.get("onglets", [])]
    route = next((o.get("route") for o in onglets if o.get("id") == "materiel"), None)
    if not route:
        raise AssertionError("INCONNU : l'onglet « Matériel & clés » n'a pas de route dans tables-clients.json")
    return route


def ecarts(hotes: set[str], chemins: set[str], connues: set[str], affaires: str) -> list[str]:
    erreurs = []
    if hotes != connues:
        erreurs.append(f"hôtes du manifeste {sorted(hotes)} ≠ INSTALLATIONS {sorted(connues)}")
    for attendu in (affaires, affaires + "/"):
        if attendu not in chemins:
            erreurs.append(f"le manifeste n'ouvre pas « {attendu} » (route des affaires de la table)")
    return erreurs


class LiensApplication(unittest.TestCase):
    def test_le_manifeste_suit_ses_sources(self):
        manifeste = (RACINE / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        hote, chemin = adresse_de_retour((RACINE / RETOUR).read_text(encoding="utf-8"))
        self.assertIn(({hote}, {chemin}), filtres_verifies(manifeste), "le retour du navigateur n'a pas son propre filtre")
        hotes, chemins = filtre_des_liens(manifeste, hote)
        connues = installations((RACINE / "contrat/plancher.env").read_text(encoding="utf-8"))
        tables = json.loads((RACINE / "contrat/tables-clients.json").read_text(encoding="utf-8"))
        self.assertEqual([], ecarts(hotes, chemins, connues, route_des_affaires(tables)))
        self.assertIn(route_du_materiel(tables), chemins, "le QR code d'une étiquette s'ouvrirait dans le navigateur")

    def test_refuse_un_hote_ou_une_route_d_un_seul_cote(self):
        manifeste = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application><activity>
          <intent-filter android:autoVerify="true"><data android:host="a.test" /><data android:host="b.test" />
          <data android:path="/tickets" /><data android:pathPrefix="/tickets/" /></intent-filter>
        </activity></application></manifest>"""
        hotes, chemins = filtre_des_liens(manifeste)
        self.assertEqual([], ecarts(hotes, chemins, {"a.test", "b.test"}, "/tickets"))
        self.assertEqual(1, len(ecarts(hotes, chemins, {"a.test"}, "/tickets")))
        self.assertEqual(2, len(ecarts(hotes, chemins, {"a.test", "b.test"}, "/affaires")))

    def test_le_retour_dans_le_filtre_des_liens_est_refuse(self):
        manifeste = """<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application><activity>
          <intent-filter android:autoVerify="true"><data android:host="a.test" /><data android:host="retour.test" />
          <data android:path="/tickets" /><data android:path="/retour" /></intent-filter>
        </activity></application></manifest>"""
        self.assertNotIn(({"retour.test"}, {"/retour"}), filtres_verifies(manifeste))
        with self.assertRaises(AssertionError):
            filtre_des_liens(manifeste, "retour.test")

    def test_une_lecture_vide_n_est_pas_un_succes(self):
        with self.assertRaises(AssertionError):
            route_du_materiel({"tables": {"pages": {"valeur": [{"id": "espace-cs", "onglets": [{"id": "badges", "route": "/x"}]}]}}})
        with self.assertRaises(AssertionError):
            filtre_des_liens('<manifest xmlns:android="http://schemas.android.com/apk/res/android" />')
        with self.assertRaises(AssertionError):
            adresse_de_retour("object Vide")
        with self.assertRaises(AssertionError):
            installations('INSTALLATIONS=""')
        with self.assertRaises(AssertionError):
            route_des_affaires({"tables": {"pages": {"valeur": [{"id": "fil", "href": "/"}]}}})


if __name__ == "__main__":
    unittest.main()
