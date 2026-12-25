// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.app.fonctions.espacecs.FixturesFiches

/**
 * GET /ma-fiche (contrat 4.14.0, coprofirst#4026, #696) par un serveur qui en servirait TROP : la fiche que le conseil lit de
 * la même personne — courriel du locataire, identifiants, commentaire du badge, « À vérifier » —, et les deux champs propres à
 * « Ma fiche ». Rien de ce que la route ne promet pas ne doit atteindre l'écran. Un copropriétaire du premier lot porte le MÊME
 * nom que la personne : des autres il n'y a que le nom, qui n'est donc la clé de rien.
 */
object FixturesMaFiche {
    const val NOTE = "Reprogrammé : il ouvre aussi le local vélos."

    /** Ce que la fiche du conseil porte, et que la sienne ne montre jamais. */
    val AU_CONSEIL = listOf("celeste@exemple.test", "Remis à la livraison.", "Le logement habité ne correspond à aucun lot.")

    val FICHE: String = FixturesFiches.PERSONNE
        .avant("\"commentaire\":", "\"note_occupant\": \"$NOTE\", ")
        .avant("\"batiment_nom\": \"Bâtiment A\"", "\"batiment_situation\": \"Bât. A, escalier 2\", ")
        .avant("{\"nom\": \"Claude FICTIF\", \"id\": 33, \"source\": \"compte\"}", "{\"nom\": \"Sacha EXEMPLE\"}, ")

    /** Pose `ajout` devant le premier `motif` ; un motif disparu de la fixture du conseil se voit, au lieu de ne rien poser. */
    private fun String.avant(motif: String, ajout: String): String {
        require(motif in this) { "la fiche du conseil ne porte plus « $motif »" }
        return replaceFirst(motif, ajout + motif)
    }
}
