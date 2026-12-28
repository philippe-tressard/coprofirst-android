// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.UserRead
import fr.coprofirst.app.commun.arrivee.ServiceMonArrivee
import fr.coprofirst.app.commun.arrivee.ServiceMonArriveeApi
import fr.coprofirst.app.commun.audience.QuestionMesure
import fr.coprofirst.app.commun.masquages.ReperesMasquage
import fr.coprofirst.app.commun.masquages.ServiceMasquages
import fr.coprofirst.app.commun.masquages.ServiceMasquagesApi
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.largeurDeLecture
import fr.coprofirst.app.commun.Apparence
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.GestesDeSortie
import fr.coprofirst.app.commun.LigneValeur
import fr.coprofirst.app.commun.PageHorsLigne
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.Roles
import fr.coprofirst.app.commun.Section
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.onglets.OngletsSurLeSite
import fr.coprofirst.app.navigation.ContexteDeMenu
import fr.coprofirst.app.session.Installation
import fr.coprofirst.app.session.audience.CheminDuSite

/** Plus › Profil : l'écran du registre (`RegistreDesMenus`). */
@Composable
fun EcranProfil(contexte: ContexteDeMenu) {
    val service = remember(contexte.session) { ServiceProfilApi(contexte.session) }
    // Personnes masquées (#282) : seulement si l'installation sert la modération.
    val masquages = remember(contexte.session) {
        ServiceMasquagesApi(contexte.session).takeIf { contexte.session.installation.sertLePlancher }
    }
    // Mes TV (#431) : à tout profil, si l'installation sert la TV du compte (contrat 2.18.0, au plancher depuis #447).
    val televisions = remember(contexte.session) {
        ServiceTelevisionsApi(contexte.session).takeIf { contexte.session.installation.sertLePlancher }
    }
    val arrivee = remember(contexte.session) { ServiceMonArriveeApi(contexte.session) }
    PageHorsLigne {
        EcranProfil(service, contexte.session.installation, contexte.sortie, contexte.apparence, { contexte.relireDroits() }, masquages, televisions, arrivee, contexte.questionMesure)
    }
}

/** Les formulaires du Profil, chacun dans sa feuille. */
private enum class Feuille { Identite, MotDePasse, DemandeModification, Preferences, Masquees, Televisions }

/**
 * Plus › Profil, comme l'iOS (`ProfilView`), dans l'ordre du site : la résidence et le
 * statut, l'arrivée ou l'achat (#737), les informations personnelles, la sécurité, la saisie d'une affaire, l'apparence,
 * « Ce que j'affiche », les droits RGPD, la demande de suppression du compte — puis tout en
 * bas les gestes de sortie.
 *
 * ⚠️ Divergence déclarée. Si le compte ne se lit pas, l'iOS garde « Apparence » ; ici
 * elle se range avec les sections du compte, sous la phrase d'erreur — seule la sortie
 * reste.
 */
