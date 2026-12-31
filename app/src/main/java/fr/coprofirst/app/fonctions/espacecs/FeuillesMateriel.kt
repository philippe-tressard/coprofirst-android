// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.api.modeles.PersonneExterieureBody
import fr.coprofirst.api.modeles.Remise
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ChampDate
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.TexteCourant
import fr.coprofirst.app.commun.acces.ChampsPersonneExterieure
import fr.coprofirst.app.commun.acces.PersonneExterieure
import fr.coprofirst.app.commun.acces.rememberSaisieDePersonne
import fr.coprofirst.app.commun.perimetres.ServicePerimetres
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.SessionOuverte
import java.io.Serializable
import java.time.LocalDate

/** Ce que les feuilles reçoivent de l'onglet. */
internal class FeuillesDuMateriel(
    val service: ServiceMateriel,
    val perimetres: ServicePerimetres,
    val gestes: GestesObjet,
    val session: SessionOuverte,
)

/**
 * La feuille ouverte. Sa fiche se relit dans la liste, qui a pu changer ; disparue entre-temps, la dernière connue reste, le temps de
 * lire le refus. Une fiche ajoutée se montre aussitôt.
 */
@Composable
internal fun FeuilleDuMateriel(feuille: FeuilleMateriel, objets: List<ObjetRead>, outils: FeuillesDuMateriel, etat: EtatMateriel, fermer: () -> Unit) {
    if (feuille == FeuilleMateriel.Ajouter) {
        FeuilleObjet(etat.prochaine, objets, outils, fermer) { saisie, cree ->
            etat.prochaine = saisie.suivante()
            etat.montrer(cree)
        }
        return
    }
    val connue = remember(feuille) { DerniereConnue() }
    val id = when (feuille) {
        is FeuilleMateriel.Corriger -> feuille.objet
        is FeuilleMateriel.Confier -> feuille.objet
        is FeuilleMateriel.ChangerDate -> feuille.objet
        is FeuilleMateriel.Reapprovisionner -> feuille.objet
        FeuilleMateriel.Ajouter -> return
    }
    objets.firstOrNull { it.id == id }?.let { connue.objet = it }
    val objet = connue.objet ?: return
    when (feuille) {
        is FeuilleMateriel.Corriger -> FeuilleObjet(SaisieObjet.de(objet), objets, outils, fermer) { _, _ -> }
        is FeuilleMateriel.Confier -> FeuilleConfierObjet(objet, connue.detention(objet, feuille.de), outils, fermer)
        is FeuilleMateriel.ChangerDate -> connue.detention(objet, feuille.detention)?.let { FeuilleAutreDate(objet, it, outils, fermer) }
        is FeuilleMateriel.Reapprovisionner -> FeuilleStock(objet, outils.gestes, fermer)
        FeuilleMateriel.Ajouter -> Unit
    }
}

private class DerniereConnue {
    var objet: ObjetRead? = null
    private var detention: DetentionRead? = null

    fun detention(objet: ObjetRead, id: Int?): DetentionRead? {
        objet.enMain.firstOrNull { it.id == id }?.let { detention = it }
        return detention
    }
}

/** Jusqu'à quand : un jour, ou « garde permanente » — le jeu du gardien, celui de l'ascensoriste. */
internal data class RetourSaisi(val jour: LocalDate? = null, val permanent: Boolean = false) : Serializable {
    val complet: Boolean get() = permanent || jour != null

    /** Ce qui part ; `null` : une garde permanente. */
    val aEnvoyer: LocalDate? get() = jour.takeUnless { permanent }

    companion object {
        /** Ce que l'écran propose, comme le serveur quand on prend sans date. */
        private const val JOURS_PROPOSES = 7L

        fun propose(jour: LocalDate = aujourdhui()) = RetourSaisi(jour.plusDays(JOURS_PROPOSES))

        /** « Autre date » part de la date en cours ; passée, elle propose la suivante. */
        fun de(detention: DetentionRead, jour: LocalDate = aujourdhui()): RetourSaisi = when {
            detention.retourPrevu == null -> propose(jour).copy(permanent = true)
            detention.enRetard == true -> propose(jour)
            else -> RetourSaisi(detention.retourPrevu)
        }
    }
}

/** `ChampRetour.svelte`, commun à « Confier » et à « Autre date ». */
@Composable
private fun ChampRetour(retour: RetourSaisi, changer: (RetourSaisi) -> Unit) {
    Column {
        if (!retour.permanent) {
            ChampDate(stringResource(R.string.materiel_retour_le), retour.jour, ReperesMateriel.RETOUR, minimum = aujourdhui()) { changer(retour.copy(jour = it)) }
        }
        LigneACocher(stringResource(R.string.materiel_garde_permanente), retour.permanent, Modifier.testTag(ReperesMateriel.GARDE)) { changer(retour.copy(permanent = it)) }
        Note(stringResource(if (retour.permanent) R.string.materiel_garde_aide else R.string.materiel_retour_aide))
    }
}

