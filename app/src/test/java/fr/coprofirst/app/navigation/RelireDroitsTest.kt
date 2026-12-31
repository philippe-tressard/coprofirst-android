// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.navigation

import fr.coprofirst.api.infrastructure.Serializer
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.SessionsParHote
import fr.coprofirst.app.session.audience.ReponseMesure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Les droits du compte se relisent depuis un écran, après un rôle qu'on se retire (#87). */
@OptIn(ExperimentalCoroutinesApi::class)
class RelireDroitsTest {
    @Before fun principal() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun rendre() = Dispatchers.resetMain()

    private fun moi(roles: String, refus: Boolean = false, temporaire: Boolean? = null, passkey: Boolean? = null, moyens: Boolean? = null) = Serializer.kotlinxSerializationJson.decodeFromString<UserRead>(
        """{${temporaire?.let { "\"mot_de_passe_a_changer\": $it, " } ?: ""}${passkey?.let { "\"passkey_a_enregistrer\": $it, " } ?: ""}${moyens?.let { "\"moyens_a_revoir\": $it, " } ?: ""}"opt_out_telemetrie": $refus, "id": 7, "nom": "Essai", "prenom": "Camille", "email": "camille@residence.example.test",
            "statut": "copropriétaire_résident", "role": "résident", "roles": $roles, "actif": true,
            "onboarding_complete": true, "onboarding_etape": 0, "preferences_notifications": "{}",
            "cree_le": "2026-03-02T10:00:00", "nom_affiche": "Camille ESSAI", "nom_aide_affiche": ""}""",
    )

    /** Le serveur, tel qu'il répond au fil des relectures : une réponse par appel, ou un refus. */
    private class Compte(vararg reponses: UserRead?) : ServiceCompte {
        private val file = ArrayDeque(reponses.toList())
        var lectures = 0
        override suspend fun moi(): UserRead = (lectures++).let { file.removeFirst() } ?: throw ErreurService.SessionExpiree
        override suspend fun nonLues() = 0
        val reponses = mutableListOf<Boolean>()
        var refuseLaReponse = false
        override suspend fun repondreMesure(accepte: Boolean) {
            if (refuseLaReponse) throw ErreurService.Injoignable
            reponses += accepte
        }
        var fermetures = 0
        var refuseLaFermeture = false
        override suspend fun fermerLaQuestion() {
            fermetures++
            if (refuseLaFermeture) throw ErreurService.Injoignable
        }

        var reports = 0
        override suspend fun reporterLaQuestion() {
            reports++
            if (refuseLaFermeture) throw ErreurService.Injoignable
        }

        override suspend fun moyensDEntree() = emptyList<MoyenDEntree>()
        override suspend fun repondreAuxMoyens(motDePasse: String, reponses: Map<MoyenDEntree, Boolean>) = moi()
    }

    private fun parcours(compte: ServiceCompte, lu: UserRead? = null) = ParcoursResidence(
        SessionOuverte(Installation("https://residence.test", "Les Glycines"), SessionsParHote(OkHttpClient()), Dispatchers.Unconfined),
        compte,
        CompteurNonLues(),
        lu,
    )

    @Test
    fun unRoleRetireASoiMemeVautAussitot() = runTest {
        val parcours = parcours(Compte(moi("""["admin"]"""), moi("""["résident"]""")))
        assertTrue("l'administrateur, à l'ouverture", parcours.etat.value.droits.administrateur)
        val relu = parcours.relireDroits()
        assertFalse("le rôle retiré : plus d'administration", parcours.etat.value.droits.administrateur)
        assertEquals("le compte relu est rendu, son identifiant gardé (#538)", relu?.id, parcours.etat.value.idDuCompte)
    }

    /** #816 : un lien attend les droits du compte — connus dès qu'il est lu, et tenus pour connus s'il ne se lit pas, sinon il attendrait toujours. */
    @Test
    fun unCompteIllisibleNeRetientPasLeLien() = runTest {
        assertTrue("lu", parcours(Compte(moi("""["résident"]"""))).etat.value.droitsConnus)
        assertTrue("lu avant d'ouvrir", parcours(Compte(), lu = moi("""["résident"]""")).etat.value.droitsConnus)
        assertTrue("refusé", parcours(Compte(null)).etat.value.droitsConnus)
        assertFalse("la réponse n'est pas venue", parcours(object : ServiceCompte by Compte() {
            override suspend fun moi(): UserRead = kotlinx.coroutines.awaitCancellation()
        }).etat.value.droitsConnus)
    }

