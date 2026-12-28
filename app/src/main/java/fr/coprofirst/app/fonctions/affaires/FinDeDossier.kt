// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.api.modeles.StatutTicket
import fr.coprofirst.app.commun.formats.FormatsDuSite
import java.time.Instant
import java.time.LocalDate

/**
 * La date de fin d'un dossier que la Suite clôt depuis « À confirmer » (`DateDeFin.svelte` et `champDateFin` du site,
 * coprofirst#4298, #779) : les travaux ont pu finir avant qu'on le sache. Hors de cette sortie, un dossier se clôt à l'instant.
 *
 * `proposee` : le jour que le serveur retient de lui-même, celui de la mise à confirmer ; `clotures` : les états servis qui closent.
 */
data class FinDeDossier(val ouverture: LocalDate, val proposee: LocalDate, val clotures: Set<String>, val choisie: LocalDate = proposee) {
    /** Ce qui part : rien quand c'est le jour que le serveur retient déjà. */
    val envoyee: LocalDate? get() = choisie.takeIf { it != proposee }

    companion object {
        /** Le dernier jour possible : aujourd'hui, à Paris. */
        fun dernierJour(): LocalDate = LocalDate.now(FormatsDuSite.PARIS)

        /** Pour un dossier « À confirmer » seulement ; né ainsi, il l'est depuis son ouverture. */
        fun de(affaire: DetailAffaire): FinDeDossier? = if (affaire.statut != StatutTicket.A_CONFIRMER.value) null else FinDeDossier(
            ouverture = jour(affaire.creeLe), proposee = jour(affaire.aConfirmerLe ?: affaire.creeLe),
            clotures = affaire.referentiels.statuts.filter { it.clos }.mapTo(HashSet()) { it.code },
        )

        private fun jour(instant: Instant): LocalDate = instant.atZone(FormatsDuSite.PARIS).toLocalDate()
    }
}

/** La date de fin se choisit-elle ? Seulement si la Suite clôt. */
val SaisieSuite.finMontree: FinDeDossier? get() = fin?.takeIf { changeEtat && statut in it.clotures }