@Composable
fun EcranProfil(
    service: ServiceProfil,
    installation: Installation,
    sortie: GestesDeSortie,
    apparence: Apparence,
    relireDroits: suspend () -> Unit = {},
    /** Les masquages (#282) ; `null` : l'installation ne les sert pas, l'entrée ne paraît pas. */
    masquages: ServiceMasquages? = null,
    /** Les TV du compte (#431) ; `null` : l'installation ne les sert pas, « Mes appareils » ne paraît pas. */
    televisions: ServiceTelevisions? = null,
    /** Son arrivée ou son achat (#737) ; `null` : la section ne paraît pas. */
    arrivee: ServiceMonArrivee? = null,
    /** La question de la mesure d'audience (#757) ; `null` : l'installation ne la pose pas, le refus d'avant. */
    question: QuestionMesure? = null,
) {
    var feuille by rememberSaveable { mutableStateOf<Feuille?>(null) }
    var phrase by remember { mutableStateOf<Phrase?>(null) }
    // La largeur de lecture sur une tablette (#69) : chaque rangée centrée, la page entière défile.
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Mise.marge),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "compte") {
            Box(Modifier.largeurDeLecture().fillMaxWidth()) {
                Chargement(charger = { service.moi() }, squelette = { SqueletteProfil(installation) }) { lu, recharger ->
                    var compte by remember(lu) { mutableStateOf(lu) }
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        SectionResidence(installation, compte) { feuille = Feuille.DemandeModification }
                        if (arrivee != null) SectionArrivee(arrivee, compte.statut) { phrase = Phrase.Texte(it) }
                        SectionIdentite(compte) { feuille = Feuille.Identite }
                        SectionSecurite(installation) { feuille = Feuille.MotDePasse }
                        SectionSaisieAffaire(compte, service, relireDroits) { compte = it }
                        SectionLangue(compte, service, relireDroits) { compte = it }
                        SectionApparence(apparence)
                        Section(null) {
                            LigneAction(stringResource(R.string.profil_preferences), ReperesPreferences.OUVRIR) { feuille = Feuille.Preferences }
                            // Ce que je ne veux plus voir (#282), comme l'iOS.
                            if (masquages != null) {
                                LigneAction(stringResource(R.string.masquage_titre_liste), ReperesMasquage.PROFIL) { feuille = Feuille.Masquees }
                            }
                        }
                        // Mes appareils › Mes TV (#431), comme l'iOS.
                        if (televisions != null) {
                            Section(stringResource(R.string.televisions_section)) {
                                LigneAction(stringResource(R.string.televisions_titre), ReperesTelevisions.PROFIL) { feuille = Feuille.Televisions }
                            }
                        }
                        SectionDroits(compte, installation, service, relireDroits, question) { compte = it }
                        SectionSuppressionCompte(service)
                    }
                    when (feuille) {
                        Feuille.Identite -> FormulaireIdentite(compte, service, fermer = { feuille = null }) { message ->
                            phrase = message
                            recharger()
                        }
                        Feuille.MotDePasse -> FormulaireMotDePasse(service) { feuille = null }
                        Feuille.DemandeModification -> FeuilleDemandeModification(service) { feuille = null }
                        Feuille.Preferences -> FeuillePreferences(compte, service, fermer = { feuille = null }) { compte = it }
                        Feuille.Masquees -> masquages?.let { FeuillePersonnesMasquees(it) { feuille = null } }
                        Feuille.Televisions -> televisions?.let { FeuilleMesTelevisions(it) { feuille = null } }
                        null -> Unit
                    }
                }
            }
        }
        // Toujours là, même si le compte ne se lit pas : on doit pouvoir sortir (iOS : hors du `if let compte`).
        item(key = "sortie") { Box(Modifier.largeurDeLecture().fillMaxWidth()) { SectionSortie(installation.nom, sortie) } }
    }
    AvisProfil(phrase) { phrase = null }
}

/** La place de l'écran pendant le chargement : la carte de la résidence, estompée par `Chargement`. */
@Composable
private fun SqueletteProfil(installation: Installation) {
    Column(Modifier.padding(vertical = Mise.marge)) {
        Section(stringResource(R.string.profil_residence)) {
            Text(installation.nom, style = MaterialTheme.typography.titleMedium)
            LigneValeur(stringResource(R.string.profil_profil_utilisateur), "—")
            LigneValeur(stringResource(R.string.profil_batiment), "—")
        }
    }
}

/** La résidence, puis « Résidence & statut » du site : profil d'utilisateur, bâtiment, état du compte, ancienneté. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionResidence(installation: Installation, compte: UserRead, demander: () -> Unit) {
    val couleurs = LocalCouleurs.current
    Section(stringResource(R.string.profil_residence)) {
        Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(installation.nom, style = MaterialTheme.typography.titleMedium, color = couleurs.text)
            compte.libelleLogement?.takeIf { it.isNotBlank() }?.let { logement ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Place, contentDescription = null, tint = couleurs.textMuted, modifier = Modifier.size(16.dp))
                    Text(logement, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
                }
            }
            // Le statut, puis les rôles mis en avant, comme l'iOS (`rolesAffiches`).
            val roles = Roles.affiches(compte.statut.value, compte.roles.orEmpty() + compte.role.value)
            if (roles.isNotEmpty()) {
                val annonce = stringResource(R.string.profil_roles, roles.joinToString(", ") { it.libelle })
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = annonce },
                ) {
                    roles.forEach { PastilleTeinte(it) }
                }
            }
        }
        HorizontalDivider(color = couleurs.border)
        LigneValeur(stringResource(R.string.profil_profil_utilisateur), Roles.statut(compte.statut.value).libelle)
        LigneValeur(stringResource(R.string.profil_batiment), compte.batimentNom ?: "—")
        LigneValeur(
            stringResource(R.string.profil_statut_compte),
            stringResource(if (compte.actif) R.string.profil_actif else R.string.profil_inactif),
        )
        LigneValeur(stringResource(R.string.profil_membre_depuis), FormatsDuSite.date(compte.creeLe.toInstant()))
        compte.derniereConnexion?.let {
            LigneValeur(stringResource(R.string.profil_derniere_connexion), FormatsDuSite.dateHeure(it.toInstant()))
        }
        LigneAction(stringResource(R.string.profil_demander_modification), ReperesProfil.DEMANDE_MODIFICATION, onClick = demander)
    }
}

@Composable
private fun SectionIdentite(compte: UserRead, modifier: () -> Unit) {
    val couleurs = LocalCouleurs.current
    Section(stringResource(R.string.profil_informations), note = stringResource(R.string.profil_photo_au_site)) {
        Column(Modifier.padding(vertical = 2.dp).semantics(mergeDescendants = true) {}) {
            Text(
                FormatsDuSite.nomServi(compte.nomAffiche),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = couleurs.text,
            )
            Text(compte.email, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted)
        }
        compte.telephone?.let { LigneValeur(stringResource(R.string.profil_telephone), it) }
        compte.societe?.let { LigneValeur(stringResource(R.string.profil_societe), it) }
        compte.fonction?.let { LigneValeur(stringResource(R.string.profil_fonction), it) }
        val geste = gesteEnLigne()
        LigneAction(stringResource(R.string.profil_modifier_informations), ReperesProfil.MODIFIER_IDENTITE, actif = geste.actif, modifier = geste.modifier, onClick = modifier)
    }
}

/**
 * Le mot de passe, puis « Passkeys » (#707), comme l'iOS, là où la résidence les offre : l'app n'en crée
 * pas, la ligne ouvre le Profil du site au navigateur — le seul endroit où Android laisse en créer une.
 */