    /** Le refus de la mesure d'audience se relit avec les droits : un geste au Profil vaut aussitôt (#144). */
    @Test
    fun leRefusDeLaMesureSeRelit() = runTest {
        val parcours = parcours(Compte(moi("""["résident"]"""), moi("""["résident"]""", refus = true).copy(telemetrieMuette = true)))
        assertEquals(false, parcours.etat.value.refusMesure)
        parcours.relireDroits()
        assertEquals(true, parcours.etat.value.refusMesure)
    }

    @Test
    fun uneRelectureEchoueeGardeLesDroitsDAvant() = runTest {
        val parcours = parcours(Compte(moi("""["admin"]"""), null))
        assertNull("l'échec se dit", parcours.relireDroits())
        assertTrue(parcours.etat.value.droits.administrateur)
    }

    /**
     * #371 : `mot_de_passe_a_changer` ferme la résidence derrière « Choisir votre mot de passe » ;
     * le mot de passe choisi, le compte relu fait tomber le drapeau. Absent (un serveur qui ne le
     * sert pas), il vaut faux.
     */
    @Test
    fun leMotDePasseTemporaireFermeLaResidenceJusquASaRelecture() = runTest {
        val parcours = parcours(Compte(moi("""["admin"]""", temporaire = true), null, moi("""["admin"]""", temporaire = false)))
        assertTrue("le drapeau lu à l'ouverture", parcours.etat.value.motDePasseAChanger)
        assertNull("une relecture ratée le garde", parcours.relireDroits())
        assertTrue(parcours.etat.value.motDePasseAChanger)
        assertNotNull("relu, le compte se rend", parcours.relireDroits())
        assertFalse("relu, il tombe", parcours.etat.value.motDePasseAChanger)
        assertFalse(parcours(Compte(moi("""["résident"]"""))).etat.value.motDePasseAChanger)
    }

    /**
     * #638 : `passkey_a_enregistrer` (greffé, coprofirst v4.17.0) ferme la résidence derrière
     * « Enregistrer votre passkey » ; la passkey enregistrée sur le site, le compte relu fait tomber
     * le drapeau. Absent (une installation plus ancienne), il vaut faux : rien ne se ferme.
     */
    @Test
    fun laPasskeyAEnregistrerFermeLaResidenceJusquASaRelecture() = runTest {
        val parcours = parcours(Compte(moi("""["admin"]""", passkey = true), null, moi("""["admin"]""", passkey = false)))
        assertTrue("le drapeau lu à l'ouverture", parcours.etat.value.passkeyAEnregistrer)
        assertNull("une relecture ratée le garde", parcours.relireDroits())
        assertTrue(parcours.etat.value.passkeyAEnregistrer)
        assertNotNull("relu, le compte se rend", parcours.relireDroits())
        assertFalse("relu, il tombe", parcours.etat.value.passkeyAEnregistrer)
        assertFalse("absent, il vaut faux", parcours(Compte(moi("""["admin"]"""))).etat.value.passkeyAEnregistrer)
    }

    /**
     * #758 : ce qui ouvre le compte se revoit à la CONNEXION qui suit la réinitialisation. Une relecture — au retour dans l'app,
     * d'une session gardée — ne pose pas la question ; « Plus tard », ou une réponse donnée ailleurs, la retire.
     */
    @Test
    fun lesMoyensDEntrerSeRevoientALaConnexionSeulement() = runTest {
        val aRevoir = moi("""["résident"]""", moyens = true)
        val connecte = parcours(Compte(aRevoir, moi("""["résident"]""", moyens = false)), lu = aRevoir)
        assertTrue("à la connexion", connecte.etat.value.moyensARevoir)
        connecte.relireDroits()
        assertTrue("toujours à revoir : la question reste", connecte.etat.value.moyensARevoir)
        connecte.relireDroits()
        assertFalse("répondu ailleurs, elle tombe", connecte.etat.value.moyensARevoir)

        val plusTard = parcours(Compte(aRevoir), lu = aRevoir)
        plusTard.remettreLesMoyens()
        plusTard.relireDroits()
        assertFalse("remise, elle ne revient pas dans la session", plusTard.etat.value.moyensARevoir)
        assertFalse("une session gardée ne la pose pas", parcours(Compte(aRevoir)).etat.value.moyensARevoir)
        assertFalse("absent, il vaut faux", parcours(Compte(), lu = moi("""["résident"]""")).etat.value.moyensARevoir)
    }

    /** #758 : la réponse rend le compte à jour, et la question tombe avec lui. */
    @Test
    fun laReponseAuxMoyensDEntrerFermeLaQuestion() = runTest {
        val parcours = parcours(Compte(moi("""["résident"]""", moyens = false)), lu = moi("""["résident"]""", moyens = true))
        parcours.repondreAuxMoyens("un-secret", emptyMap())
        assertFalse(parcours.etat.value.moyensARevoir)
    }

