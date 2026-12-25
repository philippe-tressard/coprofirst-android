// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Ce que « Mes lots & accès » charge une fois et que ses onglets partagent, comme l'iOS
 * (`EtatAcces`) : les droits relus, les lots du compte, les baux du locataire, les baux gérés.
 */
data class DonneesMonLot(
    val droits: DroitsMonLot,
    val lots: List<LotDuCompte> = emptyList(),
    /** Non nulle = on n'a PAS pu regarder les lots — distinct de « aucun lot » (#816 du site). */
    val erreurLots: ErreurService? = null,
    /** Tous les baux du locataire (#676) ; aucun à qui ne l'est pas. */
    val locations: LocationsLues = LocationsLues.Lues(emptyList()),
    /** Les baux du copropriétaire, ceux de SES lots ; le conseil lit ceux de la résidence en Espace CS (#656). */
    val baux: List<Bail> = emptyList(),
    /** Non nulle = on n'a PAS pu lire ces baux : aucun lot n'est alors dit vacant, ni occupé (#712). */
    val erreurBaux: ErreurService? = null,
    /** Les badges sous chacun de ses baux en cours (coprofirst#3955, #667) ; sans bail en cours, rien à lire. */
    val badges: BadgesDesBaux = BadgesDesBaux.Lus(emptyMap()),
    /** Les lots à rendre, ou qui loue sans bail (#716) ; `null` : l'installation ne le sert pas, ou ce compte n'en a pas. */
    val retours: RetoursLus? = null,
) {
    val bauxActifs: List<Bail> get() = baux.filter { it.enCours }
    val bauxTermines: List<Bail> get() = baux.filter { it.termine }
    val onglets: List<OngletDuSite> get() = droits.onglets(bauxTermines.size)

    companion object {
        /**
         * Le profil d'abord (ce que le compte EST), puis les lots ; les baux ne
         * bloquent pas l'écran (le site les signale à part), et l'échec des lots ne ferme
         * que les onglets qui les montrent : les accès se lisent à part.
         */
        suspend fun lire(service: ServiceMonLot, droitsConnus: DroitsOnglet, relire: suspend () -> UserRead?): DonneesMonLot = coroutineScope {
            // Le compte se relit à chaque chargement, par la résidence (`relireDroits`, #538) : sa barre suit
            // aussi, comme `rafraichirProfil` de l'iOS ; illisible, il garde les droits connus.
            val droits = relire()?.let(DroitsMonLot::depuis) ?: DroitsMonLot(null, droitsConnus)
            val lus = async { essai { service.mesLots() } }
            val retours = async { service.retours.lire(droits) }
            val locations = if (droits.locataire) service.mesLocations() else LocationsLues.Lues(emptyList())
            val bauxLus = if (droits.lisSesBaux) essai { service.mesBaux() } else Lecture<Bail>(emptyList())
            val baux = bauxLus.liste
            val badges = if (baux.any { it.enCours }) service.badgesDuBailleur.badgesDesBaux() else BadgesDesBaux.Lus(emptyMap())
            val lots = lus.await()
            DonneesMonLot(droits, lots.liste, lots.erreur, locations, baux, bauxLus.erreur, badges, retours.await())
        }

        /** Une liste lue sans bloquer l'écran : son échec reste avec elle, « pas pu lire » n'est jamais « aucun ». */
        private class Lecture<T>(val liste: List<T>, val erreur: ErreurService? = null)

        private suspend fun <T> essai(lire: suspend () -> List<T>): Lecture<T> = try {
            Lecture(lire())
        } catch (erreur: ErreurService) {
            Lecture(emptyList(), erreur)
        }
    }
}

/**
 * Ce que les onglets d'accès lisent : les deux familles (la vue par locataire les
 * réunit), et, au locataire, ce que son bailleur lui a confié.
 */
data class DonneesAcces(
    val vigiks: List<AccesDetenu>,
    val telecommandes: List<AccesDetenu>,
    val recus: List<AccesDetenu>,
) {
    fun detenus(type: TypeAcces): List<AccesDetenu> = if (type == TypeAcces.Vigik) vigiks else telecommandes

    /**
     * Comme le site : le statut passe à « perdu » sans relire la liste. La fiche de la personne
     * extérieure part avec lui : le serveur l'efface d'un badge perdu (coprofirst#3777, #632).
     */
    fun marquerPerdu(acces: AccesDetenu): DonneesAcces {
        fun marque(liste: List<AccesDetenu>) =
            liste.map { if (it.id == acces.id) it.copy(statut = STATUT_PERDU, personneExterieure = null) else it }
        return copy(vigiks = marque(vigiks), telecommandes = marque(telecommandes))
    }

    companion object {
        const val STATUT_ACTIF = "actif"
        const val STATUT_PERDU = "perdu"

        suspend fun lire(service: ServiceMonLot, droits: DroitsMonLot): DonneesAcces = coroutineScope {
            val vigiks = async { service.mesAcces(TypeAcces.Vigik) }
            val telecommandes = async { service.mesAcces(TypeAcces.Telecommande) }
            val recus = if (droits.locataire) {
                try {
                    service.accesRecus()
                } catch (_: ErreurService) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            DonneesAcces(vigiks.await(), telecommandes.await(), recus)
        }
    }
}
