// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.onglets.CadreAOnglets
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.PageAOnglets
import fr.coprofirst.app.commun.validations.OngletComptesCS
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.session.VersionContrat

/**
 * L'Espace conseil syndical (page `espace-cs`, #24), comme l'iOS (`EspaceCSView`) : les
 * onglets du site, dans son ordre, filtrés par le cadre selon les droits du compte. Un
 * onglet que l'app ne porte pas encore dit « Bientôt » (le cadre).
 *
 * Le service de la page est découpé PAR ONGLET, comme l'iOS (`ServiceComptesCS`,
 * `ServiceBadgesCS`…) : la file « Comptes & accès » est COMMUNE (`commun/validations`,
 * `OngletComptesCS`) — « À traiter » du Paramétrage (#26) l'ouvre aussi.
 */
@Composable
fun EcranEspaceCS(contexte: ContexteDeMenu) = CadreAOnglets(contexte, PageEspaceCS)

/** La table des onglets de l'Espace CS : l'identifiant du site → son écran, une ligne par onglet. */
val PageEspaceCS = PageAOnglets(
    "espace-cs",
    mapOf<String, @Composable (ContexteOnglet) -> Unit>(
        "validations" to { onglet ->
            var traites by remember { mutableIntStateOf(0) }
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                OngletComptesCS(onglet) { traites++ }
                SectionSecondsLocataires(onglet, traites)
                DepartsAuSite(onglet.session.installation)
            }
        },

        "badges" to { onglet -> OngletBadges(onglet) },

        "materiel" to { onglet -> OngletMateriel(onglet) },

        "reporting" to { onglet -> OngletReporting(onglet) },

        "annonces-hall" to { onglet -> OngletAnnoncesHall(onglet) },

        "annuaire" to { onglet -> OngletAnnuaireCS(onglet) },

        "courriels" to { onglet -> OngletCourriels(onglet) },

        "fiches" to { onglet -> OngletFiches(onglet) },

        "baux" to { onglet -> OngletBauxCS(onglet) },

        "plan-lots" to { onglet -> OngletPlanDesLots(onglet) },
    ),
    reserve = R.string.espacecs_reserve,
    enListe = setOf("badges", "materiel", ONGLET_FICHES, ONGLET_PLAN_DES_LOTS),
    depuis = mapOf("materiel" to VersionContrat.MATERIEL_ET_CLES),
)

/** Les repères des tests d'interface : les identifiants d'accessibilité de l'iOS (ceux de la file : `ReperesValidations`). */
object ReperesEspaceCS {
    /** « Départs », le lien vers la page du site (#740). */
    const val DEPARTS_SITE = "cs.departs.site"

    const val BADGES_RECHERCHE = "cs.badges.recherche"
    const val BADGES_COMPTE = "cs.badges.compte"
    const val BADGES_EN_STOCK = "cs.badges.en-stock"
    /** L'encart des écarts d'un type d'accès (`EcartsDuParc` de l'iOS) : `cs.badges.ecarts.vigik`, `….telecommande`. */
    fun badgesEcarts(type: TypeAcces) = "cs.badges.ecarts.${type.code}"
    fun badgesEcartsEntete(type: TypeAcces) = "${badgesEcarts(type)}.entete"
    fun badgesType(code: String) = "cs.badges.type.$code"

    /** La ligne d'un porteur, par le premier accès qu'elle montre : un nom ne fait pas un repère. */
    fun badgesPorteur(premier: String) = "cs.badges.porteur.$premier"
    fun badge(id: String) = "cs.badge.$id"

    const val COURRIELS_RAFRAICHIR = "courriels.rafraichir"
    const val COURRIELS_VIDE = "courriels.vide"
    const val COURRIELS_RECHERCHE = "courriels.recherche"
    fun courrielsVerdict(code: String) = "courriels.verdict.$code"
    fun courriel(id: Int) = "courriel.$id"
    fun courrielAffaire(id: Int) = "courriel.$id.affaire"

