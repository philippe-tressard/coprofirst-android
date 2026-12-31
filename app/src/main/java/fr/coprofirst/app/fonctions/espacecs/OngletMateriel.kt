// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VpnKeyOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.BoutonPlein
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.ChampRecherche
import fr.coprofirst.app.commun.ConfirmationDeGeste
import fr.coprofirst.app.commun.EnTeteDepliable
import fr.coprofirst.app.commun.EtatChargement
import fr.coprofirst.app.commun.EtatVide
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.Nom
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.RangeeDefilante
import fr.coprofirst.app.commun.TonAvis
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.garderSousLeDoigt
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.ContexteOnglet
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.onglets.lignesDOnglet
import fr.coprofirst.app.commun.perimetres.ServicePerimetresApi
import fr.coprofirst.app.commun.pieces.AvisOuverture
import fr.coprofirst.app.commun.pieces.Visionneuse
import fr.coprofirst.app.commun.pieces.rememberOuverture
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.commun.rememberEnvoi
import fr.coprofirst.app.commun.texte.ReplisServis
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.fonctions.affaires.nouvelleAffaire
import fr.coprofirst.app.navigation.LienDuSite

/** Les repères de « Matériel & clés » (#814) ; l'app iOS prend les mêmes (coprofirst-ios#910). */
object ReperesMateriel {
    const val AJOUTER = "cs.materiel.ajouter"
    const val ETIQUETTES = "cs.materiel.etiquettes"
    const val RECHERCHE = "cs.materiel.recherche"
    const val VIDE = "cs.materiel.vide"
    const val ARCHIVES = "cs.materiel.archives"
    const val CONFIRMER = "cs.materiel.confirmer"
    fun nature(code: String?) = "cs.materiel.nature.${code ?: "toutes"}"
    fun suivi(code: String?) = "cs.materiel.suivi.${code ?: "tous"}"

    /** Le bandeau d'un type, qui plie ses fiches ; `code` : `SectionObjets.code`. */
    fun bandeau(code: String) = "cs.materiel.bandeau.$code"
    fun carte(objet: Int) = "cs.materiel.$objet"

    /** Un geste de la carte ; `exemplaire` : celui que quelqu'un a en main. */
    fun geste(nom: String, objet: Int, exemplaire: Int? = null) = "cs.materiel.$objet.$nom" + exemplaire?.let { ".$it" }.orEmpty()

    const val CONFIER_COMPTE = "cs.materiel.confier.compte"
    const val CONFIER_PRESTATAIRE = "cs.materiel.confier.prestataire"
    const val CONFIER_RECHERCHE = "cs.materiel.confier.recherche"
    fun confierGenre(code: String) = "cs.materiel.confier.genre.$code"
    fun confierChoix(id: Int) = "cs.materiel.confier.choix.$id"
    const val CONFIER_ENVOYER = "cs.materiel.confier.envoyer"
    const val RETOUR = "cs.materiel.retour"
    const val GARDE = "cs.materiel.garde"
    const val DATE_ENREGISTRER = "cs.materiel.date.enregistrer"

    const val STOCK_NOMBRE = "cs.materiel.stock.nombre"
    const val STOCK_AJOUTER = "cs.materiel.stock.ajouter"

    const val FICHE_NOM = "cs.materiel.fiche.nom"
    const val FICHE_LIEU = "cs.materiel.fiche.lieu"
    const val FICHE_QUANTITE = "cs.materiel.fiche.quantite"
    const val FICHE_REPERE = "cs.materiel.fiche.repere"
    const val FICHE_OUVRE = "cs.materiel.fiche.ouvre"
    const val FICHE_NOTE = "cs.materiel.fiche.note"
    const val FICHE_PHOTO = "cs.materiel.fiche.photo"
    const val FICHE_GALERIE = "cs.materiel.fiche.galerie"
    const val FICHE_ENREGISTRER = "cs.materiel.fiche.enregistrer"
    const val FICHE_SANS_PHOTO = "cs.materiel.fiche.sans-photo"
    const val FICHE_ABANDONNER = "cs.materiel.fiche.abandonner"
    fun ficheNature(code: String) = "cs.materiel.fiche.nature.$code"
    fun ficheRetirerPhoto(rang: Int) = "cs.materiel.fiche.photo.$rang.retirer"
}

