// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun

import fr.coprofirst.app.fonctions.prestataires.CommentaireAvis
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.OrdrePages
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.navigation.SurchargePage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Les libellés GÉNÉRÉS des tables du site se lisent dans la langue de l'interface (#474) — la
 * barre, « Plus », les onglets, les pastilles de statut et de rôle, les cases d'un avis — et se
 * relisent quand elle change (Profil › Langue recrée l'activité, la session reste) : rien ne fige
 * la première langue lue. Les textes attendus sont ceux de `catalogueAnglais` (tables 1.20.0).
 */
class TablesEnAnglaisTest {
    @After
    fun remettreLeFrancais() {
        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
    }

    private fun barre() = OrdrePages.ordonner(PagesParDefaut.toutes, null, emptyMap())

    @Test
    fun laBarreEtPlusSuiventLaLangue() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        val enAnglais = barre().associate { it.id to it.libelle }
        assertEquals("Cases", enAnglais["mes-demandes"])
        assertEquals("Directory", enAnglais["annuaire"])
        assertEquals("Contractors", enAnglais["prestataires"])
        assertEquals("My profile", PagesParDefaut.horsMenu.first { it.id == "profil" }.titre)

        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        assertEquals("Annuaire", barre().first { it.id == "annuaire" }.libelle)
    }

    @Test
    fun uneSurchargeEgaleAuDefautFrancaisNEstPasUnRenommage() {
        // GET /config reprend souvent les mots du site sans rien renommer : ils restent traduits.
        val pareil = mapOf("annuaire" to SurchargePage(navLabel = "Annuaire", titre = "Annuaire"))
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        val annuaire = OrdrePages.ordonner(PagesParDefaut.toutes, null, pareil).first { it.id == "annuaire" }
        assertEquals("Directory", annuaire.libelle)
        assertEquals("Directory", annuaire.titre)
        val renomme = mapOf("annuaire" to SurchargePage(navLabel = "Qui fait quoi"))
        assertEquals("Qui fait quoi", OrdrePages.ordonner(PagesParDefaut.toutes, null, renomme).first { it.id == "annuaire" }.libelle)
    }

    @Test
    fun lesOngletsSuiventLaLangueEtLEmojiDepartage() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        val residence = OngletsDuSite.parPage.getValue("residence").associate { it.id to it.libelle }
        assertEquals("Details", residence["fiche"])
        assertEquals("Maintenance log", residence["carnet"])

        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        assertEquals("Fiche", OngletsDuSite.parPage.getValue("residence").first { it.id == "fiche" }.libelle)
    }

    @Test
    fun lesPastillesDeStatutEtDeRoleSuiventLaLangue() {
        LangueDeLInterface.langue = LangueDeLInterface.ANGLAIS
        assertEquals("Tenant", TablesCommunes.statuts.getValue("locataire").libelle)
        assertEquals("Co-owners' council", TablesCommunes.roles.getValue("conseil_syndical").libelle)

        LangueDeLInterface.langue = LangueDeLInterface.FRANCAIS
        assertEquals("Locataire", TablesCommunes.statuts.getValue("locataire").libelle)
    }

    @Test
    fun lesCasesDUnAvisSeLisentEnAnglaisEtSEnregistrentEnFrancais() {
        assertEquals("on time", CommentaireAvis.motifLu("délai respecté", anglais = true))
        assertEquals("délai respecté", CommentaireAvis.motifLu("délai respecté", anglais = false))
        assertEquals("délai respecté", CommentaireAvis.motifLu("délai respecté", anglais = true, rendu = emptyMap()))
    }
}
