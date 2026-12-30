// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.admin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.onglets.CadreAOnglets
import fr.coprofirst.app.commun.onglets.CheminVersUnOnglet
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.commun.onglets.PageAOnglets
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.session.VersionContrat
import fr.coprofirst.app.navigation.OngletsDuSite

/**
 * Le Paramétrage (page `admin` du site, #26), EN PARTIE, comme l'iOS (`AdminView`) : les
 * onglets que l'app porte, puis « Sur le site » pour les autres, chacun avec son lien
 * (`renvoieAuSite`). Le cadre est celui des pages à onglets (`CadreAOnglets`).
 *
 * Réservé à l'administrateur et à l'opérateur de la plateforme (`PagesOuvertes`) ;
 * l'opérateur qui n'est pas administrateur n'y ouvre que l'Exploitation
 * (`OngletsDuSite.ouverts`), donc ici la seule Maintenance. Le serveur refuse chaque
 * route à qui n'a pas le rôle.

 */
@Composable
fun EcranAdmin(contexte: ContexteDeMenu) {
    val page = remember(contexte.session) { OngletsAdmin.page(ServiceAdminApi(contexte.session)) }
    CadreAOnglets(contexte, page)
}

/**
 * La table des onglets que l'app porte : l'identifiant d'un onglet du site
 * (`pages-roles.ts`) → son écran. Un onglet absent d'ici paraît dans « Sur le site ».
 *
 * ⚠️ UNE LIGNE PAR ONGLET, séparée des autres par une ligne vide. L'ordre et
 * l'ouverture se décident au site (`OngletsDuSite.ouverts`, généré).
 */
object OngletsAdmin {
    const val PAGE = "admin"

    /**
     * Les baux de la résidence, depuis « Audit lots » comme sur le site : le seul chemin de l'administrateur qui n'est
     * pas au conseil, sans Espace CS à son menu (#697, coprofirst#4032).
     */
    private val CHEMINS = mapOf("audit_lots" to CheminVersUnOnglet(R.string.admin_baux_de_la_residence, Destination.Page("espace-cs", "baux")))

    fun page(service: ServiceAdmin) = PageAOnglets(
        PAGE,
        mapOf(
            "a_traiter" to { contexte -> OngletATraiter(contexte, service) },

            "utilisateurs" to { contexte -> OngletUtilisateurs(contexte, service) },

            "telemetry" to { contexte -> OngletTelemetrie(contexte, service) },

            "maintenance" to { contexte -> OngletMaintenance(contexte, service) },
        ),
        reserve = R.string.admin_reserve,
        renvoieAuSite = true,
        enListe = setOf("utilisateurs"),
        chemins = CHEMINS,
        // Sur un site plus ancien, l'adresse de ce réglage ouvrirait un autre onglet.
        depuis = mapOf("badges" to VersionContrat.DEMANDES_DE_BADGE),
    )
}

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS. */
object ReperesAdmin {
    fun surLeSite(onglet: String) = "admin.$onglet.sur-le-site"
    fun tache(code: String) = "admin.tache.$code"
    const val ANOMALIES = "admin.maintenance.anomalies"
    const val EXPORT = "admin.maintenance.export"
    fun vue(portee: PorteeTelemetrie) = "admin.telemetrie.vue.${portee.code}"
    const val FILTRE = "admin.telemetrie.filtre"
    const val INDICATEURS = "admin.telemetrie.indicateurs"
    const val GRAPHE = "admin.telemetrie.graphe"
    fun acces(canal: String) = "admin.telemetrie.acces.$canal"
    const val RECHERCHE = "admin.utilisateurs.recherche"
    const val TYPE = "admin.utilisateurs.type"
    fun filtre(filtre: FiltreCompte) = "admin.utilisateurs.compte." + when (filtre) {
        FiltreCompte.Tous -> "tous"
        FiltreCompte.Actifs -> "actifs"
        FiltreCompte.EnAttente -> "enAttente"
    }
    fun utilisateur(id: Int) = "admin.utilisateur.$id"
    const val FICHE_FERMER = "admin.fiche.fermer"
    const val FICHE_COMMUNAUTE = "admin.fiche.communaute"
    const val FICHE_RAPPROCHEMENT = "admin.fiche.rapprochement"
    const val FICHE_SUPPRIMER = "admin.fiche.supprimer"
    const val FICHE_CONFIRMER = "admin.fiche.confirmer"
    const val FICHE_CONFIRMER_NOM = "admin.fiche.confirmerNom"
    const val FICHE_MOT_DE_PASSE = "admin.fiche.motDePasse"
    const val FICHE_RECEVOIR_LE_LIEN = "admin.fiche.recevoirLeLien"
    const val FICHE_EXPLOITANT = "admin.fiche.operateur-exploitant"
    fun role(role: String) = "admin.fiche.role.$role"

    /** Un rôle au geste servi inconnu de l'app (#446), comme l'iOS. */
    fun roleInconnu(role: String) = "admin.fiche.role.$role.inconnu"
    fun demande(id: Int) = "admin.demande.$id"
    const val DEMANDE_MOTIF = "admin.demande.motif"
    const val DEMANDE_REJETER = "admin.demande.rejeter"
}

/** Ce qu'un onglet du Paramétrage laisse au site (`RenvoiAuSite` commun) : la phrase, et l'onglet du site qui le porte. */
@Composable
fun RenvoiAuSite(texte: String, onglet: String, adresse: String) = RenvoiAuSite(
    texte,
    lien = OngletsDuSite.routes[OngletsAdmin.PAGE]?.get(onglet)?.let { OngletsSurLeSite.lien(it, adresse) },
    repere = ReperesAdmin.surLeSite(onglet),
)
