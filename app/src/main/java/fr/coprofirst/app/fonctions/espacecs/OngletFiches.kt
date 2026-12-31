// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.onglets.rememberListeRetrouvee
import fr.coprofirst.app.commun.plan.ServicePlanApi
import fr.coprofirst.app.commun.plan.niveauxDe
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.fonctions.monlot.SqueletteFiche
import fr.coprofirst.app.navigation.LienDuSite

/**
 * Espace CS › Fiches (onglet `fiches`, `OngletFiches.svelte`, coprofirst#3780, #661), en LECTURE : la recherche à
 * filtres combinés, puis la fiche complète d'une personne, inscrite ou sans compte (#674), ou d'un lot, et d'une fiche à
 * l'autre par ses liens.
 *
 * Comme sur le site, la fiche s'ouvre DANS l'onglet : la recherche et ses filtres restent tels qu'on les a
 * laissés. Le « retour » du système remonte de fiche en fiche, puis à la recherche ; « Retour à la recherche »
 * y va droit. Chaque fiche garde son défilement tant qu'elle est sous une autre.
 */
@Composable
fun OngletFiches(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceFichesApi(contexte.session) }
    var criteres by rememberSaveable { mutableStateOf(CriteresFiches()) }
    var recherche by rememberSaveable { mutableStateOf("") }
    // Le plan des lots demande une fiche : l'onglet s'ouvre sur elle, et le « retour » du système ramène au plan (#660).
    var ouvertes by rememberSaveable { mutableStateOf(listOfNotNull(contexte.cible?.let(FicheVisee::deCle))) }
    var socle by rememberSaveable { mutableIntStateOf(ouvertes.size) }
    val ecrans = rememberSaveableStateHolder()
    // Lue ici, au-dessus de la fiche : revenir à la recherche la retrouve, sans la relire.
    val resultat = rememberChargement({ service.chercher(criteres) }, criteres to contexte.actualisation)
    fun revenir(profondeur: Int) {
        (ouvertes.size downTo profondeur + 1).forEach { ecrans.removeState(it) }
        ouvertes = ouvertes.take(profondeur)
        socle = minOf(socle, profondeur)
    }
    BackHandler(enabled = ouvertes.size > socle) { revenir(ouvertes.size - 1) }
    val ouvrir: (FicheVisee) -> Unit = { ouvertes = ouvertes + it }
    val visee = ouvertes.lastOrNull()
    // La clé est la profondeur : 0 est la recherche, et une fiche rouverte repart du haut.
    ecrans.SaveableStateProvider(ouvertes.size) {
        if (visee == null) {
            RechercheFiches(contexte, resultat, criteres, { criteres = it }, recherche, { recherche = it }, ouvrir)
        } else {
            UneFiche(contexte, service, visee, ouvrir) { revenir(0) }
        }
    }
}

/** La fiche demandée : elle se charge ici, une fois pour les trois types. */
@Composable
private fun UneFiche(contexte: ContexteOnglet, service: ServiceFiches, visee: FicheVisee, ouvrir: (FicheVisee) -> Unit, revenir: () -> Unit) {
    val chargeur = rememberChargement({ service.lire(visee) }, visee to contexte.actualisation)
    val plan = remember(contexte.session) { ServicePlanApi(contexte.session) }
    val lots = (chargeur.etat as? EtatChargement.Pret)?.valeur?.lots.orEmpty()
    val plans = rememberPlansDeFiche({ plan.niveauxDe(lots) }, lots to contexte.actualisation) { lot ->
        contexte.visiter(ONGLET_PLAN_DES_LOTS, lot.toString())
    }
    val liens = LiensDeFiche(
        courante = visee,
        fiche = ouvrir,
        affaire = { id -> lienAffaire(contexte.ouvrir, id) },
        ouvrir = contexte.ouvrir,
        adresse = contexte.session.installation.url,
        plans = plans,
        traiter = { demande -> contexte.visiter("badges", LienDuSite.ancreDeDemande(demande)) },
    )
    val arrivee = rememberArriveeSurFiche(contexte, (chargeur.etat as? EtatChargement.Pret)?.valeur)
    val duNom = rememberLotsDuNomSurFiche(contexte, (chargeur.etat as? EtatChargement.Pret)?.valeur, chargeur::relire)
    // Revenir du plan des lots retrouve la fiche là où on l'a quittée, une fois ses plans et ses réponses relus.
    val prete = chargeur.etat is EtatChargement.Pret && plans.chargeur.etat != EtatChargement.EnCours &&
        arrivee?.reponses?.chargeur?.etat != EtatChargement.EnCours && duNom?.aLire != true
    ListeDOnglet(contexte, etat = rememberListeRetrouvee(prete)) {
        blocDOnglet("retour") { RetourALaRecherche(revenir) }
        chargementDOnglet(chargeur, squelette = { SqueletteFiche() }) { lue ->
            when (lue) {
                is FicheLue.Personne -> fichePersonne(lue.donnees, liens, arrivee, duNom)
                is FicheLue.Lot -> ficheLot(lue.donnees, liens)
                is FicheLue.SansCompte -> ficheSansCompte(lue.donnees, liens)
            }
        }
    }
}

/** Les repères des tests d'interface : ceux de l'iOS là où il en pose (`fiches.…`, `fiche.…`, coprofirst-ios#746). */
object ReperesFiches {
    const val RECHERCHE = "fiches.recherche"
    const val PERSONNES = "fiches.personnes"
    const val LOTS = "fiches.lots"
    const val BATIMENT = "fiches.filtre.batiment"
    const val ETAGE = "fiches.filtre.etage"
    const val NATURE = "fiches.filtre.nature"
    const val LIEN = "fiches.filtre.lien"
    const val BAIL = "fiches.filtre.bail"
    const val BADGE = "fiches.filtre.badge"
    const val A_VERIFIER = "fiches.filtre.averifier"
    const val EFFACER = "fiches.effacer"
    const val COMPTE = "fiches.compte"
    fun trouvee(rang: Int) = "fiches.ligne.$rang"
    const val RETOUR = "fiche.retour"
    const val SITE = "fiche.site"
    fun section(code: String) = "fiche.section.$code"

    /** Une carte d'une section, à son rang : `fiche.carte.lots.0`. */
    fun carte(code: String, rang: Int) = "fiche.carte.$code.$rang"

    /** « Traiter » une de ses demandes de badge (#812). */
    fun traiter(demande: Int) = "fiche.demande.$demande.traiter"

    /** Le lien, dans une fiche, vers une autre : `fiche.lien.lot.34`. */
    fun vers(fiche: FicheVisee) = "fiche.lien.${fiche.cle}"
    fun dossier(id: Int) = "fiche.dossier.$id"

    /** Un sondage voté, une idée, une petite annonce : le lien servi le nomme (`/sondages/4`). */
    fun participation(lien: String) = "fiche.participation.$lien"

    /** Les gestes de « Arrivée ou achat » (#737), ceux de l'iOS ; sans lot ni bien (0) : toute la déclaration. */
    fun preparerLeBail(lot: Int?) = "arrivee.bail.${lot ?: 0}"
    fun vente(lot: Int) = "arrivee.vente.$lot"
    fun traite(bien: Int?) = "arrivee.traite.${bien ?: 0}"
}
