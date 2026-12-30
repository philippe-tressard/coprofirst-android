#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
"""Tests du générateur des tables : `python3 -I scripts/test_generer_tables.py`."""

import json
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import generer_tables as g  # noqa: E402
import tables_charte as tch  # noqa: E402
import tables_communes as tc  # noqa: E402
from catalogue_de_test import RECOPIE  # noqa: E402

RACINE = pathlib.Path(__file__).resolve().parent.parent


def t(v):
    return {"source": "test", "valeur": v}


DROITS = {"rolesDuDroit": t({"admin": ["admin"], "operateur": ["operateur"], "proprietaire": ["propriétaire"]}),
          "statutsDuProfil": t({"locataire": ["locataire"], "gestionnaire": ["syndic"]})}


class Tables(unittest.TestCase):
    def tables(self, pages):
        return {"pages": t(pages), "titreFil": t("Fil d'activité"), "catalogueAnglais": RECOPIE, **DROITS}

    def test_pages_onglets_et_droits(self):
        texte = g.kotlin(self.tables([
            {"id": "residence", "href": "/residence", "navLabel": "Résidence", "titre": "Ma résidence", "icone": "building-2",
             "acces": "tous", "onglets": [{"id": "fiche", "label": "📋 Fiche"}, {"id": "carnet", "label": "Carnet", "reserve": "proprioOuCS"}]},
            {"id": "admin", "href": "/admin", "navLabel": "Admin", "titre": "Paramétrage", "icone": "sliders",
             "acces": "admin", "reserveeAdmin": True,
             "onglets": [{"id": "telemetry", "label": "Télémétrie", "groupe": "👥 Fiche", "ouvertOperateur": True}]},
            {"id": "profil", "href": None, "navLabel": "Profil", "titre": "Profil", "icone": "user"},
        ]), "test.json")
        # Le public de chaque page du menu (#333) ; hors du menu, aucun.
        self.assertIn('PageDeNavigation("residence", "/residence", "Résidence", "Ma résidence", "building-2", "tous"),', texte)
        self.assertIn('PageDeNavigation("admin", "/admin", "Admin", "Paramétrage", "sliders", "admin"),', texte)
        # Sans entrée de menu : hors de la barre, mais connue (la cloche ouvre les notifications).
        toutes, hors_menu = texte.split("val horsMenu", 1)
        self.assertNotIn('PageDeNavigation("profil"', toutes)
        self.assertIn('PageDeNavigation("profil", "", "Profil", "Profil", "user"),', hors_menu)
        self.assertIn('OngletDuSite("fiche", "Fiche", null, false),', texte)
        self.assertIn('OngletDuSite("carnet", "Carnet", ReserveOnglet.ProprioOuCS, false),', texte)
        # La rubrique (#809), sans l'émoji du site, comme les onglets.
        self.assertIn('OngletDuSite("telemetry", "Télémétrie", null, true, "Fiche"),', texte)
        self.assertIn('val pagesReserveesAdmin: Set<String> = setOf("admin")', texte)
        self.assertIn('val TITRE_DU_FIL: String get() = "Fil d\'activité"', texte)

    def test_une_page_du_menu_sans_public_arrete(self):
        # #333 : sans `acces`, la page ne s'afficherait pour personne — le générateur le refuse.
        with self.assertRaises(g.TableInattendue):
            g.kotlin(self.tables([{"id": "faq", "href": "/faq", "navLabel": "FAQ", "titre": "FAQ", "icone": "help-circle"}]), "t")

    def test_descriptifs_et_adresses_des_onglets(self):
        texte = g.kotlin(self.tables([
            {"id": "admin", "href": "/admin", "navLabel": "Admin", "titre": "Paramétrage", "icone": "sliders",
             "acces": "admin", "onglets": [{"id": "imports", "label": "Imports", "route": "/admin?onglet=imports", "descriptif": "Charger"},
                         {"id": "nu", "label": "Nu"}]},
        ]), "test.json")
        descriptifs, routes = texte.split("val descriptifs", 1)[1].split("val routes", 1)
        self.assertIn('"admin" to mapOf(\n            "imports" to "Charger",\n        ),', descriptifs)
        self.assertIn('"imports" to "/admin?onglet=imports",', routes)
        self.assertNotIn('"nu" to', descriptifs + routes)

    def test_adresse_d_un_sous_onglet(self):
        def page(*sous):
            return self.tables([{"id": "mon-lot", "href": "/mon-lot", "navLabel": "FAQ", "titre": "FAQ", "icone": "home", "acces": "tous",
                                 "onglets": [{"id": "location", "label": "Carnet", "route": "/mon-lot/location", "sous": list(sous)}]}])
        actif, archives = {"id": "actif", "route": "/mon-lot/location"}, {"id": "archives", "route": "/mon-lot/location/archives"}
        lus = g.kotlin(page(actif, archives), "t").split("val sousOnglets", 1)[1].split("    )", 1)[0]
        self.assertIn('"/mon-lot/location/archives" to Destination.Page("mon-lot", "location", "archives"),', lus)
        self.assertNotIn('"actif"', lus)
        for faux in ({"id": "archives"}, "archives", {"id": 3, "route": "/x"}):
            with self.assertRaises(g.TableInattendue):
                g.kotlin(page(faux), "t")

    def test_ce_qui_change_de_forme_arrete(self):
        with self.assertRaises(g.TableInattendue):
            g.kotlin(self.tables([{"id": "x", "href": "/x", "navLabel": "X", "titre": "X", "icone": "i",
                                   "onglets": [{"id": "o", "label": "O", "reserve": "nouvelleReserve"}]}]), "t")
        with self.assertRaises(g.TableInattendue):
            g.kotlin({"pages": t([]), "titreFil": t(""), "catalogueAnglais": RECOPIE, **DROITS}, "t")
        for cle in ("route", "descriptif", "groupe"):
            with self.assertRaises(g.TableInattendue, msg=cle):
                g.kotlin(self.tables([{"id": "x", "href": "/x", "navLabel": "X", "titre": "X", "icone": "i",
                                       "onglets": [{"id": "o", "label": "O", cle: 3}]}]), "t")
        with self.assertRaises(g.TableInattendue):
            g.kotlin(self.tables([{"id": "x", "href": None, "navLabel": "X", "titre": "X"}]), "t")

    def test_duree_de_l_avis(self):
        texte = g.kotlin_avis({"dureeToastMs": t(4000)}, "test.json")
        self.assertIn("package fr.coprofirst.app.commun", texte)
        self.assertIn("const val DUREE_MS: Long = 4000L", texte)
        for mauvaise in (0, -1, "4000", 4.5, True, None):
            with self.assertRaises(g.TableInattendue, msg=repr(mauvaise)):
                g.kotlin_avis({"dureeToastMs": t(mauvaise)}, "t")
        with self.assertRaises(g.TableInattendue):
            g.kotlin_avis({}, "t")

    def test_tables_communes(self):
        tables = {
            "attributsStatut": t({"locataire": {"libelle": "Locataire", "abrege": "Loc.", "badge": "badge-purple"}}),
            "attributsRole": t({"admin": {"libelle": "Admin", "badge": "badge-orange"}}),
            "rolesMisEnAvant": t(["admin"]),
            "statutsDemandables": t(["locataire"]),
            "libellesHerites": t({"bailleur": "Copropriétaire bailleur"}),
            "optionsTheme": t([{"val": "auto", "label": "Automatique", "desc": "Suit l'appareil"}, {"val": "sombre", "label": "Sombre"}]),
            "themeParDefaut": t("auto"), "cookieTheme": t("theme"), "catalogueAnglais": RECOPIE,
        }
        texte = g.kotlin_commun(tables, "t")
        self.assertIn('"locataire" to AttributRole("Locataire", "badge-purple", "Loc."),', texte)
        self.assertIn('"admin" to AttributRole("Admin", "badge-orange", null),', texte)
        self.assertIn('OptionTheme("sombre", "Sombre", ""),', texte)
        self.assertIn('const val THEME_PAR_DEFAUT: String = "auto"', texte)
        self.assertIn('val rolesMisEnAvant: List<String> = listOf("admin")', texte)
        self.assertIn('val statutsDemandables: List<String> = listOf("locataire")', texte)
        with self.assertRaises(g.TableInattendue):
            g.kotlin_commun({**tables, "rolesMisEnAvant": t(["inconnu"])}, "t")
        with self.assertRaises(g.TableInattendue):
            g.kotlin_commun({**tables, "themeParDefaut": t("inconnu")}, "t")

    def test_echappement(self):
        self.assertEqual(g.chaine('a"b$c'), '"a\\"b\\$c"')

    def test_le_plancher_se_genere(self):
        tables = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        g.kotlin_commun(tables, "tables-clients.json")
        texte = g.kotlin(tables, "tables-clients.json")
        for page in ("tableau-de-bord", "residence", "mes-demandes", "espace-cs", "admin", "delegations"):
            self.assertIn(f'PageDeNavigation("{page}"', texte)
        self.assertIn('PageDeNavigation("notifications", ""', texte.split("val horsMenu", 1)[1])
        self.assertIn('"imports" to "/admin?onglet=imports",', texte)
        self.assertIn("const val DUREE_MS: Long = 4000L", g.kotlin_avis(tables, "tables-clients.json"))
        balises = g.kotlin_balises(tables, "tables-clients.json")
        self.assertIn("package fr.coprofirst.app.commun.texte", balises)
        for attendu in ('"strong"', '"li"', '"a"', '"summary"'):
            self.assertIn(attendu, balises)
        self.assertNotIn('"table"', balises)
        self.assertNotIn('"script"', balises)


