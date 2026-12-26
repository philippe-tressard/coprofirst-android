// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import fr.coprofirst.api.modeles.StatutUtilisateur
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.navigation.DroitsOnglet
import fr.coprofirst.app.navigation.OngletDuSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.navigation.ouverts

/**
 * Ce que l'utilisateur EST dans la résidence, pour choisir ce que l'écran affiche et ce
 * qu'il offre — les questions de `roles.ts` (`estLocataire`…) et de `auth.ts` (`isCS`),
 * comme l'iOS (`DroitsAcces`). ⚠️ Elles disent ce qu'on AFFICHE, jamais ce qu'on
 * autorise : le serveur tranche, et un refus s'affiche avec sa phrase.
 */
data class DroitsMonLot(val statut: String?, val onglet: DroitsOnglet) {
    val locataire: Boolean get() = onglet.locataire

    /** Copropriétaire qui LOUE son lot. */
    val bailleur: Boolean get() = statut == StatutUtilisateur.COPROPRIÉTAIRE_BAILLEUR.value

    /** Copropriétaire qui HABITE son lot. */
    val resident: Boolean get() = statut == StatutUtilisateur.COPROPRIÉTAIRE_RÉSIDENT.value
    val coproprietaire: Boolean get() = bailleur || resident

    /** `isCS` : conseil syndical ou administration. */
    val conseil: Boolean get() = onglet.cs

    /**
     * Ce compte lit-il des baux (`lireBaux` de `mon-lot`) ? Les siens, s'il est copropriétaire — le conseil
     * compris, qui tient ceux de la résidence en Espace CS › Baux (coprofirst#3918, #656).
     */
    val lisSesBaux: Boolean get() = coproprietaire

    /**
     * Dire « Chez le locataire » sur un badge remis (`montrerRemise` de `MesAcces.svelte`, coprofirst#3849) :
     * oui au copropriétaire et au conseil, non au locataire lui-même, chez qui tous ses badges le sont.
     */
    val montrerRemise: Boolean get() = !locataire

    /**
     * L'onglet « Gestion locative » (`peutGererLocation`) : le bailleur, et l'ancien bailleur qui relit ses baux
     * terminés — ses lots seuls, conseil compris (coprofirst#3918, #656).
     */
    fun voitLocation(bauxTermines: Int): Boolean = bailleur || (resident && bauxTermines > 0)

    /** « Nouvel accès » : POST /acces/commandes exige un lot rattaché au compte — offert à qui en a un. */
    fun peutDemander(lots: List<LotDuCompte>): Boolean = lots.isNotEmpty()

    /**
     * Les onglets que ce compte ouvre (`OngletsDuSite.ouverts`), et « Gestion locative »
     * masquée à qui ne la gère pas : ce masquage dépend des DONNÉES (des baux), seul
     * l'écran le sait. « Ma fiche » est à tous (#696).
     */
    fun onglets(bauxTermines: Int): List<OngletDuSite> = OngletsDuSite.ouverts(PAGE, onglet).filter {
        it.id != ONGLET_LOCATION || voitLocation(bauxTermines)
    }

    companion object {
        /** Ce que le compte relu par la résidence EST (`ContexteDeMenu.relireDroits`, #538). */
        fun depuis(moi: UserRead) = DroitsMonLot(moi.statut.value, DroitsOnglet.depuis(moi))

        const val PAGE = "mon-lot"
        const val ONGLET_LOTS = "lots"
        const val ONGLET_BADGES = "badges"
        const val ONGLET_TELECOMMANDES = "telecommandes"
        const val ONGLET_LOCATION = "location"
        const val ONGLET_FICHE = "fiche"
    }
}

/** Le regroupement des baux par locataire, comme le site : une personne, un groupe (`Bail.cleLocataire`). */
object GroupesDeBaux {
    data class Groupe(val cle: String, val baux: List<Bail>)

    fun parLocataire(baux: List<Bail>): List<Groupe> =
        baux.groupBy { it.cleLocataire }.map { (cle, liste) -> Groupe(cle, liste) }

    /**
     * Le bail de qui EST sur ce lot (`bailEnPlace`, `front/src/lib/bail.ts`, #734) : un lot en a deux quand l'arrivant est
     * enregistré avant le départ de l'ancien — celui dont la sortie est enregistrée est là, l'autre attend.
     */
    fun enPlace(enCours: List<Bail>, lot: Int): Bail? =
        enCours.filter { it.lotId == lot }.let { duLot -> duLot.firstOrNull { it.sortieEnregistree != null } ?: duLot.firstOrNull() }
}

/** Un locataire, ses baux en cours et les objets qui lui sont confiés (« Vue par locataire »). */
data class GroupeAcces(
    val id: String,
    val nom: String,
    val email: String?,
    val bauxIds: List<Int>,
    val objets: List<AccesDetenu>,
) {
    companion object {
        /**
         * Le groupement du site : courriel normalisé, sinon « prénom|nom » ; les objets
         * d'un groupe sont ceux que l'un de ses baux rendrait (`seRend` : l'ensemble que la route reprend).
         */
        fun grouper(baux: List<Bail>, objets: List<AccesDetenu>): List<GroupeAcces> =
            baux.groupBy { bail ->
                bail.locataireEmail?.trim()?.lowercase().orEmpty()
                    .ifEmpty { "${bail.locatairePrenom.orEmpty()}|${bail.locataireNom.orEmpty()}" }
            }.map { (cle, liste) ->
                val ids = liste.map { it.id }
                GroupeAcces(
                    id = cle,
                    nom = liste.first().nomLocataire,
                    email = liste.first().locataireEmail,
                    bauxIds = ids,
                    objets = objets.filter { objet -> liste.any(objet::seRend) },
                )
            }
    }
}
