// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.modeles.FicheLot
import fr.coprofirst.api.modeles.FichePersonne
import fr.coprofirst.api.modeles.FicheSansCompte
import fr.coprofirst.api.modeles.ResultatRecherche
import fr.coprofirst.api.modeles.TypeLien
import fr.coprofirst.api.routes.FichesConseilApi
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.navigation.OngletsDuSite
import fr.coprofirst.app.session.SessionOuverte
import fr.coprofirst.app.session.VersionContrat
import java.io.Serializable

/** Ce qu'une fiche décrit, et son code dans l'adresse du site (`?personne=12`, `?lot=34`, `?sans-compte=fichier-34`, `#lib/fiches`). */
enum class TypeFiche(val code: String) {
    Personne("personne"),
    Lot("lot"),

    /** Le copropriétaire que seul le fichier des lots nomme, le locataire que seul un bail décrit (coprofirst#3972, #674). */
    SansCompte("sans-compte"),
}

/**
 * Une fiche à ouvrir : le numéro d'un compte ou d'un lot, ou la référence SERVIE d'une personne sans compte (`bail-12`,
 * `fichier-34`), qui ne dit jamais son nom. Gardée avec l'écran (`rememberSaveable`) : elle se sérialise.
 */
data class FicheVisee(val type: TypeFiche, val id: String) : Serializable {
    constructor(type: TypeFiche, id: Int) : this(type, id.toString())

    /** Comme l'iOS (`identifiant`) : `personne.12`, `lot.34`. */
    val cle: String get() = "${type.code}.$id"

    /** La même fiche sur le site de la résidence (`lienDeFiche`) : l'onglet, à sa route générée, et son paramètre. */
    fun auSite(adresse: String): String? = ongletAuSite(adresse, "?${type.code}=$id")

    companion object {
        /** La fiche que désigne sa `cle` : celle qu'un autre onglet demande (`ContexteOnglet.cible`). */
        fun deCle(cle: String): FicheVisee? =
            TypeFiche.entries.firstOrNull { cle.startsWith("${it.code}.") }?.let { FicheVisee(it, cle.substringAfter('.')) }

        /** L'onglet « Fiches » du site, sous l'adresse de la résidence. */
        fun ongletAuSite(adresse: String, suite: String = ""): String? =
            OngletsDuSite.routes["espace-cs"]?.get("fiches")?.let { OngletsSurLeSite.lien(it + suite, adresse) }
    }
}

/**
 * Les filtres de la recherche, qui se CUMULENT (`Criteres` du serveur) ; `null` : le filtre ne joue pas. Le
 * bâtiment, l'étage et la nature sont les valeurs SERVIES avec le résultat (`filtres`), jamais devinées.
 */
data class CriteresFiches(
    /** Des lots, ou des personnes. */
    val lots: Boolean = false,
    val batiment: String? = null,
    val etage: String? = null,
    val nature: String? = null,
    val lien: TypeLien? = null,
    val bail: Boolean? = null,
    val badge: Boolean? = null,
    val aVerifier: Boolean = false,
) : Serializable {
    /** « Tout effacer » : ce qu'on cherche reste, les filtres tombent. */
    fun effaces() = CriteresFiches(lots = lots)

    val filtre: Boolean get() = this != effaces()
}

/** Une fiche lue. */
sealed interface FicheLue {
    /** Les lots qu'elle situe sur le plan (#660). */
    val lots: Set<Int>

    data class Personne(val donnees: FichePersonne) : FicheLue {
        override val lots get() = donnees.lots.orEmpty().map { it.id }.toSet()
    }

    data class Lot(val donnees: FicheLot) : FicheLue {
        override val lots get() = setOf(donnees.lot.id)
    }

    data class SansCompte(val donnees: FicheSansCompte) : FicheLue {
        override val lots get() = donnees.lots.orEmpty().map { it.id }.toSet()
    }
}

/**
 * Ce que l'onglet « Fiches » de l'Espace CS lit (coprofirst#3780, #661), en LECTURE : aucune donnée ne se corrige
 * ici, chacune a son écran. Le serveur refuse ces routes à qui n'est ni du conseil ni administrateur.
 */
interface ServiceFiches {
    /** Cette installation sert-elle les fiches telles que l'app les lit (`VersionContrat.FICHES`) ? */
    val servies: Boolean

    /** GET /admin/fiches/recherche : les lignes retenues, et les choix des trois premiers filtres. */
    suspend fun chercher(criteres: CriteresFiches): ResultatRecherche

    /** GET /admin/fiches/personnes/{id}, /admin/fiches/lots/{id} ou /admin/fiches/sans-compte/{reference}. */
    suspend fun lire(fiche: FicheVisee): FicheLue
}

/** L'onglet « Fiches » par le client généré, à travers LA porte de la résidence. */
class ServiceFichesApi(private val session: SessionOuverte) : ServiceFiches {
    override val servies: Boolean get() = session.installation.sert(VersionContrat.FICHES)

    override suspend fun chercher(criteres: CriteresFiches): ResultatRecherche = session.appeler { b, c ->
        FichesConseilApi(b, c).getAdminFichesRecherche(
            objet = if (criteres.lots) {
                FichesConseilApi.ObjetGetAdminFichesRecherche.LOTS
            } else {
                FichesConseilApi.ObjetGetAdminFichesRecherche.PERSONNES
            },
            batiment = criteres.batiment?.toIntOrNull(),
            etage = criteres.etage?.toIntOrNull(),
            nature = criteres.nature,
            lien = criteres.lien,
            bail = criteres.bail,
            badge = criteres.badge,
            aVerifier = criteres.aVerifier,
        )
    }

    override suspend fun lire(fiche: FicheVisee): FicheLue = session.appeler { b, c ->
        val api = FichesConseilApi(b, c)
        when (fiche.type) {
            TypeFiche.Personne -> FicheLue.Personne(api.getAdminFichesPersonnesCompteId(fiche.id.toInt()))
            TypeFiche.Lot -> FicheLue.Lot(api.getAdminFichesLotsLotId(fiche.id.toInt()))
            TypeFiche.SansCompte -> FicheLue.SansCompte(api.getAdminFichesSansCompteReference(fiche.id))
        }
    }
}
