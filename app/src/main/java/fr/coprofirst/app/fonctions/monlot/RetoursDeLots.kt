// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.MotifRetour
import fr.coprofirst.api.modeles.RetourLot
import fr.coprofirst.api.modeles.RetraitLot
import fr.coprofirst.api.routes.BailleurApi
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat

/** Un lot que ce compte loue (`LotARendre`) : le serveur dit s'il le rend, et sinon pourquoi. Aucune règle n'est refaite ici. */
data class LotLoue(val lotId: Int, val peutRendre: Boolean, val refus: String?)

/** Un compte rattaché à un lot du bailleur sans bail (`LocataireSansBail`) : ce lot n'est pas vacant. */
data class LocataireRattache(val lotId: Int, val locataireId: Int, val nom: String)

/**
 * Les locations telles que l'installation les sert depuis le contrat 4.18.0 (coprofirst#4055, #716) : au locataire, ce
 * qu'il peut rendre ; au bailleur, qui loue sans bail. `erreur` : la lecture a échoué, l'écran n'en conclut rien.
 */
data class RetoursLus(
    val loues: List<LotLoue> = emptyList(),
    val rattaches: List<LocataireRattache> = emptyList(),
    val erreur: ErreurService? = null,
) {
    fun peutRendre(lot: Int): Boolean = loues.any { it.lotId == lot && it.peutRendre }

    /** Pourquoi ce lot ne se rend pas ; tu du seul lot loué, comme le site : la question ne s'y pose pas. */
    fun refusDe(lot: Int): String? = if (loues.size > 1) loues.firstOrNull { it.lotId == lot }?.refus else null
}

/** Rendre un lot, retirer un locataire sans bail (coprofirst#4055, #716), par le client généré. */
class ServiceRetours(private val session: SessionOuverte) {
    /** `null` : une installation plus ancienne ne les sert pas, et l'écran reste celui d'avant ; ou ce compte ne loue rien. */
    suspend fun lire(droits: DroitsMonLot): RetoursLus? {
        if (!session.installation.sert(VersionContrat.LOTS_RENDUS)) return null
        return try {
            when {
                droits.locataire -> RetoursLus(
                    loues = session.appeler { b, c -> BailleurApi(b, c).getBailleurMesLotsARendre() }.map { LotLoue(it.lotId, it.peutRendre, it.refus) },
                )
                droits.bailleur -> RetoursLus(
                    rattaches = session.appeler { b, c -> BailleurApi(b, c).getBailleurLocatairesSansBail() }
                        .map { LocataireRattache(it.lotId, it.locataireId, it.locataireNomAffiche) },
                )
                else -> null
            }
        } catch (erreur: ErreurService) {
            RetoursLus(erreur = erreur)
        }
    }

    /** POST /bailleur/mes-lots-loues/{lot_id}/rendre : le lot et ses badges reviennent au bailleur, averti. */
    suspend fun rendre(lot: Int, motif: MotifRetour, commentaire: String) {
        session.appeler { b, c -> BailleurApi(b, c).postBailleurMesLotsLouesLotIdRendre(lot, RetourLot(motif, commentaire.nulSiVide())) }
    }

    /** POST /bailleur/lots/{lot_id}/locataires/{locataire_id}/retirer : ce locataire n'a plus ce lot. */
    suspend fun retirer(rattache: LocataireRattache, commentaire: String) {
        session.appeler { b, c ->
            BailleurApi(b, c).postBailleurLotsLotIdLocatairesLocataireIdRetirer(
                lotId = rattache.lotId, locataireId = rattache.locataireId, retraitLot = RetraitLot(commentaire.nulSiVide()),
            )
        }
    }
}
