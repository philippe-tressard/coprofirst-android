// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.validations

import fr.coprofirst.api.modeles.AccueilParLeConseil
import fr.coprofirst.api.modeles.CompteAction
import fr.coprofirst.api.modeles.DemandeLigne
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.api.routes.AccesApi
import fr.coprofirst.api.routes.AdminApi
import fr.coprofirst.app.commun.PhraseAvis
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.arrivee.IssueDuGroupe
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.session.SessionOuverte
import java.time.Instant

/**
 * La FILE DE TRAVAIL du conseil (onglet `validations`, « Comptes & accès ») : les comptes à
 * valider, les demandes de badges et de télécommandes — comme l'iOS (`ServiceComptesCS`,
 * `Commun/Validations`). Les routes sont celles du conseil ET de l'administration
 * (`require_cs_or_admin`) : « À traiter » du Paramétrage (#26) ouvre la même file.
 * Le serveur refuse chaque route à qui n'est ni l'un ni l'autre.
 */
interface ServiceValidations {
    /** GET /admin/comptes-en-attente. */
    suspend fun comptesEnAttente(): List<CompteEnAttente>

    /** GET /acces/demandes : les demandes de badge qui attendent (#812) — elles s'ouvrent pour se traiter pas à pas. */
    suspend fun demandes(): List<DemandeLigne>

    /**
     * POST /admin/comptes/{id}/traiter — `valider` ou `refuser`. Rend l'`annonce` du
     * serveur, avec son ton (« ⚠️ Aucun lot trouvé dans l'import »…) ; aucune sur un refus. `lots` : ceux que le conseil dit
     * être à cette personne (#771) ; `null`, il ne les a pas vus, et rien n'en part.
     */
    suspend fun traiterCompte(id: Int, valider: Boolean, lots: Set<Int>? = null): PhraseAvis?

    /**
     * POST /admin/utilisateurs/{id}/accueil-arrivant : l'accueil d'un résident qui emménage. Rend ce qu'il est advenu du
     * message au groupe ; `null`, rien à en dire.
     */
    suspend fun accueillir(id: Int, accueil: AccueilArrivant): IssueDuGroupe?
}

/** La file par le client GÉNÉRÉ, à travers LA porte de la résidence. */
class ServiceValidationsApi(private val session: SessionOuverte) : ServiceValidations {
    override suspend fun comptesEnAttente() =
        session.appeler { b, c -> AdminApi(b, c).getAdminComptesEnAttente().map { it.lu() } }

    override suspend fun demandes() = session.appeler { b, c -> AccesApi(b, c).getAccesDemandes() }

    override suspend fun traiterCompte(id: Int, valider: Boolean, lots: Set<Int>?) = session.appeler { b, c ->
        val action = CompteAction(if (valider) "valider" else "refuser", importIds = lots?.sorted())
        AdminApi(b, c).postAdminComptesUserIdTraiter(id, action).annonce?.let { PhraseAvis(it.texte, TonAvis.depuis(it.ton.value)) }
    }

    override suspend fun accueillir(id: Int, accueil: AccueilArrivant): IssueDuGroupe? {
        val corps = AccueilParLeConseil(
            batiment = accueil.batiment.trim().ifEmpty { null },
            ancienResident = accueil.ancienResident.trim().ifEmpty { null },
            partagerWhatsapp = accueil.auGroupe,
        )
        return IssueDuGroupe.de(session.appeler { b, c -> AdminApi(b, c).postAdminUtilisateursUserIdAccueilArrivant(id, corps) }.groupe)
    }
}

/** Un compte en attente de validation (`UserRead`, ce que la carte en montre). */
data class CompteEnAttente(
    val id: Int,
    val statut: String,
    /** Le bâtiment tel que le serveur le nomme. */
    val batimentNom: String? = null,
    /** L'aidé, pour un compte d'aidant ou de mandataire : sa présence décide qu'on le nomme. */
    val prenomAide: String? = null,
    val nomAide: String? = null,
    val creeLe: Instant? = null,
    /** `nom_affiche` et `nom_aide_affiche` servis : jamais composés ici. */
    val nomServi: String? = null,
    val nomAideServi: String? = null,
) {
    val nomAffiche: String get() = FormatsDuSite.nomServi(nomServi)

    /** La personne aidée, nommée de même — `null` sans elle. */
    val nomAideAffiche: String?
        get() = if (prenomAide == null && nomAide == null) null else FormatsDuSite.nomServi(nomAideServi)
}

/** Ce que la case « Nouvel Arrivant » envoie (`AccueilParLeConseil`). `auGroupe` : la case du groupe, telle que l'écran la montre. */
data class AccueilArrivant(val batiment: String = "", val ancienResident: String = "", val auGroupe: Boolean = false)

/** Un compte de la file servie — le MÊME branchement pour le service réel et les tests. */
internal fun UserRead.lu() = CompteEnAttente(
    id, statut.value, batimentNom, prenomAide, nomAide, creeLe.toInstant(), nomAffiche, nomAideAffiche,
)