class Balises(unittest.TestCase):
    BALISES = ["p", "br", "b", "i", "u", "s", "strong", "em", "ul", "ol", "li", "a", "h1"]

    def tables(self, balises=None, attributs=None):
        return {"balisesAdmises": t(self.BALISES if balises is None else balises),
                "attributsAdmis": t(["href", "alt"] if attributs is None else attributs)}

    def test_liste_blanche(self):
        texte = g.kotlin_balises(self.tables(), "test.json")
        self.assertIn('val balises: Set<String> = setOf("a", "b", "br", "em", "h1", "i", "li", "ol", "p", "s", '
                      '"strong", "u", "ul")', texte)
        self.assertIn('val attributs: Set<String> = setOf("alt", "href")', texte)
        # Les schémas d'un lien sont des constantes du serveur (generer_constantes.py, #74).
        self.assertNotIn("schemasDeLien", texte)

    def test_une_forme_inattendue_arrete(self):
        for mauvaise in (self.tables(balises="p"), self.tables(balises=["p", "br"]),
                         self.tables(balises=self.BALISES + ["P"]), self.tables(balises=self.BALISES + ["p"]),
                         self.tables(balises=self.BALISES + [3]), self.tables(attributs=["alt"]),
                         self.tables(attributs=[]), {"balisesAdmises": t(self.BALISES)}):
            with self.assertRaises(g.TableInattendue, msg=repr(mauvaise)):
                g.kotlin_balises(mauvaise, "t")