/**
 * Espace CS › Matériel & clés (onglet `materiel`, `OngletMateriel.svelte`, coprofirst#4362, #814) : où est chaque clé et chaque
 * matériel, qui l'a, et ce qu'il reste des consommables (#831). On le tient par gestes d'un appui — « Je prends », « Je rends »,
 * « J'en prends » —, depuis la carte repliée. La liste se range en un bandeau par type (`EtatMateriel`).
 *
 * 🔒 Au conseil et à l'administration seulement, le serveur en décide : où se range une clé et ce qu'elle ouvre ne sortent d'ici ni
 * par un partage de la liste, ni par une alerte, qui ne dit que le repère et la date — `/materiel` n'est pas une lecture gardée hors
 * ligne. Divergence déclarée : le QR code d'une étiquette (`LienDuSite`, #816) ouvre la fiche ici pour les résidences dont
 * l'adresse est au manifeste ; pour une autre, dans le navigateur — Android ne laisse aucune app réclamer une adresse inconnue.
 */
@Composable
fun OngletMateriel(contexte: ContexteOnglet) {
    val service = remember(contexte.session) { ServiceMaterielApi(contexte.session) }
    val perimetres = remember(contexte.session) { ServicePerimetresApi(contexte.session) }
    val ressources = LocalResources.current
    val chargeur = rememberChargement({ service.tout() }, contexte.actualisation)
    val envoi = rememberEnvoi()
    val gestes = remember(chargeur, envoi) { GestesObjet(service, chargeur, envoi, contexte.avis, ressources) }
    val etat = rememberSaveable(saver = EtatMateriel.Saver) { EtatMateriel() }
    var feuille by rememberSaveable { mutableStateOf<FeuilleMateriel?>(null) }
    var question by remember { mutableStateOf<QuestionMateriel?>(null) }
    val ouverture = rememberOuverture(contexte.session)
    val objets = (chargeur.etat as? EtatChargement.Pret)?.valeur
    val (archives, courants) = remember(objets, etat.filtres) { objets.orEmpty().filter(etat.filtres::retient).partition { it.archivee } }

    MontrerLaFicheVisee(contexte, objets, etat)
    val liste = rememberLazyListState()
    val avantLesCartes = if (contexte.entete == null) BLOCS_DE_TETE else BLOCS_DE_TETE + 1
    val sections = remember(courants) { courants.parType() }
    LaunchedEffect(etat.aMontrer, sections) {
        // Les bandeaux qui le précèdent, le sien compris : pliés, ils ne comptent chacun que pour un.
        val bandeau = sections.indexOfFirst { section -> section.objets.any { it.id == etat.aMontrer } }.takeIf { it >= 0 } ?: return@LaunchedEffect
        liste.scrollToItem(avantLesCartes + bandeau + 1 + sections[bandeau].objets.indexOfFirst { it.id == etat.aMontrer })
        etat.aMontrer = null
    }

    Visionneuse(ouverture)
    AvisOuverture(ouverture, contexte.avis)
    val surCarte = SurCarte(
        gestes, service, contexte.session, ouverture,
        administrateur = contexte.droits.administrateur,
        ouvrir = { feuille = it }, demander = { question = it },
        dossier = { contexte.ouvrir(nouvelleAffaire("panne")) },
    )
    ListeDOnglet(contexte, espacement = Mise.ecart, etat = liste) {
        chargementDOnglet(chargeur, squelette = { SqueletteMateriel() }) { tous ->
            blocDOnglet("actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val enLigne = gesteEnLigne()
                    BoutonPlein(R.string.materiel_ajouter, enLigne.modifier.testTag(ReperesMateriel.AJOUTER), actif = enLigne.actif) { feuille = FeuilleMateriel.Ajouter }
                    if (tous.any { !it.archivee }) {
                        val nature = etat.filtres.nature
                        val libelle = TypeDObjet.de(nature)?.etiquettes ?: R.string.materiel_etiquettes_toutes
                        BoutonContour(libelle, enLigne.modifier.testTag(ReperesMateriel.ETIQUETTES), actif = enLigne.actif, enCours = ouverture.enCours != null) {
                            service.etiquettes(ouverture, ressources.getString(libelle), nature)
                        }
                    }
                }
            }
            blocDOnglet("reglages") { Reglages(etat.filtres, TypeDObjet.offerts(contexte.session.installation, tous), etat::filtrer) }
            lesBandeaux(sections, archives, etat, liste, surCarte)
        }
    }

    question?.let { posee ->
        Confirmation(posee, fermer = { question = null }) { gestes.confirmer(posee, ReperesMateriel.CONFIRMER) }
    }
    feuille?.let { ouverte ->
        FeuilleDuMateriel(ouverte, objets.orEmpty(), FeuillesDuMateriel(service, perimetres, gestes, contexte.session), etat) {
            feuille = null
            contexte.avis.feuilleFermee()
        }
    }
}

