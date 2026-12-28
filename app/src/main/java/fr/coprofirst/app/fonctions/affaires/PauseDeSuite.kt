// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.affaires

import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.VersionContrat
import java.time.LocalDate

/**
 * La coche « En stand-by » d'une Suite (`stand-by.ts` et `EvolForm` du site, coprofirst#4298, #778) : une pause, pas un
 * état — le dossier reste chez la même personne, les relances se taisent jusqu'au jour de reprise.
 *
 * `actuelle` : le jour servi avec le dossier, `null` hors d'une pause.
 */
data class PauseDeSuite(val actuelle: LocalDate?, val cochee: Boolean = actuelle != null, val reprise: LocalDate? = actuelle) {
    companion object {
        /** Offerte au conseil syndical, hors d'une actualité, par une installation qui la connaît. */
        fun offerte(affaire: DetailAffaire, conseil: Boolean, installation: Installation): PauseDeSuite? =
            PauseDeSuite(affaire.standBy).takeIf { conseil && !affaire.estActualite && installation.sert(VersionContrat.STAND_BY) }

        /** Le premier jour de reprise possible : demain, à Paris — le serveur refuse le jour même. */
        fun premierJour(): LocalDate = LocalDate.now(FormatsDuSite.PARIS).plusDays(1)
    }
}

/** Ce qu'une Suite dit de la pause : posée jusqu'à `reprise`, ou levée. */
data class PauseEnvoyee(val active: Boolean, val reprise: LocalDate? = null)

/** Choisir un autre état décoche — il lève la pause au serveur ; revenir à l'état courant rend la coche d'origine. */
fun SaisieSuite.choisir(etat: String): SaisieSuite =
    if (etat == statut) this else copy(statut = etat, pause = pause?.copy(cochee = etat == statutActuel && pause.actuelle != null))

/** La coche se montre-t-elle ? Pas sous un état qui clôt : un dossier clos ne se met pas en pause. */
fun SaisieSuite.pauseMontree(servis: ReferentielsAffaires): PauseDeSuite? =
    pause?.takeIf { servis.statuts.none { it.code == statut && it.clos } }

/**
 * Ce qui part : rien si la coche n'a pas bougé. Gardée avec un nouvel état, elle se repose — il vient de la lever ;
 * décochée avec lui, il n'y a plus rien à lever.
 */
val SaisieSuite.pauseEnvoyee: PauseEnvoyee?
    get() = pause?.let {
        when {
            it.cochee && (changeEtat || it.actuelle == null || it.reprise != it.actuelle) -> PauseEnvoyee(true, it.reprise)
            !it.cochee && it.actuelle != null && !changeEtat -> PauseEnvoyee(false)
            else -> null
        }
    }
