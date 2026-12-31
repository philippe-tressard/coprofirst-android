// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Le chemin d'un lien d'application → l'écran visé (#147), comme `LienUniversel` de l'iOS. */
class LienDuSiteTest {
    @Test
    fun laRacineEtUnCheminInconnuMenentAuFil() {
        assertEquals(LienDuSite.FIL, LienDuSite.destination("/"))
        assertEquals(LienDuSite.FIL, LienDuSite.destination(""))
        assertEquals(LienDuSite.FIL, LienDuSite.destination("/inconnu/ici"))
        assertEquals(LienDuSite.FIL, LienDuSite.destination("/tickets/douze"))
    }

    @Test
    fun uneAffaireOuvreSaFicheSansSonAncre() {
        assertEquals(Destination.Element("affaire", "12"), LienDuSite.destination("/tickets/12"))
        assertEquals(Destination.Element("affaire", "12"), LienDuSite.destination("/tickets/12#msg-45"))
    }

    @Test
    fun lesActualitesSontLesAffairesEtUneRouteSaPage() {
        assertEquals(Destination.Page("mes-demandes"), LienDuSite.destination("/actualites"))
        assertEquals(Destination.Page("mes-demandes"), LienDuSite.destination("/actualites#pub-3"))
        assertEquals(Destination.Page("mes-demandes"), LienDuSite.destination("/tickets"))
        assertEquals(Destination.Page("communaute"), LienDuSite.destination("/sondages?tri=recent"))
        assertEquals(Destination.Page("faq"), LienDuSite.destination("/faq/"))
    }

    /** #816 : l'étiquette d'une clé mène à son onglet, et à l'objet que l'ancre nomme. */
    @Test
    fun lEtiquetteOuvreSonObjetDansSonOnglet() {
        assertEquals(Destination.Page("espace-cs", "materiel", "objet-12"), LienDuSite.destination("/espace-cs/materiel#objet-12"))
        assertEquals(Destination.Page("espace-cs", "materiel"), LienDuSite.destination("/espace-cs/materiel#autre-12"))
        assertEquals(LienDuSite.FIL, LienDuSite.destination("/espace-cs/inconnu#objet-12"))
    }

    @Test
    fun laConnexionEstLAffaireDeLEntree() {
        assertNull(LienDuSite.destination("/auth/connexion"))
    }

    /** Les formes que sert `utils/liens.py` de coprofirst (#701). */
    @Test
    fun uneAlerteOuvreCeDontElleParle() {
        val attendues = mapOf(
            "/tickets/34" to Destination.Element("affaire", "34"),
            "/tickets/34#msg-45" to Destination.Element("affaire", "34"),
            "/tickets" to Destination.Page("mes-demandes"),
            "/sondages/12" to Destination.Element("sondage", "12"),
            "/sondages" to Destination.Page("communaute"),
            "/idees#idee-4" to Destination.Page("communaute", "idees"),
            "/annonces#annonce-12" to Destination.Page("communaute", "annonces"),
            "/annuaire" to Destination.Page("annuaire"),
            "/faq#faq-7" to Destination.Page("faq"),
            "/mon-lot" to Destination.Page("mon-lot"),
            "/mon-lot/badges" to Destination.Page("mon-lot", "badges"),
            "/mon-lot/location" to Destination.Page("mon-lot", "location"),
            // L'alerte « Un locataire a rendu un lot », au bailleur puis au conseil (#770).
            "/mon-lot/location/archives" to Destination.Page("mon-lot", "location", "archives"),
            "/espace-cs/baux/archives" to Destination.Page("espace-cs", "baux", "archives"),
            "/prestataires#presta-23" to Destination.Page("prestataires"),
            "/prestataires/contrats#contrat-4" to Destination.Page("prestataires", "contrats"),
            "/residence#doc-5" to Destination.Page("residence", "fiche", "doc-5"),
            "/residence#diag-3" to Destination.Page("residence", "fiche", "diag-3"),
            "/residence#autre-3" to Destination.Page("residence"),
            "/faq#doc-5" to Destination.Page("faq"),
            "/residence/reglement#question-reglement-3" to Destination.Page("residence", "reglement"),
            "/espace-cs" to Destination.Page("espace-cs"),
            "/espace-cs/reporting#point-cs-8" to Destination.Page("espace-cs", "reporting"),
            // Le rappel d'un retour attendu (#814) : l'onglet reçoit l'objet que l'ancre nomme.
            "/espace-cs/materiel#objet-12" to Destination.Page("espace-cs", "materiel", "objet-12"),
            "/espace-cs/materiel" to Destination.Page("espace-cs", "materiel"),
            // Une demande de badge à traiter (#812) : la cloche du conseil l'ouvre elle-même.
            "/espace-cs/badges#demande-acces-7" to Destination.Page("espace-cs", "badges", "demande-acces-7"),
            "/espace-cs/courriels" to Destination.Page("espace-cs", "courriels"),
            "/admin?onglet=a_traiter" to Destination.Page("admin"),
            "/profil" to Destination.Page("profil"),
        )
        assertEquals(attendues, attendues.mapValues { (lien, _) -> LienDuSite.deLAlerte(lien) })
    }

    @Test
    fun lObjetViseSeLitDansSonAncreSeule() {
        assertEquals(12, LienDuSite.objetVise("objet-12"))
        listOf(null, "", "archives", "objet-", "objet-12-3", "objet-99999999999", "demande-acces-7").forEach { assertNull(it, LienDuSite.objetVise(it)) }
        assertEquals(7, LienDuSite.demandeVisee(LienDuSite.ancreDeDemande(7)))
        listOf(null, "", "objet-12", "demande-acces-", "demande-acces-x").forEach { assertNull(it, LienDuSite.demandeVisee(it)) }
    }

    /** Sans écran dans l'app, ou hors de la résidence : rien ne s'ouvre, et rien ne revient au fil. */
    @Test
    fun cetteAlerteNOuvreRien() {
        listOf(
            null, "", "/", "/consignes", "/auth/connexion", "tickets/3", "//ailleurs.example.com/tickets/3",
            "https://ailleurs.example.com/tickets/3", "javascript:alert(1)",
        ).forEach { assertNull(it.toString(), LienDuSite.deLAlerte(it)) }
    }
}
