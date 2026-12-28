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

    /** Le refus de la mesure d'audience se relit avec les droits : un geste au Profil vaut aussitôt (#144). */
    @Test
    fun leRefusDeLaMesureSeRelit() = runTest {
        val parcours = parcours(Compte(moi("""["résident"]"""), moi("""["résident"]""", refus = true)))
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

    /** Un compte qui n'a pas répondu à la question de la mesure : le serveur sert aussi « refus » (coprofirst#4226). */
    private val sansReponse = moi("""["résident"]""", refus = true).copy(telemetrieADemander = true)

    /** #757 : sans réponse, les pages partent ; un « Non » vaut aussitôt, même si le compte ne se relit pas. */
    @Test
    fun laReponseALaMesureVautSansAttendreLaRelecture() = runTest {
        val serveur = Compte(sansReponse, null)
        val parcours = parcours(serveur)
        assertEquals("pas encore répondu n'est pas un refus", false, parcours.etat.value.refusMesure)
        assertTrue(parcours.etat.value.questionAPoser)
        parcours.repondreMesure(accepte = false, mesure = null)
        assertEquals(listOf(false), serveur.reponses)
        assertEquals("la relecture a été tentée", 2, serveur.lectures)
        assertEquals(true, parcours.etat.value.refusMesure)
        assertFalse(parcours.etat.value.questionAPoser)
    }

    /** #757 : fermer n'est pas répondre — rien ne part, et la question revient à une autre ouverture. */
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
        parLien.fermerLaQuestion()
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

    /** #757 : une réponse que le serveur n'a pas prise laisse la question posée. */
    @Test
    fun uneReponseNonEnregistreeLaisseLaQuestion() = runTest {
        val parcours = parcours(Compte(sansReponse).apply { refuseLaReponse = true })
        val echec = runCatching { parcours.repondreMesure(accepte = true, mesure = null) }.exceptionOrNull()
        assertTrue("$echec", echec is ErreurService.Injoignable)
        assertTrue(parcours.etat.value.questionAPoser)
    }
}
