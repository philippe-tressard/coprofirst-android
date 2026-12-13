// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.coprofirst.app.ThemeCoproFirst
import fr.coprofirst.app.commun.attendreDisparitionTag
import fr.coprofirst.app.commun.attendreTag
import fr.coprofirst.app.commun.attendreTexte
import fr.coprofirst.app.commun.toucherTag
import fr.coprofirst.app.fonctions.espacecs.repereEnregistrer
import fr.coprofirst.app.session.ErreurService
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * Profil › Mes TV (#431), comme l'iOS (`TelevisionsUITests`) : appairer une TV avec le code
 * qu'elle affiche — « Enregistrer » grisé tant que le code n'a pas ses huit lettres, la phrase
 * du serveur sur un code inconnu —, puis la retirer après confirmation.
 */
@RunWith(AndroidJUnit4::class)
class MesTelevisionsInterfaceTest {
    @get:Rule
    val ecran = createComposeRule()

    @Volatile
    private var codeConnu = false
    private val appairees = mutableListOf<SaisieTelevision>()
    private val retirees = mutableListOf<Int>()
    private val salon = TelevisionDuCompte(4, "Salon", Instant.parse("2026-11-02T10:00:00Z"), null, Instant.parse("2026-12-30T10:00:00Z"))

    private val service = object : ServiceTelevisions {
        override suspend fun televisions() = if (synchronized(retirees) { 4 in retirees }) emptyList() else listOf(salon)

        override suspend fun appairer(saisie: SaisieTelevision): String {
            if (!codeConnu) throw ErreurService.Refus("Code inconnu ou expiré — affichez un nouveau code sur la TV.", 422)
            synchronized(appairees) { appairees += saisie }
            return saisie.nomSaisi
        }

        override suspend fun retirer(id: Int) {
            synchronized(retirees) { retirees += id }
        }
    }

    @Test
    fun uneTVSAppaireAvecSonCode() {
        ecran.setContent { ThemeCoproFirst { FeuilleMesTelevisions(service) {} } }
        ecran.attendreTag(ReperesTelevisions.television(4))
        ecran.toucherTag(ReperesTelevisions.APPAIRER)
        ecran.attendreTag(ReperesTelevisions.FEUILLE_CODE)
        ecran.onNodeWithTag(ReperesTelevisions.FEUILLE_CODE).performTextInput("bcdf-ghj")
        ecran.onNodeWithTag(ReperesTelevisions.FEUILLE_NOM).performTextInput("Chambre")
        ecran.onNodeWithTag(repereEnregistrer(ReperesTelevisions.FEUILLE)).assertIsNotEnabled()
        ecran.onNodeWithTag(ReperesTelevisions.FEUILLE_CODE).performTextInput("k")
        ecran.toucherTag(repereEnregistrer(ReperesTelevisions.FEUILLE))
        ecran.attendreTexte("Code inconnu ou expiré — affichez un nouveau code sur la TV.")

        codeConnu = true
        ecran.toucherTag(repereEnregistrer(ReperesTelevisions.FEUILLE))
        ecran.attendreTexte("« Chambre » est appairée : la TV reçoit son accès dans quelques secondes.")
        assertEquals(listOf("BCDFGHJK" to "Chambre"), synchronized(appairees) { appairees.map { it.lettres to it.nomSaisi } })
    }

    @Test
    fun uneTVSeRetireApresConfirmation() {
        ecran.setContent { ThemeCoproFirst { FeuilleMesTelevisions(service) {} } }
        ecran.toucherTag(ReperesTelevisions.retirer(4))
        ecran.attendreTexte("« Salon » cessera aussitôt d'afficher vos alertes, le Fil et la Communauté. Pour la remettre en service, il faudra l'appairer de nouveau.")
        ecran.toucherTag(ReperesTelevisions.RETIRER_CONFIRMER)
        ecran.attendreTexte("TV retirée")
        ecran.attendreDisparitionTag(ReperesTelevisions.television(4))
        ecran.attendreTag(ReperesTelevisions.VIDE)
        assertEquals(listOf(4), synchronized(retirees) { retirees.toList() })
    }
}
