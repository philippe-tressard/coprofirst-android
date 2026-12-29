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
import fr.coprofirst.app.fonctions.espacecs.ServiceBauxCSApi
import fr.coprofirst.app.session.VersionContrat
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Le message de bienvenue au groupe (coprofirst#4342, #795), par le vrai client : ce qui part, et ce que l'app en dit. */
class BienvenueAuGroupeTest {
    private val porte = VersionContrat.BIENVENUE_AU_GROUPE
    private val ouverte = porte.toString()
    private val textes = mapOf(
        R.string.espacecs_accueil_envoye to "Accueil.", R.string.arrivee_groupe_programme to "Part.",
        R.string.arrivee_groupe_deja_envoye to "Déjà.", R.string.arrivee_groupe_eteint to "Éteint.",
        R.string.arrivee_groupe_sans_annonce to "Sans annonce.",
    )

    /** Un compte accueilli : l'annonce, son ton, et le corps de l'accueil. */
    private suspend fun accueillir(contrat: String?, groupe: String?, auGroupe: Boolean = true): Triple<String?, TonAvis?, String> =
        ServeurCS(contrat).use { banc ->
            banc.residence.groupe = groupe
            val service = ServiceValidationsApi(banc.session)
            val etat = EtatValidations(service, service.file())
            val annonce = etat.valider(etat.comptes.first(), AccueilArrivant("Bât. A", "", auGroupe), textes::getValue)
            Triple(annonce?.texte, annonce?.ton, banc.residence.recues.single { "accueil-arrivant" in it }.substringAfter(' ').substringAfter(' '))
        }

    /** Sous la porte, rien ne change : ni la case, ni le corps, ni l'annonce. */
    @Test
    fun uneInstallationPlusAncienneAccueilleCommeAvant() = runTest {
        listOf(null, VersionContrat(porte.majeure, porte.mineure - 1, 99).toString()).forEach { contrat ->
            ServeurCS(contrat).use {
                assertFalse("$contrat", ServiceValidationsApi(it.session).groupeOffert)
                assertFalse("$contrat", ServiceBauxCSApi(it.session).groupeDAvance)
            }
            val (annonce, ton, corps) = accueillir(contrat, groupe = null)
            assertEquals("Compte activé — 1 lot rattaché. Accueil." to TonAvis.Succes, annonce to ton)
            assertEquals("""{"batiment":"Bât. A","ancien_resident_inconnu":false}""", corps)
        }
    }

    /** Ce qui part est ce que la case montre. */
    @Test
    fun laCasePartTelleQuElleEst() = runTest {
        ServeurCS(ouverte).use {
            assertEquals(true to true, ServiceValidationsApi(it.session).groupeOffert to ServiceBauxCSApi(it.session).groupeDAvance)
        }
        listOf(true, false).forEach { cochee ->
            val (_, _, corps) = accueillir(ouverte, "programme", cochee)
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
            val (annonce, ton) = accueillir(ouverte, groupe)
            assertEquals("$groupe", attendu, annonce to ton)
        }
        assertEquals(sansRien, accueillir(ouverte, "programme", auGroupe = false).first)
    }
}