@Composable
internal fun SectionSecurite(installation: Installation, modifier: () -> Unit) {
    val site = LocalUriHandler.current
    val profil = OngletsSurLeSite.lien(CheminDuSite.PROFIL, installation.url).takeIf { installation.offreLesPasskeys }
    Section(stringResource(R.string.profil_securite), note = profil?.let { stringResource(R.string.profil_passkeys_note) }) {
        LigneAction(stringResource(R.string.profil_modifier_mot_de_passe), ReperesProfil.MOT_DE_PASSE, onClick = modifier)
        profil?.let { lien ->
            LigneAction(stringResource(R.string.profil_passkeys), ReperesProfil.PASSKEYS) { site.openUri(lien) }
        }
    }
}

/** Les repères du Profil — les identifiants d'accessibilité de l'iOS, lus par le code et les tests (#536). */
object ReperesProfil {
    const val ARRIVEE_REPONDRE = "profil.arrivee.repondre"
    const val ARRIVEE_EFFACER = "profil.arrivee.effacer"
    const val ARRIVEE_EFFACER_CONFIRMER = "profil.arrivee.effacer.confirmer"
    const val DEMANDE_ENVOYER = "profil.demande.envoyer"
    const val MOT_DE_PASSE_MODIFIER = "profil.motDePasse.modifier"
    const val DROITS_REFUS = "profil.droits.refus"
    const val SUPPRESSION_INCONNUE = "profil.suppression.inconnue"
    const val DECONNECTER = "profil.deconnecter"
    const val DEMANDE_BATIMENT = "profil.demande.batiment"
    const val DEMANDE_MODIFICATION = "profil.demandeModification"
    const val DEMANDE_MOTIF = "profil.demande.motif"
    const val DEMANDE_STATUT = "profil.demande.statut"
    const val DROITS_EFFACER = "profil.droits.effacer"
    const val DROITS_EXPORTER = "profil.droits.exporter"
    const val DROITS_PARTAGER = "profil.droits.partager"
    const val DROITS_POLITIQUE = "profil.droits.politique"
    const val IDENTITE_EMAIL = "profil.identite.email"
    const val IDENTITE_ENREGISTRER = "profil.identite.enregistrer"
    const val IDENTITE_FONCTION = "profil.identite.fonction"
    const val IDENTITE_MOT_DE_PASSE = "profil.identite.motDePasse"
    const val IDENTITE_NOM = "profil.identite.nom"
    const val IDENTITE_PRENOM = "profil.identite.prenom"
    const val IDENTITE_SOCIETE = "profil.identite.societe"
    const val IDENTITE_TELEPHONE = "profil.identite.telephone"
    const val IDENTITE_TITRE = "profil.identite.titre"
    const val MASQUEES_OK = "masquees.ok"
    const val MODIFIER_IDENTITE = "profil.modifierIdentite"
    const val MOT_DE_PASSE = "profil.motDePasse"
    const val MOT_DE_PASSE_ACTUEL = "profil.motDePasse.actuel"
    const val MOT_DE_PASSE_CONFIRMATION = "profil.motDePasse.confirmation"
    const val MOT_DE_PASSE_NOUVEAU = "profil.motDePasse.nouveau"
    const val PASSKEYS = "profil.passkeys"
    const val OUBLIER_TOUT = "profil.oublierTout"
    const val FEUILLE_SUPPRESSION_CONFIRMER = "suppression.confirmer"
    const val SUPPRESSION_DEMANDER = "profil.suppression.demander"
    const val FEUILLE_SUPPRESSION_MOTIF = "suppression.motif"
    const val FEUILLE_SUPPRESSION_MOT_DE_PASSE = "suppression.motDePasse"
    const val SUPPRESSION_RETIRER = "profil.suppression.retirer"
    const val THEME = "profil.theme"
    fun theme(valeur: String) = "$THEME.$valeur"
}