/** Les blocs qui précèdent les cartes : les boutons, puis la recherche et ses filtres. */
private const val BLOCS_DE_TETE = 2

/** L'alerte d'un retour attendu, ou le QR code d'une étiquette (#816), vise sa fiche (`#objet-12`) : elle s'ouvre, ou l'on dit pourquoi elle ne se montre pas. */
@Composable
private fun MontrerLaFicheVisee(contexte: ContexteOnglet, objets: List<ObjetRead>?, etat: EtatMateriel) {
    var montree by rememberSaveable(contexte.vise) { mutableStateOf(false) }
    val ressources = LocalResources.current
    LaunchedEffect(contexte.vise, objets != null) {
        val vise = LienDuSite.objetVise(contexte.vise?.sous) ?: return@LaunchedEffect
        if (montree || objets == null) return@LaunchedEffect
        montree = true
        val objet = objets.firstOrNull { it.id == vise }
        when {
            objet == null -> contexte.avis.dire(ressources.getString(R.string.materiel_disparue), TonAvis.Erreur)
            objet.archivee -> contexte.avis.dire(ressources.getString(R.string.materiel_aux_archives, objet.repere), TonAvis.Info)
            else -> etat.montrer(objet)
        }
    }
}

/** La recherche, puis « Type » et « Suivi », qui se cumulent. */
@Composable
private fun Reglages(filtres: FiltresMateriel, types: List<TypeDObjet>, changer: (FiltresMateriel) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ChampRecherche(filtres.recherche, { changer(filtres.copy(recherche = it)) }, stringResource(R.string.materiel_recherche), ReperesMateriel.RECHERCHE)
        Libelle(stringResource(R.string.espacecs_badges_type))
        RangeeDefilante {
            (listOf(null) + types).forEach { type ->
                val libelle = stringResource(type?.pluriel ?: R.string.espacecs_badges_tous)
                Pastille(libelle, filtres.nature == type?.nature, Modifier.testTag(ReperesMateriel.nature(type?.nature?.value))) { changer(filtres.copy(nature = type?.nature)) }
            }
        }
        Libelle(stringResource(R.string.affaires_suivi))
        RangeeDefilante {
            (listOf(null) + SuiviObjet.offerts(types)).forEach { suivi ->
                Pastille(stringResource(suivi?.libelle ?: R.string.espacecs_badges_tous), filtres.suivi == suivi, Modifier.testTag(ReperesMateriel.suivi(suivi?.name))) {
                    changer(filtres.copy(suivi = suivi))
                }
            }
        }
    }
}