    /**
     * #391 : le compte lu à la connexion, avant d'ouvrir, fait l'état dès la création — la porte,
     * les droits — sans relecture (le serveur ne voit aucun second GET /auth/me).
     */
    @Test
    fun leCompteLuALaConnexionFaitLEtatSansRelecture() = runTest {
        val serveur = Compte()
        val parcours = parcours(serveur, lu = moi("""["admin"]""", temporaire = true))
        assertTrue("la porte, dès la création", parcours.etat.value.motDePasseAChanger)
        assertTrue("les droits du compte, dès la création", parcours.etat.value.droits.administrateur)
        assertEquals("aucune relecture", 0, serveur.lectures)
    }

    /** Un compte qui n'a pas répondu à la question de la mesure : le serveur sert aussi « refus » (coprofirst#4226), et dit de la poser. */
    private val sansReponse = moi("""["résident"]""", refus = true).copy(telemetrieADemander = true, telemetrieQuestionAPoser = true)

    /** #757 : sans réponse, les pages partent ; un « Non, anonyme » vaut aussitôt, même si le compte ne se relit pas, et elles partent encore (#769). */
    @Test
    fun laReponseALaMesureVautSansAttendreLaRelecture() = runTest {
        val serveur = Compte(sansReponse, null)
        val parcours = parcours(serveur)
        assertEquals("pas encore répondu n'est pas un refus", false, parcours.etat.value.refusMesure)
        assertTrue(parcours.etat.value.questionAPoser)
        parcours.repondreMesure(accepte = false, mesure = null)
        assertEquals(listOf(false), serveur.reponses)
        assertEquals("la relecture a été tentée", 2, serveur.lectures)
        assertEquals(ReponseMesure.ANONYME, parcours.etat.value.reponseMesure)
        assertEquals(false, parcours.etat.value.refusMesure)
        assertFalse(parcours.etat.value.questionAPoser)
    }

    private fun questionServie(aPoser: Boolean) = sansReponse.copy(telemetrieQuestionAPoser = aPoser)

    /** coprofirst#4255 : le serveur dit quand poser la question ; sans réponse ne suffit pas. */
    @Test
    fun laQuestionSePoseQuandLeServeurLeDit() = runTest {
        fun posee(aPoser: Boolean) = parcours(Compte(questionServie(aPoser))).etat.value.questionAPoser
        assertFalse("la première venue", posee(aPoser = false))
        assertTrue("un autre jour", posee(aPoser = true))
        val repondu = moi("""["résident"]""").copy(telemetrieADemander = false, telemetrieQuestionAPoser = true)
        assertFalse("une réponse donnée l'emporte", parcours(Compte(repondu)).etat.value.questionAPoser)
    }

    /** coprofirst#4255 : jugée à l'ouverture — une relecture en cours d'usage la retire, elle ne la fait pas surgir. */
    @Test
    fun uneRelectureNeFaitPasSurgirLaQuestion() = runTest {
        val surgie = parcours(Compte(questionServie(false), questionServie(true)))
        surgie.relireDroits()
        assertFalse(surgie.etat.value.questionAPoser)
        val retiree = parcours(Compte(questionServie(true), questionServie(false)))
        retiree.relireDroits()
        assertFalse("fermée sur le site", retiree.etat.value.questionAPoser)
    }

    /** coprofirst#4255 : fermée, le serveur le retient ; un échec ne se dit pas, et un lien n'est pas une fermeture. */
    @Test
    fun laQuestionFermeeSeDitAuServeurQuiLaRetient() = runTest {
        val serveur = Compte(questionServie(true)).apply { refuseLaFermeture = true }
        val parcours = parcours(serveur)
        parcours.remettreLaQuestion()
        assertFalse(parcours.etat.value.questionAPoser)
        assertEquals("un lien passe devant : personne n'a fermé", 0, serveur.fermetures)
        parcours.fermerLaQuestion()
        assertEquals(1, serveur.fermetures)
        assertFalse(parcours.etat.value.questionAPoser)
        assertTrue("fermer n'est pas répondre", serveur.reponses.isEmpty())
    }