/** « Autre date » d'un exemplaire en main. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeuilleAutreDate(objet: ObjetRead, detention: DetentionRead, outils: FeuillesDuMateriel, fermer: () -> Unit) {
    var retour by rememberSaveable { mutableStateOf(RetourSaisi.de(detention)) }
    val envoi = rememberEnvoi()
    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.materiel_autre_date), fermer) {
        TexteCourant(objet.libelle)
        ChampRetour(retour) { retour = it }
        BoutonsFeuille(envoi.enCours, ReperesMateriel.DATE_ENREGISTRER, fermer, actif = retour.complet) {
            envoi.lancer(effacer = true) {
                outils.gestes.changerDate(detention.id, retour.aEnvoyer)
                fermer()
            }
        }
    }
}

/** À qui l'on confie : une seule des trois. */
internal enum class GenreDeDetenteur(@param:StringRes val libelle: Int) {
    Compte(R.string.materiel_un_compte),
    Prestataire(R.string.materiel_un_prestataire),
    Personne(R.string.materiel_une_personne),
}

/** La remise en cours de saisie, telle qu'elle partira. */
internal data class SaisieRemise(
    val genre: GenreDeDetenteur,
    val compte: Int?,
    val prestataire: Int?,
    val personne: PersonneExterieure,
    val retour: RetourSaisi,
) {
    val complete: Boolean
        get() = retour.complet && when (genre) {
            GenreDeDetenteur.Compte -> compte != null
            GenreDeDetenteur.Prestataire -> prestataire != null
            GenreDeDetenteur.Personne -> !personne.incomplete
        }

    /** Une seule des trois personnes ; `de` : l'exemplaire qui passe d'une main à l'autre. */
    fun aEnvoyer(de: Int?) = Remise(
        retourPrevu = retour.aEnvoyer, sansRetour = retour.permanent, detentionId = de,
        utilisateurId = compte.takeIf { genre == GenreDeDetenteur.Compte },
        prestataireId = prestataire.takeIf { genre == GenreDeDetenteur.Prestataire },
        personneExterieure = personne.takeIf { genre == GenreDeDetenteur.Personne }?.saisie()
            ?.let { PersonneExterieureBody(it.fonction, it.nom, it.telephone, it.courriel) },
    )
}

/** « Confier à… » (`FormulaireConfier.svelte`) : un compte, un prestataire ou une personne sans compte, et jusqu'à quand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeuilleConfierObjet(objet: ObjetRead, de: DetentionRead?, outils: FeuillesDuMateriel, fermer: () -> Unit) {
    var genre by rememberSaveable { mutableStateOf(GenreDeDetenteur.Compte) }
    var compte by rememberSaveable { mutableStateOf<Int?>(null) }
    var prestataire by rememberSaveable { mutableStateOf<Int?>(null) }
    var personne by rememberSaisieDePersonne()
    var retour by rememberSaveable { mutableStateOf(RetourSaisi.propose()) }
    val listes = rememberChargement({ outils.service.detenteurs() })
    val envoi = rememberEnvoi()
    val saisie = SaisieRemise(genre, compte, prestataire, personne, retour)
    FeuilleDeSaisie(envoi, rememberEtatDeFeuille(envoi.enCours), stringResource(R.string.materiel_confier_a), fermer) {
        TexteCourant(
            de?.let { stringResource(R.string.materiel_confier_de, objet.repere, it.nom) } ?: stringResource(R.string.materiel_confier_place, objet.repere),
        )
        Libelle(stringResource(R.string.materiel_a_qui))
        FlowCapsules(espace = 8.dp) {
            GenreDeDetenteur.entries.forEach { g ->
                Pastille(stringResource(g.libelle), g == genre, Modifier.testTag(ReperesMateriel.confierGenre(g.name))) { genre = g }
            }
        }
        if (genre == GenreDeDetenteur.Personne) {
            ChampsPersonneExterieure(personne, R.string.materiel_personne_aide) { personne = it }
        } else {
            when (val lues = listes.etat) {
                EtatChargement.EnCours -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                is EtatChargement.Echec -> MessageErreur(lues.erreur, reessayer = listes::reessayer)
                is EtatChargement.Pret -> if (genre == GenreDeDetenteur.Compte) {
                    Choix(R.string.admin_fiche_compte, lues.valeur.comptes, compte, ReperesMateriel.CONFIER_COMPTE, R.string.materiel_choisir_personne, R.string.fiches_aucune_personne) { compte = it }
                    Note(stringResource(R.string.materiel_compte_aide))
                } else {
                    Choix(
                        R.string.espacecs_badges_prestataire, lues.valeur.prestataires, prestataire, ReperesMateriel.CONFIER_PRESTATAIRE,
                        R.string.materiel_choisir_prestataire, R.string.prestataires_aucun,
                    ) { prestataire = it }
                }
            }
        }
        ChampRetour(retour) { retour = it }
        BoutonsFeuille(envoi.enCours, ReperesMateriel.CONFIER_ENVOYER, fermer, libelle = R.string.monlot_confier, actif = saisie.complete) {
            envoi.lancer(effacer = true) {
                outils.gestes.confier(objet.id, saisie.aEnvoyer(de?.id))
                fermer()
            }
        }
    }
}

@Composable
private fun Choix(
    @StringRes libelle: Int,
    options: List<OptionDeListe>,
    choisi: Int?,
    repere: String,
    @StringRes vide: Int,
    @StringRes aucun: Int,
    choisir: (Int?) -> Unit,
) = ChoixDansUneListe(
    stringResource(libelle), options, choisi, repere,
    MotsDeListe(stringResource(vide), stringResource(R.string.raccourci_rechercher), stringResource(aucun), ReperesMateriel.CONFIER_RECHERCHE, ReperesMateriel::confierChoix),
    choisir,
)