    const val ANNONCES_VUE_NOUVELLE = "annonces-hall.vue.nouvelle"
    const val ANNONCES_VUE_ARCHIVES = "annonces-hall.vue.archives"
    const val ANNONCES_VIDE = "annonces-hall.vide"
    fun annonce(id: Int) = "annonce-hall.$id"
    fun annonceGestes(id: Int) = "annonce-hall.$id.gestes"
    const val ANNONCE_RENVOYER = "annonces-hall.renvoyer"
    const val ANNONCE_ARCHIVER = "annonces-hall.archiver"
    const val ANNONCE_SUPPRIMER = "annonces-hall.supprimer"
    const val ANNONCE_SUPPRIMER_CONFIRMER = "annonces-hall.supprimer.confirmer"
    const val NOUVELLE_TITRE = "nouvelle-annonce-hall.titre"
    const val NOUVELLE_MESSAGE = "nouvelle-annonce-hall.message"
    const val NOUVELLE_PERIMETRE = "nouvelle-annonce-hall.perimetre"
    const val NOUVELLE_FORMATS = "nouvelle-annonce-hall.formats"
    fun nouvelleFormat(code: String) = "nouvelle-annonce-hall.format.$code"
    const val NOUVELLE_ENVOYER_CS = "nouvelle-annonce-hall.envoyer-cs"
    const val NOUVELLE_CREER = "nouvelle-annonce-hall.creer"

    fun reportingMode(code: String) = "reporting.mode.$code"
    const val REPORTING_TOTAL = "reporting.total"
    const val REPORTING_VIDE = "reporting.vide"
    fun reportingAffaire(id: Int) = "reporting.affaire.$id"
    const val RENOUVELLEMENTS_PREAVIS = "renouvellements.preavis"
    fun renouvellementContrat(id: Int) = "renouvellements.contrat.$id"
    fun renouvellementDiagnostic(id: Int) = "renouvellements.diagnostic.$id"

    const val ANNUAIRE_CONSEIL = "cs.annuaire.conseil"
    const val ANNUAIRE_CONSEIL_MODIFIER = "cs.annuaire.conseil.modifier"
    const val ANNUAIRE_CONSEIL_AJOUTER = "cs.annuaire.conseil.ajouter"
    fun annuaireConseil(rang: Int) = "cs.annuaire.conseil.$rang"
    const val ANNUAIRE_SYNDIC = "cs.annuaire.syndic"
    const val ANNUAIRE_SYNDIC_MODIFIER = "cs.annuaire.syndic.modifier"
    const val ANNUAIRE_SYNDIC_AJOUTER = "cs.annuaire.syndic.ajouter"
    fun annuaireSyndic(rang: Int) = "cs.annuaire.syndic.$rang"
    const val ANNUAIRE_RETIRER_CONFIRMER = "cs.annuaire.retirer.confirmer"
    const val FEUILLE_ENTETE_CONSEIL = "cs.feuille.entete-conseil"
    const val FEUILLE_ENTETE_SYNDIC = "cs.feuille.entete-syndic"
    const val FEUILLE_MEMBRE_CONSEIL = "cs.feuille.membre-conseil"
    const val FEUILLE_MEMBRE_SYNDIC = "cs.feuille.membre-syndic"
    const val FEUILLE_PRENOM = "cs.feuille.prenom"
    const val FEUILLE_NOM = "cs.feuille.nom"
    const val FEUILLE_NOM_AFFICHE = "cs.feuille.nom-affiche"
    const val FEUILLE_LOGEMENT = "cs.feuille.logement"
    const val FEUILLE_INSCRIT_LIE = "cs.feuille.inscrit-lie"
    const val FEUILLE_DELIER = "cs.feuille.delier"
    const val FEUILLE_AUCUN_INSCRIT = "cs.feuille.aucun-inscrit"
    const val FEUILLE_GARDER_LIEN = "cs.feuille.garder-lien"
    const val FEUILLE_RESTE_LIEE = "cs.feuille.reste-liee"

    // Espace CS › Baux (#656) : les repères de l'iOS, nés dans Mes lots (`acces.…`, #636), gardés tels quels.
    const val NOUVEL_ARRIVANT = "acces.location.arrivant"
    const val ARRIVANT_RECHERCHE = "acces.arrivant.recherche"
    const val ARRIVANT_LOTS = "acces.arrivant.lots"
    const val ARRIVANT_PRENOM = "acces.arrivant.prenom"
    const val ARRIVANT_NOM = "acces.arrivant.nom"
    const val ARRIVANT_ENTREE = "acces.arrivant.entree"
    const val ARRIVANT_SORTIE = "acces.arrivant.sortie"
    fun corriger(bail: Int) = "acces.location.corriger.$bail"
    fun terminer(bail: Int) = "acces.location.terminer.$bail"
    fun annulerSortie(bail: Int) = "acces.location.annulerSortie.$bail"

    // Le message de bienvenue d'une personne, sur son premier bail (#670).
    fun bienvenue(bail: Int) = "acces.location.bienvenue.$bail"
    const val BIENVENUE_AU_GROUPE = "acces.location.bienvenue.groupe"
}