    /** #769 : qui avait répondu — oui ou non — se voit reposer la question ; sa réponse la retire, même si le compte ne se relit pas. */
    @Test
    fun laQuestionSeReposeAQuiAvaitRepondu() = runTest {
        for (refus in listOf(false, true)) {
            val avant = moi("""["résident"]""", refus = refus).copy(telemetrieADemander = false, telemetrieMuette = refus, telemetrieQuestionReposee = true)
            val serveur = Compte(avant, null)
            val parcours = parcours(serveur)
            assertTrue(parcours.etat.value.questionAPoser)
            assertTrue(parcours.etat.value.questionReposee)
            assertEquals("un « Non » à l'ancien texte ne mesure rien ; un « Oui » continue", refus, parcours.etat.value.refusMesure)
            parcours.repondreMesure(accepte = false, mesure = null)
            assertEquals(listOf(false), serveur.reponses)
            assertEquals("« Non, anonyme » : les pages partent", false, parcours.etat.value.refusMesure)
            assertFalse(parcours.etat.value.questionAPoser)
        }
    }

    /** #769 : « Plus tard » n'est ni une réponse ni une fermeture, et un échec ne se dit pas. */
    @Test
    fun plusTardRemetLaQuestion() = runTest {
        val serveur = Compte(questionServie(true)).apply { refuseLaFermeture = true }
        val parcours = parcours(serveur)
        parcours.reporterLaQuestion()
        assertFalse(parcours.etat.value.questionAPoser)
        assertEquals(1 to 0, serveur.reports to serveur.fermetures)
        assertTrue(serveur.reponses.isEmpty())
    }

    /** #757 : fermer n'est pas répondre — aucune réponse ne part ; que le serveur la repose encore, et elle revient à une autre ouverture. */
    @Test
    fun fermerLaQuestionNEstPasRepondre() = runTest {
        val serveur = Compte(sansReponse)
        val parcours = parcours(serveur)
        parcours.fermerLaQuestion()
        assertFalse(parcours.etat.value.questionAPoser)
        assertEquals(ReponseMesure.AUCUNE, parcours.etat.value.reponseMesure)
        assertTrue(serveur.reponses.isEmpty())
        assertTrue(parcours(Compte(sansReponse)).etat.value.questionAPoser)
        // Un lien arrive avant que le compte soit lu : la question ne se pose pas à cette ouverture.
        val parLien = parcours(Compte(null, sansReponse))
        parLien.remettreLaQuestion()
        parLien.relireDroits()
        assertFalse(parLien.etat.value.questionAPoser)
    }

    /** #757 : le compte d'une lecture gardée ne pose pas la question ; revenu en ligne, il se relit, et lui seul la pose. */
    @Test
    fun laQuestionAttendUneLectureFraiche() = runTest {
        val serveur = Compte(sansReponse, null, sansReponse)
        val parcours = parcours(serveur)
        parcours.consulter(horsLigne = true)
        assertFalse(parcours.etat.value.questionAPoser)
        parcours.consulter(horsLigne = false)
        assertFalse("la relecture a échoué : toujours pas de question", parcours.etat.value.questionAPoser)
        parcours.relireDroits()
        assertTrue(parcours.etat.value.questionAPoser)
        parcours.consulter(horsLigne = false)
        assertEquals("rien à relire de plus", 3, serveur.lectures)
    }

    /**
     * #782 : un « Non » lu hors ligne a pu être gardé avant `telemetrie_muette` (contrat 4.38.0), qui se lit alors faux : c'est peut-être celui qui
     * promettait de ne plus rien compter. Rien ne part avant la relecture, qui tranche ; un « Oui » gardé, ou sans réponse, ne change pas.
     */
    @Test
    fun unNonGardeHorsLigneCoupeLEnvoiJusquALaRelecture() = runTest {
        val garde = moi("""["résident"]""", refus = true)
        for ((relu, refuse) in listOf(garde to false, garde.copy(telemetrieMuette = true) to true)) {
            val parcours = parcours(Compte(garde, null, relu))
            parcours.consulter(horsLigne = true)
            assertEquals(true, parcours.etat.value.refusMesure)
            parcours.consulter(horsLigne = false)
            assertEquals("la relecture a échoué : toujours rien", true, parcours.etat.value.refusMesure)
            parcours.relireDroits()
            assertEquals(refuse, parcours.etat.value.refusMesure)
        }
        for (autre in listOf(moi("""["résident"]"""), sansReponse)) {
            assertEquals(false, parcours(Compte(autre)).also { it.consulter(horsLigne = true) }.etat.value.refusMesure)
        }
    }

    /** #757 : une réponse que le serveur n'a pas prise laisse la question posée. */
    @Test
    fun uneReponseNonEnregistreeLaisseLaQuestion() = runTest {
        val parcours = parcours(Compte(sansReponse).apply { refuseLaReponse = true })
        val echec = runCatching { parcours.repondreMesure(accepte = true, mesure = null) }.exceptionOrNull()
        assertTrue("$echec", echec is ErreurService.Injoignable)
        assertTrue(parcours.etat.value.questionAPoser)
    }
}
