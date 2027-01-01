// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.arrivee

import fr.coprofirst.app.R
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.validations.AccueilArrivant
import fr.coprofirst.app.commun.validations.EtatValidations
import fr.coprofirst.app.commun.validations.ServiceValidationsApi
import fr.coprofirst.app.commun.validations.file
import fr.coprofirst.app.fonctions.espacecs.ServeurCS
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Le message de bienvenue au groupe (coprofirst#4342, #795), par le vrai client : ce qui part, et ce que l'app en dit. */
class BienvenueAuGroupeTest {
    private val textes = mapOf(
        R.string.espacecs_accueil_envoye to "Accueil.", R.string.arrivee_groupe_programme to "Part.",
        R.string.arrivee_groupe_deja_envoye to "Déjà.", R.string.arrivee_groupe_eteint to "Éteint.",
        R.string.arrivee_groupe_sans_annonce to "Sans annonce.",
    )

    /** Un compte accueilli : l'annonce, son ton, et le corps de l'accueil. */
    private suspend fun accueillir(groupe: String?, auGroupe: Boolean = true): Triple<String?, TonAvis?, String> =
        ServeurCS().use { banc ->
            banc.residence.groupe = groupe
            val service = ServiceValidationsApi(banc.session)
            val etat = EtatValidations(service, service.file())
            val annonce = etat.valider(etat.comptes.first(), AccueilArrivant("Bât. A", "", auGroupe), textes::getValue)
            Triple(annonce?.texte, annonce?.ton, banc.residence.recues.single { "accueil-arrivant" in it }.substringAfter(' ').substringAfter(' '))
        }

    /** Ce qui part est ce que la case montre. */
    @Test
    fun laCasePartTelleQuElleEst() = runTest {
        listOf(true, false).forEach { cochee ->
            val (_, _, corps) = accueillir("programme", cochee)
            assertEquals("""{"batiment":"Bât. A","ancien_resident_inconnu":false,"partager_whatsapp":$cochee}""", corps)
        }
    }

    /** La case cochée n'est pas l'envoi : l'issue servie se dit. Pas servie, pas demandée ou inconnue de l'app, rien n'échoue et rien n'est dit. */
    @Test
    fun lIssueDuGroupeSeDit() = runTest {
        val sansRien = "Compte activé — 1 lot rattaché. Accueil."
        mapOf(
            "programme" to ("$sansRien Part." to TonAvis.Succes),
            "deja_envoye" to ("$sansRien Déjà." to TonAvis.Info),
            "diffusion_eteinte" to ("$sansRien Éteint." to TonAvis.Info),
            "sans_annonce" to ("$sansRien Sans annonce." to TonAvis.Info),
            "non_demande" to (sansRien to TonAvis.Succes),
            "issue_a_venir" to (sansRien to TonAvis.Succes),
            null to (sansRien to TonAvis.Succes),
        ).forEach { (groupe, attendu) ->
            val (annonce, ton) = accueillir(groupe)
            assertEquals("$groupe", attendu, annonce to ton)
        }
        assertEquals(sansRien, accueillir("programme", auGroupe = false).first)
    }
}