/** Un bandeau par type et ses cartes, ce qu'on dit quand il n'y en a pas, puis les Archives : un seul ouvert à la fois. */
private fun LazyListScope.lesBandeaux(sections: List<SectionObjets>, archives: List<ObjetRead>, etat: EtatMateriel, liste: LazyListState, sur: SurCarte) {
    if (sections.isEmpty()) {
        blocDOnglet("vide") {
            val filtre = etat.filtres.actifs
            val titre = when {
                archives.isEmpty() -> if (filtre) R.string.materiel_rien else R.string.materiel_vide_titre
                filtre -> R.string.materiel_rien_hors_archives
                else -> R.string.materiel_tout_archive
            }
            val explication = R.string.materiel_vide_detail.takeIf { archives.isEmpty() && !filtre }
            EtatVide(stringResource(titre), Modifier.testTag(ReperesMateriel.VIDE), Icons.Outlined.VpnKeyOff, explication?.let { stringResource(it) })
        }
    }
    val carte: @Composable (ObjetRead) -> Unit = { CarteObjet(it, etat.ouvert == it.id, sur) { etat.basculer(it.id) } }
    val ouverte = etat.ouverte(sections, archives)
    val rangOuvert = sections.indexOf(ouverte)

    /** `rang` : le sien parmi les bandeaux ; les fiches ouvertes AU-DESSUS de lui s'en vont quand il s'ouvre. */
    fun bandeau(rang: Int, code: String, repere: String, titre: @Composable () -> String, objets: List<ObjetRead>, ouvert: Boolean) {
        val cle = "bandeau-$code"
        blocDOnglet(cle) {
            Bandeau(titre() + Separateur.point + FormatsDuSite.nombre(objets.size), ouvert, repere) {
                if (!ouvert) liste.garderSousLeDoigt(cle, retires = ouverte?.objets?.size?.takeIf { rangOuvert < rang } ?: 0)
                etat.plier(code, ouvert)
            }
        }
        if (ouvert) lignesDOnglet(objets, { it.id }, carte)
    }
    sections.forEachIndexed { rang, section ->
        val titre = @Composable { section.type?.let { stringResource(it.pluriel) } ?: ReplisServis.TYPE }
        bandeau(rang, section.code, ReperesMateriel.bandeau(section.code), titre, section.objets, ouvert = section == ouverte)
    }
    if (archives.isEmpty()) return
    val titre = @Composable { stringResource(R.string.espacecs_annonces_archives) }
    bandeau(sections.size, EtatMateriel.ARCHIVES, ReperesMateriel.ARCHIVES, titre, archives, etat.archivesOuvertes(archives))
}

/** Le bandeau qui plie un type, ou les Archives : son nom et combien. */
@Composable
private fun Bandeau(titre: String, ouvert: Boolean, repere: String, plier: () -> Unit) = EnTeteDepliable(
    ouvert, stringResource(if (ouvert) R.string.avis_replier else R.string.avis_deplier), plier, Modifier.testTag(repere),
) { Libelle(titre, Modifier.weight(1f)) }

/** Ce qu'un geste engage, avant de partir. */
@Composable
private fun Confirmation(question: QuestionMateriel, fermer: () -> Unit, confirmer: () -> Unit) {
    val objet = question.objet
    val (titre, texte, verbe) = when (question) {
        is QuestionMateriel.Perdre -> Triple(
            R.string.materiel_introuvable,
            question.de?.let { stringResource(R.string.materiel_perdre_par, it.nom, objet.repere) } ?: stringResource(R.string.materiel_perdre_place, objet.repere),
            R.string.materiel_declarer_perdu,
        )
        is QuestionMateriel.Archiver -> Triple(R.string.geste_archiver, stringResource(R.string.materiel_archiver_question, objet.repere), R.string.geste_archiver)
        is QuestionMateriel.Supprimer ->
            Triple(R.string.espacecs_annonces_supprimer, stringResource(R.string.materiel_supprimer_question, objet.repere, objet.libelle), R.string.espacecs_supprimer)
    }
    ConfirmationDeGeste(
        stringResource(titre), texte, stringResource(verbe), ReperesMateriel.CONFIRMER, fermer,
        danger = question !is QuestionMateriel.Archiver, confirmer = confirmer,
    )
}

@Composable
private fun SqueletteMateriel() {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        repeat(3) {
            Carte {
                Nom(stringResource(R.string.materiel_squelette_repere))
                Note(stringResource(R.string.materiel_squelette_lieu))
            }
        }
    }
}
