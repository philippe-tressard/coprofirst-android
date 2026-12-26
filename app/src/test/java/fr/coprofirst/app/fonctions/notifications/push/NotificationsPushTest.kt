// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications.push

import fr.coprofirst.api.VERSION_CONTRAT_PLANCHER
import fr.coprofirst.app.commun.ReglagesEnMemoire
import fr.coprofirst.app.session.AdresseInstallation
import fr.coprofirst.app.session.CoffreEnMemoire
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Les notifications push : drapeau éteint = rien ; plancher servi (#311) ; offre au bon moment ; enregistrer, retirer, retrouver. */
class NotificationsPushTest {
    private val sessions = SessionsParHote(OkHttpClient())
    private val glycines = session("glycines.exemple.test")
    private val tilleuls = session("tilleuls.exemple.test")

    private fun session(hote: String, contrat: String? = VERSION_CONTRAT_PLANCHER) =
        SessionOuverte(Installation("https://$hote", "Résidence", versionContrat = contrat), sessions)

    private class Centre(var autorisation: AutorisationPush) : CentreNotifications {
        var inscriptions = 0
        var demandes = 0
        val retires = mutableListOf<String>()

        override fun autorisation() = autorisation

        override fun demandeFaite() {
            demandes++
        }

        override fun inscrire() {
            inscriptions++
        }

        override fun retirer(abonnement: String) {
            retires += abonnement
        }
    }

    /** Ce qui est parti : « POST hôte abonnement » ou « DELETE hôte abonnement ». */
    private class Releve(var echoue: Boolean = false) : ServiceAppareils {
        val requetes = mutableListOf<String>()
        val appareils = mutableListOf<AppareilPush>()

        override suspend fun enregistrer(appareil: AppareilPush, session: SessionOuverte) {
            requetes += "POST ${session.installation.url} ${appareil.abonnement}"
            appareils += appareil
            if (echoue) throw ErreurService.Injoignable
        }

        override suspend fun retirer(abonnement: String, session: SessionOuverte) {
            requetes += "DELETE ${session.installation.url} $abonnement"
            if (echoue) throw ErreurService.Injoignable
        }

        var pendant: suspend () -> Unit = {}
        var lecture: LectureAlerte = LectureAlerte.Rien
        val lues = mutableListOf<String>()
        private var jetons = 0

        override suspend fun jetonDeLecture(abonnement: String, session: SessionOuverte): JetonLecture {
            requetes += "JETON ${session.installation.url} $abonnement"
            pendant()
            return JetonLecture("lecture-${++jetons}")
        }

        override suspend fun derniereAlerte(residence: AdresseInstallation, jeton: JetonLecture): LectureAlerte {
            lues += "${residence.url} ${jeton.valeur}"
            pendant()
            return lecture
        }
    }

    private var horloge = Instant.parse("2026-11-16T10:00:00Z")
    private val reglages = ReglagesEnMemoire()
    private val centre = Centre(AutorisationPush.ACCORDEE)
    private val releve = Releve()
    private val coffre = CoffreEnMemoire()

    private fun push(actif: Boolean = true) =
        NotificationsPush(centre, releve, reglages, EnvironnementPush.PRODUCTION, coffre, actif) { horloge }

    /** #280 : le relais est allumé — par défaut, une résidence au plancher reçoit l'offre. */
    @Test
    fun leRelaisEstAllumePourLaVersionSuivante() {
        assertTrue("le drapeau du relais (RelaisPush.ACTIF)", RelaisPush.ACTIF)
        centre.autorisation = AutorisationPush.NON_DEMANDEE
        val p = NotificationsPush(centre, releve, reglages, EnvironnementPush.PRODUCTION, coffre) { horloge }
        assertTrue(p.relaisActif)
        p.lireAutorisation()
        assertTrue(p.offreDue(glycines.installation))
    }

    @Test
    fun drapeauEteintRienNeSeProposeNiNePart() = runTest {
        centre.autorisation = AutorisationPush.NON_DEMANDEE
        val p = push(actif = false)
        p.lireAutorisation()
        assertFalse(p.offreDue(glycines.installation))
        centre.autorisation = AutorisationPush.ACCORDEE
        p.residenceOuverte(glycines)
        p.jetonRecu(JetonPush("abc"))
        p.apresDemande(accordee = true)
        assertTrue(releve.requetes.isEmpty())
        assertEquals(0, centre.inscriptions)
        assertTrue(reglages.valeurs.keys.none { it.startsWith("abonnement:") })
    }

    @Test
    fun lOffreSeProposeUneFoisPuisSeTaitQuatorzeJours() {
        centre.autorisation = AutorisationPush.NON_DEMANDEE
        val p = push()
        assertFalse("pas avant de connaître l'autorisation", p.offreDue(glycines.installation))
        p.lireAutorisation()
        assertTrue(p.offreDue(glycines.installation))
        p.reporter()
        assertFalse(p.offreDue(glycines.installation))
        horloge += Duration.ofDays(14)
        assertFalse(p.offreDue(glycines.installation))
        horloge += Duration.ofMinutes(1)
        assertTrue(p.offreDue(glycines.installation))
        // Le report survit au redémarrage de l'app.
        horloge -= Duration.ofDays(1)
        assertFalse(push().apply { lireAutorisation() }.offreDue(glycines.installation))
        for (repondue in listOf(AutorisationPush.ACCORDEE, AutorisationPush.REFUSEE)) {
            centre.autorisation = repondue
            assertFalse(push().apply { lireAutorisation() }.offreDue(glycines.installation))
        }
    }

    /**
     * #280, #311 : le relais part du plancher, plus d'une porte ; une résidence qui ne dit pas son
     * contrat n'a ni offre, ni jeton — comme l'iOS.
     */
    @Test
    fun sansContratLisibleNiOffreNiJeton() = runTest {
        val ancienne = session("ancienne.exemple.test", contrat = null)
        centre.autorisation = AutorisationPush.NON_DEMANDEE
        val p = push()
        p.lireAutorisation()
        assertTrue(p.offreDue(glycines.installation))
        assertFalse(p.offreDue(ancienne.installation))
        centre.autorisation = AutorisationPush.ACCORDEE
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(ancienne)
        p.jetonRecu(JetonPush("def"))
        assertTrue(releve.requetes.isEmpty())
        assertNull(p.abonnements.existant(ancienne.installation.url))
    }

    /** Arrivée app ouverte, comme `presentation` de l'iOS : la résidence à l'écran se relit, une autre sonne. */
    @Test
    fun uneArriveeSeJugeParLaResidenceOuverte() = runTest {
        val p = push()
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(tilleuls)
        val deTilleuls = p.abonnements.existant(tilleuls.installation.url)!!
        p.residenceOuverte(glycines)
        val deGlycines = p.abonnements.existant(glycines.installation.url)!!
        assertEquals(ArriveePush.ResidenceOuverte(glycines.installation.url), p.arrivee(deGlycines, auPremierPlan = true))
        assertEquals(ArriveePush.Avertir, p.arrivee(deTilleuls, auPremierPlan = true))
        assertEquals(ArriveePush.Ignoree, p.arrivee("inconnu-de-cet-appareil", auPremierPlan = true))
        assertEquals(ArriveePush.Ignoree, p.arrivee(null, auPremierPlan = true))
    }

    /**
     * App en arrière-plan, la résidence restée ouverte SONNE (#501) : le relais n'envoie plus qu'un
     * message de données (coprofirst#3506), que l'app reçoit même hors de l'écran — comme l'iOS, seul
     * le premier plan range l'avis sans bruit. Un abonnement inconnu ne montre toujours rien.
     */
    @Test
    fun enArrierePlanLaResidenceOuverteSonne() = runTest {
        val p = push()
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(glycines)
        val deGlycines = p.abonnements.existant(glycines.installation.url)!!
        assertEquals(ArriveePush.Avertir, p.arrivee(deGlycines, auPremierPlan = false))
        assertEquals(ArriveePush.Ignoree, p.arrivee("inconnu-de-cet-appareil", auPremierPlan = false))
    }

    @Test
    fun activerNoteLaDemandeEtNInscritQueSurUnOui() {
        val p = push()
        p.apresDemande(accordee = false)
        assertEquals(1, centre.demandes)
        assertEquals(0, centre.inscriptions)
        p.apresDemande(accordee = true)
        assertEquals(1, centre.inscriptions)
    }

    @Test
    fun lAppareilSEnregistreUneFoisParResidenceAvecSonAbonnement() = runTest {
        val p = push()
        p.residenceOuverte(glycines)
        assertTrue("sans jeton, rien ne part", releve.requetes.isEmpty())
        p.jetonRecu(JetonPush("abc"))
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(glycines)
        assertEquals(1, releve.requetes.size)
        val abonnement = p.abonnements.existant(glycines.installation.url)!!
        assertEquals("POST https://glycines.exemple.test $abonnement", releve.requetes.single())
        assertEquals(AppareilPush(JetonPush("abc"), EnvironnementPush.PRODUCTION, abonnement), releve.appareils.single())
        p.residenceOuverte(tilleuls)
        assertNotEquals(abonnement, p.abonnements.existant(tilleuls.installation.url))
        // Un jeton neuf s'enregistre de nouveau.
        p.jetonRecu(JetonPush("def"))
        assertEquals(3, releve.requetes.size)
    }

    @Test
    fun sansAutorisationRienNePartEtUnEchecSeRetente() = runTest {
        centre.autorisation = AutorisationPush.REFUSEE
        val p = push()
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(glycines)
        assertTrue(releve.requetes.isEmpty())
        centre.autorisation = AutorisationPush.ACCORDEE
        releve.echoue = true
        p.residenceOuverte(glycines)
        releve.echoue = false
        p.residenceOuverte(glycines)
        assertEquals(2, releve.requetes.size)
    }

    @Test
    fun laDeconnexionRetireEtOublieMemeSiLeServeurNeRepondPas() = runTest {
        val p = push()
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(glycines)
        val abonnement = p.abonnements.existant(glycines.installation.url)!!
        assertEquals(glycines.installation.url, p.residenceDe(abonnement))
        releve.echoue = true
        p.residenceFermee(glycines)
        assertEquals("DELETE https://glycines.exemple.test $abonnement", releve.requetes.last())
        assertNull(p.abonnements.existant(glycines.installation.url))
        assertNull("une notification qui arriverait encore ne mène plus à rien", p.residenceDe(abonnement))
        assertNull(p.residenceDe(null))
    }

    /** #150 : le parcours donne une session NEUVE à chaque geste — la fermeture se juge par la résidence. */
    @Test
    fun uneResidenceFermeeParUneAutreSessionNeSeReenregistrePas() = runTest {
        val p = push()
        centre.autorisation = AutorisationPush.ACCORDEE
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(glycines)
        p.residenceFermee(session("glycines.exemple.test"))
        val avant = releve.requetes.size
        p.jetonRecu(JetonPush("neuf"))
        assertEquals("aucun enregistrement auprès d'une résidence fermée", avant, releve.requetes.size)
    }

    // #701 : le jeton de lecture, et le détail d'une alerte

    private val alerte = LectureAlerte.Lue(AlerteLue("⚡ Coupure d'eau", emptyList(), "Ce matin.", "/tickets/12"))
    private val detaillee = session("detaillee.exemple.test", VersionContrat.ALERTE_DETAILLEE.toString())

    private suspend fun ouvrir(p: NotificationsPush, session: SessionOuverte): String {
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(session)
        return p.abonnements.existant(session.installation.url)!!
    }

    @Test
    fun leJetonDeLectureNeSeDemandeQuALaVersionQuiLeSert() = runTest {
        val p = push()
        val ancien = ouvrir(p, glycines)
        assertFalse(p.saitLireLAlerte(ancien))
        assertEquals(LectureAlerte.Rien, p.lireLAlerte(ancien))
        assertTrue("sans jeton, rien ne se lit", releve.lues.isEmpty())
        val abonnement = ouvrir(p, detaillee)
        assertEquals("JETON https://detaillee.exemple.test $abonnement", releve.requetes.last())
        assertEquals(1, releve.requetes.count { it.startsWith("JETON") })
        assertTrue(p.saitLireLAlerte(abonnement))
        releve.lecture = alerte
        assertEquals(alerte, p.lireLAlerte(abonnement))
        assertEquals(listOf("https://detaillee.exemple.test lecture-1"), releve.lues)
        assertTrue("jamais aux réglages, en clair", reglages.valeurs.values.none { "lecture-1" in it })
    }

    @Test
    fun laDeconnexionOublieLeJetonEtOteLaBanniere() = runTest {
        val p = push()
        val abonnement = ouvrir(p, detaillee)
        p.residenceFermee(detaillee)
        assertEquals(listOf(abonnement), centre.retires)
        assertFalse(p.saitLireLAlerte(abonnement))
        assertNull(coffre.lire("lecture-alerte.${detaillee.installation.url}"))
    }

    /** Couper les notifications dans Android n'efface pas le jeton : la page de confidentialité le dit (coprofirst-site#329). */
    @Test
    fun couperLesNotificationsNEffacePasLeJeton() = runTest {
        val p = push()
        val abonnement = ouvrir(p, detaillee)
        centre.autorisation = AutorisationPush.REFUSEE
        p.residenceOuverte(detaillee)
        assertEquals("aucun autre jeton ne se demande", 1, releve.requetes.count { it.startsWith("JETON") })
        assertTrue(p.saitLireLAlerte(abonnement))
        p.residenceFermee(detaillee)
        assertFalse("la déconnexion l'efface toujours", p.saitLireLAlerte(abonnement))
    }

    /** Quittée pendant une requête : le jeton rendu ne se garde pas, l'alerte lue ne se montre pas. */
    @Test
    fun uneResidenceQuitteeEntreTempsNeGardeNiNeMontreRien() = runTest {
        val p = push()
        releve.pendant = { p.residenceFermee(detaillee) }
        p.jetonRecu(JetonPush("abc"))
        p.residenceOuverte(detaillee)
        assertNull(coffre.lire("lecture-alerte.${detaillee.installation.url}"))
        releve.pendant = {}
        val abonnement = ouvrir(p, detaillee)
        releve.lecture = alerte
        releve.pendant = { p.residenceFermee(detaillee) }
        assertEquals(LectureAlerte.Rien, p.lireLAlerte(abonnement))
    }

    /** Un jeton refusé s'oublie — sauf s'il a été remplacé pendant la lecture. */
    @Test
    fun unJetonRefuseSOublieSaufRemplace() = runTest {
        val p = push()
        val abonnement = ouvrir(p, detaillee)
        releve.lecture = LectureAlerte.JetonRefuse
        releve.pendant = { coffre.ranger("neuf", "lecture-alerte.${detaillee.installation.url}") }
        p.lireLAlerte(abonnement)
        assertTrue(p.saitLireLAlerte(abonnement))
        releve.pendant = {}
        p.lireLAlerte(abonnement)
        assertFalse(p.saitLireLAlerte(abonnement))
    }

    @Test
    fun lAbonnementEstOpaqueEtDansLeMotifDuContrat() {
        val tires = List(50) { AbonnementsPush.tirer() }
        assertTrue(tires.all { Regex("^[A-Za-z0-9_-]{16,64}$").matches(it) })
        assertEquals(50, tires.toSet().size)
    }

    @Test
    fun leJetonNeSEcritJamais() {
        val jeton = JetonPush("secret-123")
        assertEquals(JetonPush.MASQUE, jeton.toString())
        assertFalse(AppareilPush(jeton, EnvironnementPush.PRODUCTION, "x".repeat(16)).toString().contains("secret"))
    }
}
