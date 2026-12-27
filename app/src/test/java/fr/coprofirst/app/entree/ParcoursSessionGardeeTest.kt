// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.entree

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.commun.ReglagesEnMemoire
import fr.coprofirst.app.commun.repondre
import fr.coprofirst.app.navigation.MarquePage
import fr.coprofirst.app.navigation.MarquesPages
import fr.coprofirst.app.session.AbonneSession
import fr.coprofirst.app.session.AbonnesSession
import fr.coprofirst.app.session.CoffreEnMemoire
import fr.coprofirst.app.session.Connexion
import fr.coprofirst.app.session.Decouverte
import fr.coprofirst.app.session.Deverrouillage
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.InstallationsConnues
import fr.coprofirst.app.session.PreuveHote
import fr.coprofirst.app.session.ProtectionSession
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsGardeesEnMemoire
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Le parcours d'une session gardée (#13), sur les choix de l'iOS : la dernière résidence
 * rouverte par la biométrie, le courriel retenu, « Garder la session ? » proposé une fois.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ParcoursSessionGardeeTest {
    private val serveur = MockWebServer()
    private val ordonnanceur = StandardTestDispatcher()
    private val stockage = object : ChaineGardee {
        var valeur: String? = null
        override fun lire() = valeur
        override fun ecrire(valeur: String) { this.valeur = valeur }
    }
    private val connues = InstallationsConnues(stockage, CoffreEnMemoire())
    private val gardees = SessionsGardeesEnMemoire(ProtectionSession.Biometrie)
    private val residence = Installation("https://connue.exemple.test", "Connue")
    private val hote = "connue.exemple.test"
    /** Le contrat d'une résidence retenue avant que son serveur ne monte (#451) : plus ancien que le plancher. */
    private val ancienne = VersionContrat(VersionContrat.PLANCHER.majeure - 1, 0, 0).toString()

    @Before
    fun preparer() {
        Dispatchers.setMain(ordonnanceur)
        serveur.start()
    }

    @After
    fun ranger() {
        serveur.close()
        Dispatchers.resetMain()
    }

    /** Les résidences dont la session s'est close (#162). */
    private val closes = mutableListOf<Installation>()

    /** Le marque-page d'un pliable (#242), et ce que les autres abonnés entendent (#731). */
    private val marques = MarquesPages(ReglagesEnMemoire(), pliable = true)
    private val fermees = mutableListOf<String>()
    private val liaison = object : AbonneSession {
        override suspend fun residenceOuverte(session: SessionOuverte) = Unit
        override suspend fun residenceFermee(session: SessionOuverte) { fermees += session.installation.url }
    }

    private fun lancer(): ParcoursEntree {
        val base = { _: Any -> serveur.url("/api").toString() }
        val sessions = SessionsParHote(OkHttpClient(), gardees)
        return ParcoursEntree(
            Decouverte(OkHttpClient(), Dispatchers.Unconfined, base), sessions,
            Connexion(sessions, Dispatchers.Unconfined, base), connues, baseApi = base, apresSortie = { closes += it },
            abonnes = AbonnesSession(listOf(liaison, marques)),
        ) { PreuveHote.Declaree }.also { it.deverrouillage = Deverrouillage { chiffre, _ -> chiffre } }
    }


    private fun test(corps: suspend TestScope.() -> Unit) = runTest(ordonnanceur) { corps() }

    @Test
    fun uneSessionGardeeRouvreLaDerniereResidenceParLaBiometrie() = test {
        connues.retenir(residence)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        assertEquals(EcranEntree.Retour, parcours.etat.value.ecran)
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r2; Path=/; HttpOnly")
        serveur.repondre(200, """{"site_nom": "Connue"}""") // GET /config, relu à la reprise (#451)
        parcours.ouvrirDOffice()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertEquals(residence, parcours.etat.value.ouverte)
        // Demandée d'office une seule fois : une reprise, et sa relecture.
        parcours.ouvrirDOffice()
        advanceUntilIdle()
        assertEquals(2, serveur.requestCount)
    }

    /**
     * #407 : chaque reprise ouvre une résidence neuve — son parcours ne retrouve pas celui d'une
     * ouverture précédente du même hôte (un autre compte, d'autres droits), et lit le compte.
     */
    @Test
    fun chaqueRepriseOuvreUneResidenceNeuve() = test {
        connues.retenir(residence)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r2; Path=/; HttpOnly")
        serveur.repondre(200, """{"site_nom": "Connue"}""") // GET /config, relu à la reprise (#451)
        parcours.ouvrirDOffice()
        advanceUntilIdle()
        val premiere = parcours.etat.value.ouverture
        assertTrue("une ouverture, sans compte lu : la résidence le lira", premiere != null && premiere.compte == null)
        serveur.repondre(200, """{"site_nom": "Connue"}""")
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r3; Path=/; HttpOnly")
        serveur.repondre(200, """{"site_nom": "Connue"}""") // GET /config, relu à la reprise (#451)
        parcours.changerDeResidence(residence)
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertTrue("une résidence neuve", parcours.etat.value.ouverture?.id != premiere?.id)
    }

    /**
     * #451 (coprofirst-ios#512) : rouverte par la biométrie, la résidence ne repasse pas par la
     * découverte ; GET /config se relit à la reprise, et elle s'ouvre avec la suspension, le
     * contrat et le logiciel (#485) servis AUJOURD'HUI — gardés d'un lancement à l'autre. Le reste (le nom) attend la
     * découverte. Sans cela, une porte que le serveur a passée depuis resterait fermée.
     */
    @Test
    fun laRepriseRelitLaSuspensionEtLeContratServis() = test {
        val gardee = residence.copy(versionContrat = ancienne)
        connues.retenir(gardee)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r2; Path=/; HttpOnly")
        serveur.repondre(200, """{"site_nom": "Autre nom", "version_contrat": "$VERSION_CONTRAT_PLANCHER", "version_logicielle": "3.147.0", "installation_suspendue": "1"}""")
        parcours.ouvrirDOffice()
        advanceUntilIdle()
        val servie = gardee.copy(versionContrat = VERSION_CONTRAT_PLANCHER, versionLogicielle = "3.147.0", suspendue = true)
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertEquals("le nom attend la découverte", servie, parcours.etat.value.ouverte)
        assertEquals("gardée d'un lancement à l'autre", servie, InstallationsConnues(stockage, CoffreEnMemoire()).derniere)
    }

    /**
     * #724 : « Utiliser le mot de passe » part de la résidence gardée, au contrat d'avant cette version de l'app. Sans
     * relecture, la passkey disparaîtrait de la connexion, et la session ouverte par le mot de passe fermerait ce que le
     * plancher offre (la modération, le push, les TV).
     */
    @Test
    fun unContratGardeTropAncienSeRelitALaConnexion() = test {
        connues.retenir(residence.copy(versionContrat = ancienne))
        gardees.garder(hote, "r1")
        val aJour = """{"site_nom": "Connue", "version_contrat": "$VERSION_CONTRAT_PLANCHER"}"""
        val parcours = lancer()
        parcours.utiliserMotDePasse()
        assertFalse(parcours.etat.value.passkeyServie)
        serveur.repondre(200, aJour)
        parcours.navigateur.relireLaResidence()
        advanceUntilIdle()
        assertTrue("la passkey s'offre", parcours.etat.value.passkeyServie)
        // La relecture manquée (sans réseau, par exemple) : la connexion la refait.
        val sansRelecture = lancer()
        sansRelecture.utiliserMotDePasse()
        sansRelecture.saisirEmail("a@exemple.test")
        sansRelecture.saisirMotDePasse("secret")
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r2; Path=/; HttpOnly")
        serveur.repondre(200, aJour)
        serveur.repondre(404) // GET /auth/me, lu sitôt connecté (#391)
        sansRelecture.seConnecter()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, sansRelecture.etat.value.ecran)
        assertTrue("la session s'ouvre au contrat servi", sansRelecture.etat.value.ouverte!!.sertLePlancher)
        assertEquals("gardé d'un lancement à l'autre", VERSION_CONTRAT_PLANCHER, connues.derniere?.versionContrat)
    }

    /** #451 : une relecture en échec (ici, le serveur en 503) garde ce qui est connu. */
    @Test
    fun uneRelectureEnEchecGardeCeQuiEstConnu() = test {
        val gardee = residence.copy(versionContrat = ancienne, suspendue = true)
        connues.retenir(gardee)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r2; Path=/; HttpOnly")
        serveur.repondre(503)
        parcours.ouvrirDOffice()
        advanceUntilIdle()
        assertEquals(EcranEntree.Espace, parcours.etat.value.ecran)
        assertEquals(gardee, parcours.etat.value.ouverte)
        assertEquals(gardee, connues.derniere)
    }

    @Test
    fun unJetonRefuseMeneAuMotDePasseCourrielPreRempli() = test {
        connues.retenir(residence)
        connues.retenirIdentifiant("a@exemple.test", residence)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        serveur.repondre(401)
        parcours.ouvrirSessionGardee()
        advanceUntilIdle()
        val etat = parcours.etat.value
        assertEquals(EcranEntree.Connexion, etat.ecran)
        assertEquals(ErreurService.SessionExpiree, etat.erreurConnexion)
        assertEquals("a@exemple.test", etat.email)
        assertTrue(etat.parMotDePasse)
        assertFalse(gardees.contient(hote))
        assertEquals("la mesure jette ce qui restait pour elle", listOf(residence), closes)
        // Plus rien de gardé : le retour mène à l'accueil.
        parcours.retour()
        assertEquals(EcranEntree.Accueil, parcours.etat.value.ecran)
    }

    /**
     * #731, comme l'iOS (`oublierCeQuiEstGarde`) : la session gardée refusée, la page retenue de
     * CETTE résidence s'efface. Le push et la montre ne sont pas déliés : la résidence n'a pas été fermée.
     */
    @Test
    fun unJetonRefuseEffaceLaPageRetenueSansDelierLeReste() = test {
        val autre = "https://autre.exemple.test"
        connues.retenir(residence)
        gardees.garder(hote, "r1")
        for (url in listOf(residence.url, autre)) marques.ecrire(url, PAGE)
        val parcours = lancer()
        serveur.repondre(401)
        parcours.ouvrirSessionGardee()
        advanceUntilIdle()
        assertEquals(EcranEntree.Connexion, parcours.etat.value.ecran)
        assertNull(marques.lire(residence.url))
        assertEquals(PAGE, marques.lire(autre))
        assertEquals(emptyList<String>(), fermees)
    }

    /** #731 : une annulation ou une panne ne perd rien — la page retenue attend la prochaine ouverture. */
    @Test
    fun uneRepriseAnnuleeOuEnPanneGardeLaPageRetenue() = test {
        connues.retenir(residence)
        gardees.garder(hote, "r1")
        marques.ecrire(residence.url, PAGE)
        val parcours = lancer()
        gardees.refuser = true
        parcours.ouvrirSessionGardee()
        advanceUntilIdle()
        assertEquals(PAGE, marques.lire(residence.url))
        gardees.refuser = false
        serveur.repondre(503)
        parcours.ouvrirSessionGardee()
        advanceUntilIdle()
        assertEquals(EcranEntree.Retour, parcours.etat.value.ecran)
        assertEquals(PAGE, marques.lire(residence.url))
    }

    @Test
    fun uneBiometrieAnnuleeLaisseLEcranDeRetourSansRienDire() = test {
        connues.retenir(residence)
        gardees.garder(hote, "r1")
        gardees.refuser = true
        val parcours = lancer()
        parcours.ouvrirSessionGardee()
        advanceUntilIdle()
        assertEquals(EcranEntree.Retour, parcours.etat.value.ecran)
        assertNull(parcours.etat.value.erreurReprise)
        parcours.utiliserMotDePasse()
        assertEquals(EcranEntree.Connexion, parcours.etat.value.ecran)
        // Le retour système ramène à l'écran de retour : la session reste gardée.
        parcours.retour()
        assertEquals(EcranEntree.Retour, parcours.etat.value.ecran)
    }

    @Test
    fun sansSessionGardeeLaDerniereResidenceOuvreLaConnexionPreRemplie() = test {
        connues.retenir(residence)
        connues.retenirIdentifiant("a@exemple.test", residence)
        serveur.repondre(200, """{"site_nom": "Connue"}""")
        val parcours = lancer()
        advanceUntilIdle()
        val etat = parcours.etat.value
        assertEquals(EcranEntree.Connexion, etat.ecran)
        assertEquals("connue.exemple.test", etat.saisie)
        assertEquals("Connue", etat.reconnue?.nom)
        assertEquals("a@exemple.test", etat.email)
    }

    @Test
    fun gardeProposeeUneFoisApresLaConnexionPuisActivee() = test {
        connues.retenir(residence)
        serveur.repondre(200, """{"site_nom": "Connue"}""")
        val parcours = lancer()
        advanceUntilIdle()
        parcours.saisirEmail("a@exemple.test")
        parcours.saisirMotDePasse("secret")
        serveur.repondre(200, "{}", "Set-Cookie" to "refresh_token=r1; Path=/; HttpOnly")
        serveur.repondre(404) // GET /auth/me, lu sitôt connecté (#391)
        parcours.seConnecter()
        advanceUntilIdle()
        assertTrue(parcours.etat.value.proposerGarde)
        assertEquals("a@exemple.test", connues.identifiant(residence))
        parcours.activerGarde()
        advanceUntilIdle()
        assertEquals(IssueGarde.Gardee(ProtectionSession.Biometrie), parcours.etat.value.issueGarde)
        assertTrue(gardees.contient(hote))
        parcours.fermerGarde()
        assertFalse(parcours.etat.value.proposerGarde)
        // Se déconnecter efface la session gardée, garde le courriel, et repropose la garde.
        serveur.repondre(200)
        parcours.deconnecter()
        advanceUntilIdle()
        assertFalse(gardees.contient(hote))
        assertFalse(connues.gardeProposee(residence))
        assertEquals("a@exemple.test", parcours.etat.value.email)
    }

    @Test
    fun oublierToutEfaceLesSessionsGardeesEtLesCourriels() = test {
        connues.retenir(residence)
        connues.retenirIdentifiant("a@exemple.test", residence)
        gardees.garder(hote, "r1")
        val parcours = lancer()
        serveur.repondre(200) // POST /auth/logout (#177)
        parcours.oublierTout()
        advanceUntilIdle()
        assertEquals(EtatEntree(), parcours.etat.value)
        assertFalse(gardees.contient(hote))
        assertNull(connues.identifiant(residence))
    }

    private companion object {
        val PAGE = MarquePage("PLUS", pageDePlus = "profil")
    }
}