class Natures(unittest.TestCase):
    # Une charte minimale, publiée résolue : trois jetons portés, un écarté (absent au
    # sombre), comme generer_charte les trie.
    _PORTES = {"--fil-rouge": "#aa0000", "--fil-rouge-fond": "#aa0000", "--color-primary": "#0000aa"}
    CHARTE = {"palettesResolues": t({"seine": {"clair": {**_PORTES, "--color-mix": "#123456"}, "sombre": _PORTES}})}

    def tables(self, rubriques=None, natures=None, teintes=None):
        return {**self.CHARTE, "catalogueAnglais": RECOPIE,
                "naturesDuFil": t({"ticket_ouvert": {"libelle": "Affaire", "couleur": "var(--fil-rouge)",
                                                     "fond": "var(--fil-rouge-fond)", "icone": "wrench"}}
                                  if rubriques is None else rubriques),
                "naturesAffaire": t([{"val": "calendrier", "libelle": "Calendrier", "icone": "calendar-days"}]
                                    if natures is None else natures),
                "teinteNature": t({"calendrier": {"--nature-fort": "var(--color-violet)"}} if teintes is None else teintes)}

    def test_les_teintes_sont_des_jetons_de_couleurs(self):
        texte = tch.kotlin_natures(self.tables(), "test.json")
        self.assertIn("package fr.coprofirst.app.charte", texte)
        self.assertIn('"ticket_ouvert" to NatureDuFil("Affaire", Couleurs::filRouge, Couleurs::filRougeFond, "wrench"),', texte)
        self.assertIn('NatureAffaire("calendrier", "Calendrier", "calendar-days", "badge-purple"),', texte)
        self.assertNotIn("Color(", texte)

    def test_une_forme_inattendue_arrete(self):
        rubrique = {"libelle": "Affaire", "couleur": "var(--fil-rouge)", "fond": "var(--fil-rouge-fond)", "icone": "wrench"}
        mauvaises = [
            self.tables(rubriques={}),
            self.tables(rubriques={"x": {**rubrique, "couleur": "#aa0000"}}),       # une couleur, pas un jeton
            self.tables(rubriques={"x": {**rubrique, "fond": "var(--fil-absent)"}}),  # un jeton que Couleurs n'a pas
            self.tables(rubriques={"x": {**rubrique, "couleur": "var(--color-mix)"}}),  # écarté par la charte
            self.tables(rubriques={"x": {**rubrique, "icone": ""}}),
            self.tables(rubriques={"x": "Affaire"}),
            self.tables(natures=[]),
            self.tables(natures=[{"val": "calendrier", "libelle": "Calendrier"}]),
            self.tables(teintes={}),
            self.tables(teintes={"calendrier": {"--nature-fort": "var(--color-rose)"}}),  # sans classe badge-*
            {k: v for k, v in self.tables().items() if k != "palettesResolues"},
        ]
        for mauvaise in mauvaises:
            with self.assertRaises(g.TableInattendue, msg=repr(mauvaise)[:200]):
                tch.kotlin_natures(mauvaise, "t")

    def test_le_plancher_se_genere(self):
        tables = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        texte = tch.kotlin_natures(tables, "tables-clients.json")
        self.assertIn('"publication" to NatureDuFil(selon("Actualité", "News"), Couleurs::primary, Couleurs::primaryLight, "newspaper"),', texte)
        self.assertIn('"annonce" to NatureDuFil(selon("Petite annonce", "Classified ad"), Couleurs::orange, Couleurs::orangeFond, "heart-handshake"),', texte)
        for nature in ("actualite", "calendrier", "activite"):
            self.assertIn(f'NatureAffaire("{nature}"', texte)


