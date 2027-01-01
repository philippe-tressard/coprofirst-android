// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.ChaineGardee
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.fonctions.profil.AccesSimules
import fr.coprofirst.app.navigation.BarreDuHaut
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.PagesParDefaut
import fr.coprofirst.app.session.SessionOuverte

/** L'Espace CS ouvert par un membre du conseil, sur la session du serveur simulé : le banc de ses tests d'interface. */
internal fun contexteEspaceCS(session: SessionOuverte, vararg roles: String = arrayOf("conseil_syndical")) = ContexteDeMenu(
    page = PagesParDefaut.toutes.first { it.id == "espace-cs" },
    session = session,
    droits = DroitsOnglet.depuis(roles.toList(), null, "copropriétaire_résident", estModerateur = true, accesMenu = AccesSimules.CONSEIL),
    sortie = object : GestesDeSortie {
        override fun deconnecter() = Unit
        override fun oublierTout() = Unit
    },
    apparence = Apparence(object : ChaineGardee {
        override fun lire(): String? = null
        override fun ecrire(valeur: String) = Unit
    }),
    barre = BarreDuHaut(),
)
