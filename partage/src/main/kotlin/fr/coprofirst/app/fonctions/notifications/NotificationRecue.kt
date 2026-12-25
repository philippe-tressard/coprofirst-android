// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.notifications

import fr.coprofirst.api.modeles.EtiquetteFil
import fr.coprofirst.api.modeles.NotificationRead
import java.time.Instant

/** Une pastille d'une alerte, telle que servie : son texte, dans la langue de la requête, et sa classe `badge-*`. */
data class PastilleServie(val texte: String, val teinte: String) {
    companion object {
        /** Une teinte plus récente que l'app garde son texte ; l'affichage la rend en gris. */
        fun depuis(e: EtiquetteFil) = PastilleServie(e.texte, e.teinte.value)
    }
}

/** Une alerte reçue, telle que GET /notifications la sert (`NotificationRead`). */
data class NotificationRecue(
    val id: Int,
    val type: String,
    val titre: String,
    /** Du HTML de l'éditeur du site : il passe par `TexteRiche`. */
    val corps: String,
    val lue: Boolean,
    val urgente: Boolean,
    val creeLe: Instant,
    /**
     * Le chemin de l'entité sur le site (« /tickets/12 »), ou rien. Le téléphone ouvre l'écran
     * correspondant (`LienDuSite.deLAlerte`, #701) ; la montre l'ouvre sur le téléphone
     * (« Continuer sur le téléphone », #207) ; elle ne le suit jamais elle-même.
     */
    val lien: String? = null,
    /**
     * Les pastilles du dossier dont elle parle, celles du Fil (contrat 4.17.0, coprofirst#4053) ; vide
     * pour une alerte sans dossier, et sur une installation plus ancienne.
     */
    val pastilles: List<PastilleServie> = emptyList(),
) {
    companion object {
        fun depuis(n: NotificationRead) = NotificationRecue(
            n.id, n.type, n.titre, n.corps, n.lue, n.urgente, n.creeLe.toInstant(), n.lien, n.etiquettes.orEmpty().map(PastilleServie::depuis),
        )
    }
}