class Separateurs(unittest.TestCase):
    """`Separateur` (#117) : la table publiée, l'espace insécable écrite échappée."""

    def test_la_table_publiee(self):
        tables = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        texte = tch.kotlin_separateurs(tables, "tables-clients.json")
        self.assertIn('const val point = " ·\\u00A0"', texte)
        self.assertIn('const val tiret = " —\\u00A0"', texte)
        self.assertIn('const val fleche = " →\\u00A0"', texte)
        self.assertNotIn("\u00a0", texte)

    def test_une_forme_inattendue_arrete(self):
        for valeur in (None, {"point": " ·\u00a0"}, {"point": " · ", "tiret": " —\u00a0", "fleche": " →\u00a0"},
                       {"point": " ·\u00a0", "tiret": "—\u00a0", "fleche": " →\u00a0"},
                       {"point": "  \u00a0", "tiret": " —\u00a0", "fleche": " →\u00a0"}):
            with self.assertRaises(g.TableInattendue, msg=repr(valeur)):
                tch.kotlin_separateurs({"separateurs": {"valeur": valeur}}, "t")


class Acces(unittest.TestCase):
    """`TablesAcces` : communes à « Mes lots & accès » et à l'Espace CS (#79)."""

    def tables(self, **remplace):
        base = {"catalogueAnglais": RECOPIE, "statutsAcces": t([{"val": "actif", "label": "Actif", "badge": "badge-green"}]),
                "typesAcces": t([{"val": "vigik", "label": "🏷️ Badge Vigik"}])}
        base.update(remplace)
        return base

    def test_les_deux_tables(self):
        texte = tc.kotlin_acces(self.tables(), "test.json")
        self.assertIn("package fr.coprofirst.app.commun.acces", texte)
        self.assertIn('"actif" to LibelleTeinte("Actif", "badge-green"),', texte)
        self.assertIn('"vigik" to "🏷️ Badge Vigik",', texte)

    def test_ce_qui_change_de_forme_arrete(self):
        for casse in ({"statutsAcces": t([{"val": "actif"}])}, {"typesAcces": t(None)}, {"typesAcces": t([{"val": "x"}])}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                tc.kotlin_acces(self.tables(**casse), "t")

    def test_le_plancher_se_genere(self):
        publiees = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        texte = tc.kotlin_acces(publiees, "tables-clients.json")
        for attendu in ('"perdu" to LibelleTeinte(', '"telecommande" to ', '"vigik" to '):
            self.assertIn(attendu, texte)


class Constats(unittest.TestCase):
    """`TablesConstats` : communes à « Mes lots & accès » et à l'Espace CS (coprofirst#3702)."""

    def tables(self, **remplace):
        base = {"catalogueAnglais": RECOPIE,
                "gravitesConstat": t({"bloquant": {"libelle": "Bloquant", "badge": "badge-red"},
                                      "information": {"libelle": "Information", "badge": "badge-blue"}})}
        base.update(remplace)
        return base

    def test_les_gravites_dans_leur_ordre(self):
        texte = tc.kotlin_constats(self.tables(), "test.json")
        self.assertIn("package fr.coprofirst.app.commun.constats", texte)
        self.assertIn('"bloquant" to LibelleTeinte("Bloquant", "badge-red"),', texte)
        self.assertLess(texte.index('"bloquant" to '), texte.index('"information" to '))

    def test_ce_qui_change_de_forme_arrete(self):
        for casse in ({"gravitesConstat": t({})}, {"gravitesConstat": t([])}, {"gravitesConstat": t({"x": {"libelle": "X"}})}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                tc.kotlin_constats(self.tables(**casse), "t")

    def test_le_plancher_se_genere(self):
        publiees = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        self.assertIn('"avertissement" to LibelleTeinte(', tc.kotlin_constats(publiees, "tables-clients.json"))


class BandeauSuspendue(unittest.TestCase):
    """`BandeauSuspendue` : le texte publié du bandeau d'une installation suspendue (#288)."""

    def test_le_plancher_se_genere(self):
        publiees = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        texte = tc.kotlin_bandeau_suspendue(publiees, "tables-clients.json")
        self.assertIn('val titre: String get() = selon("Installation suspendue", "Installation suspended")', texte)
        self.assertIn('val precision: String get() = selon("lecture seule", "read-only")', texte)
        self.assertIn("val texte: String get() = selon(\"Tout reste consultable", texte)


class Traduction(unittest.TestCase):
    """Un texte affiché d'une table se lit dans la langue de l'interface (#474) : `selon(fr, en)`,
    l'anglais lu au catalogue du site par le texte brut, la table calculée à la lecture."""

    CATALOGUE = t({"🏢 Fiche": "🏢 Details", "📄 Fiche": "📄 Sheet", "Accueil": "Home", "FAQ": "FAQ"})

    def test_le_libelle_se_lit_dans_les_deux_langues(self):
        libelle = g.libelles({"catalogueAnglais": self.CATALOGUE})
        self.assertEqual(libelle("Accueil", "t"), 'selon("Accueil", "Home")')
        self.assertEqual(libelle("FAQ", "t"), '"FAQ"', "le même dans les deux langues : un littéral")
        self.assertEqual(libelle("A4", "t"), '"A4"', "sans mot, il se lit pareil, sans clé au catalogue")

    def test_l_emoji_departage_puis_se_retire(self):
        libelle = g.libelles({"catalogueAnglais": self.CATALOGUE})
        self.assertEqual(libelle("🏢 Fiche", "t", g.sans_picto), 'selon("Fiche", "Details")')
        self.assertEqual(libelle("📄 Fiche", "t", g.sans_picto), 'selon("Fiche", "Sheet")')

    def test_une_cle_absente_arrete(self):
        libelle = g.libelles({"catalogueAnglais": self.CATALOGUE})
        with self.assertRaises(g.TableInattendue):
            libelle("Résidence", "t")
        with self.assertRaises(g.TableInattendue):
            g.libelles({})

    def test_une_cle_a_contexte_ne_s_affiche_jamais(self):
        """#508 : `Titre|rubrique` départage une notion au catalogue ; dans une table, il s'afficherait tel quel."""
        libelle = g.libelles({"catalogueAnglais": t({**self.CATALOGUE["valeur"], "Titre|rubrique": "Heading"})})
        with self.assertRaises(g.TableInattendue):
            libelle("Titre|rubrique", "t")
        self.assertIsNone(g.CONTEXTE.search("A | B"), "une barre entre deux mots n'est pas un contexte")
        self.assertEqual(g.CONTEXTE.search("en cours|envoi").group(1), "envoi")

    def test_la_table_se_calcule_a_la_lecture(self):
        texte = g.kotlin({"pages": t([{"id": "tableau-de-bord", "href": "/", "navLabel": "Accueil", "titre": "FAQ",
                                       "icone": "i", "acces": "tous"}]),
                          "titreFil": t("FAQ"), "catalogueAnglais": self.CATALOGUE, **DROITS}, "t")
        self.assertIn(g.SELON, texte)
        self.assertIn('val toutes: List<PageDeNavigation> get() = listOf(', texte)
        self.assertIn('PageDeNavigation("tableau-de-bord", "/", selon("Accueil", "Home"), "FAQ", "i", "tous", '
                      'libelleSource = "Accueil")', texte, "le mot français, à quoi se compare page_config_<id>")

    def test_une_forme_inattendue_arrete(self):
        bon = {"titre": "T", "precision": "p", "texte": "x"}
        for v in (None, {**bon, "titre": " "}, {k: bon[k] for k in ("titre", "texte")}, {**bon, "autre": "y"}, {**bon, "texte": 3}):
            with self.assertRaises(g.TableInattendue, msg=str(v)):
                tc.kotlin_bandeau_suspendue({"bandeauSuspendue": t(v)}, "t")


class StatutsAffaire(unittest.TestCase):
    """`StatutsAffaire` : la teinte du statut d'une affaire, commune (#92)."""

    def tables(self, **remplace):
        base = {"statutsTicket": t([{"value": "ouvert", "label": "Ouvert", "badge": "badge-blue"}]),
                "statutsTicketHistoriques": t({"fermé": {"label": "Fermé", "badge": "badge-gray"}}),
                "statutsTicketSansCycle": t({"publie": {"label": "Publiée", "badge": "badge-blue"}})}
        base.update(remplace)
        return base

    def test_le_cycle_les_historiques_et_hors_cycle(self):
        texte = tc.kotlin_statuts_affaire(self.tables(), "test.json")
        self.assertIn("package fr.coprofirst.app.commun", texte)
        for code, badge in (("ouvert", "badge-blue"), ("fermé", "badge-gray"), ("publie", "badge-blue")):
            self.assertIn(f'"{code}" to "{badge}",', texte)

    def test_ce_qui_change_de_forme_arrete(self):
        for casse in ({"statutsTicket": t([{"value": "ouvert"}])}, {"statutsTicketHistoriques": t([])}, {"statutsTicketSansCycle": t(None)}):
            with self.assertRaises(g.TableInattendue, msg=str(casse)):
                tc.kotlin_statuts_affaire(self.tables(**casse), "t")

    def test_le_plancher_se_genere(self):
        publiees = json.loads((RACINE / "contrat" / "tables-clients.json").read_text(encoding="utf-8"))["tables"]
        self.assertIn('"ouvert" to "badge-', tc.kotlin_statuts_affaire(publiees, "tables-clients.json"))



class Lancer(unittest.TestCase):
    """`lancer` (#533) : la conduite commune des onze générateurs de table."""

    def lancer(self, dossier: pathlib.Path, tables: dict, produire=lambda t, source: f"// {source} {sorted(t)}\n", argv=None):
        entree = dossier / "tables-clients.json"
        entree.write_text(json.dumps({"tables": tables}), encoding="utf-8")
        return tc.lancer(argv or ["g", str(entree), str(dossier / "sortie")], "doc\nusage : g <entrée> <sortie>",
                         "fr.exemple.menu", "Tables.kt", produire)

    def test_le_kotlin_s_ecrit_dans_le_paquet(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(0, self.lancer(pathlib.Path(d), {"a": {}}))
            self.assertEqual("// tables-clients.json ['a']\n",
                             (pathlib.Path(d) / "sortie" / "fr/exemple/menu" / "Tables.kt").read_text(encoding="utf-8"))

    def test_une_table_illisible_arrete_sans_rien_ecrire(self):
        def illisible(tables, source):
            raise g.TableInattendue("x absente")
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(1, self.lancer(pathlib.Path(d), {}, illisible))
            self.assertFalse((pathlib.Path(d) / "sortie").exists())

    def test_un_appel_mal_forme_arrete(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(2, self.lancer(pathlib.Path(d), {}, argv=["g"]))

    def test_chaque_generateur_de_table_passe_par_lancer(self):
        scripts = sorted(RACINE.glob("scripts/generer_tables_*.py")) + [RACINE / "scripts" / "generer_mesures.py"]
        self.assertGreater(len(scripts), 1, "aucun générateur de table lu")
        for script in scripts:
            self.assertIn("sys.exit(lancer(sys.argv, __doc__, ", script.read_text(encoding="utf-8"), script.name)


if __name__ == "__main__":
    unittest.main(verbosity=1)
