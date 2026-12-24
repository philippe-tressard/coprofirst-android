// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.Constat
import fr.coprofirst.api.modeles.PersonneLiee
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.Typo
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.Intertitre
import fr.coprofirst.app.commun.acces.nomDeLot
import fr.coprofirst.app.commun.annuaire.Coordonnees
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.constats.ListeDeConstats
import fr.coprofirst.app.commun.constats.lu
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.onglets.RenvoiAuSite
import fr.coprofirst.app.commun.onglets.blocDOnglet
import fr.coprofirst.app.commun.onglets.lignesDOnglet
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.commun.texte.nulSiVide
import fr.coprofirst.app.fonctions.monlot.Sourd
import fr.coprofirst.app.navigation.Destination
import java.time.Instant
import java.time.LocalDate

/** Où mènent les liens d'une fiche : une autre fiche, un dossier, une page de l'app, le site. */
internal class LiensDeFiche(
    val courante: FicheVisee,
    val fiche: (FicheVisee) -> Unit,
    val affaire: (Int) -> (() -> Unit)?,
    val ouvrir: (Destination) -> Boolean,
    val adresse: String,
    /** Les lots de ces fiches se nomment par leur porte ; sinon par le numéro de l'acte (`nomDeLot`, #692). */
    val lotsParLaPorte: Boolean,
) {
    /** Le nom servi d'un lot de la fiche, tel qu'il se lit ; vide, le tiret du site. */
    @Composable
    fun nomDuLot(servi: String?): String = if (servi.isNullOrBlank()) FormatsDuSite.nomServi(servi) else nomDeLot(servi, lotsParLaPorte)

    /** Le geste qui ouvre `visee` ; `null` : rien à ouvrir, ou la fiche qu'on lit déjà — un nom ne renvoie pas à lui-même. */
    fun vers(visee: FicheVisee?): (() -> Unit)? = visee?.takeIf { it != courante }?.let { { fiche(it) } }

    fun personne(id: Int?): FicheVisee? = id?.let { FicheVisee(TypeFiche.Personne, it) }

    /** Une personne NOMMÉE (`PersonneFiche.svelte`) : la fiche de son compte, sinon celle d'une personne sans compte (#674). */
    fun personne(nommee: PersonneLiee): FicheVisee? = personne(nommee.id) ?: viseeSansCompte(nommee.ficheSansCompte)
    fun lot(id: Int?): FicheVisee? = id?.let { FicheVisee(TypeFiche.Lot, it) }
}

/** La fiche à la référence servie (`fiche_sans_compte`) ; `null` : aucune, ou une installation plus ancienne. */
internal fun viseeSansCompte(reference: String?): FicheVisee? = reference?.nulSiVide()?.let { FicheVisee(TypeFiche.SansCompte, it) }

/** « ‹ Retour à la recherche » : la recherche telle qu'on l'a quittée. */
@Composable
internal fun RetourALaRecherche(revenir: () -> Unit) =
    TextButton(revenir, Modifier.testTag(ReperesFiches.RETOUR)) { Text(stringResource(R.string.fiches_retour)) }

/** L'en-tête d'une fiche (`CadreFiche.svelte`) : son titre, ce qui la situe, ses pastilles, et ce qui reste à vérifier. */
internal fun LazyListScope.enteteDeFiche(titre: @Composable () -> String, sousTitre: String?, aVerifier: Int, pastilles: @Composable () -> Unit) =
    blocDOnglet("titre") {
        val couleurs = LocalCouleurs.current
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(titre(), style = Typo.titre(), color = couleurs.text, modifier = Modifier.semantics { heading() })
            sousTitre?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted) }
            FlowCapsules {
                pastilles()
                if (aVerifier > 0) PastilleAVerifier(aVerifier)
            }
        }
    }

/**
 * Le titre d'une section, avec son compte s'il a un sens (« Baux (2) »).
 *
 * Divergence déclarée (définitive) : le site numérote ses sections et en donne le sommaire en tête ; sur un téléphone
 * la fiche est une colonne qu'on fait défiler, et le lecteur d'écran va de titre en titre.
 */
internal fun LazyListScope.titreDeSection(code: String, @StringRes titre: Int, compte: Int? = null) = blocDOnglet("section-$code") {
    val texte = stringResource(titre)
    Intertitre(
        compte?.let { stringResource(R.string.fiches_section_comptee, texte, FormatsDuSite.nombre(it)) } ?: texte,
        Modifier.testTag(ReperesFiches.section(code)),
    )
}

/** Les cartes d'une section, ou la phrase qui dit qu'elle est vide. */
internal fun <T> LazyListScope.cartesDeSection(code: String, liste: List<T>, @StringRes vide: Int, carte: @Composable (T) -> Unit) {
    if (liste.isEmpty()) blocDOnglet("vide-$code") { Sourd(stringResource(vide)) }
    lignesDOnglet(liste.withIndex().toList(), { "$code-${it.index}" }) {
        Box(Modifier.testTag(ReperesFiches.carte(code, it.index))) { carte(it.value) }
    }
}

/** La fin de chaque fiche : « À vérifier », la mention de confidentialité, et ce qui reste au site. */
internal fun LazyListScope.finDeFiche(aVerifier: List<Constat>, liens: LiensDeFiche) {
    titreDeSection("a-verifier", R.string.fiches_a_verifier, aVerifier.size)
    blocDOnglet("a-verifier") {
        if (aVerifier.isEmpty()) Sourd(stringResource(R.string.fiches_rien_a_verifier)) else Carte { ListeDeConstats(aVerifier.map { it.lu() }) }
    }
    blocDOnglet("pied") {
        Column {
            Sourd(
                stringResource(R.string.fiches_etablie_le, FormatsDuSite.date(Instant.now())) +
                    Separateur.point + stringResource(R.string.fiches_confidentielle),
            )
            // Divergence déclarée (définitive) : l'export en PDF et la copie du lien restent au site, l'app n'est qu'une lecture.
            RenvoiAuSite(stringResource(R.string.fiches_export_sur_le_site), liens.courante.auSite(liens.adresse), ReperesFiches.SITE)
        }
    }
}

/** Un texte qui ouvre quelque chose ; sans geste, le texte seul. */
@Composable
internal fun TexteQuiOuvre(
    texte: String,
    ouvrir: (() -> Unit)?,
    action: String,
    repere: String,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val couleurs = LocalCouleurs.current
    if (ouvrir == null) return Text(texte, style = style, color = couleurs.text)
    Text(
        texte,
        style = style,
        color = couleurs.primary,
        modifier = Modifier.cliquable(action, ouvrir).testTag(repere).heightIn(min = Mise.cible).wrapContentHeight(Alignment.CenterVertically),
    )
}

/** Le nom de ce qu'une fiche décrit, qui l'ouvre — sauf la fiche qu'on lit. */
@Composable
internal fun LienDeFiche(texte: String, visee: FicheVisee?, liens: LiensDeFiche, style: TextStyle = MaterialTheme.typography.bodyLarge) =
    TexteQuiOuvre(texte, liens.vers(visee), stringResource(R.string.fiches_ouvrir), visee?.let(ReperesFiches::vers).orEmpty(), style)

/**
 * Une personne qu'une fiche NOMME (`PersonneFiche.svelte`) : son nom, qui mène à sa fiche, qu'elle ait un compte ou non ;
 * « Sans compte » quand seuls un bail ou le fichier des lots la nomment ; ses coordonnées si on les demande. Un compte
 * technique arrive sans `id` ni `source` : son nom seul.
 */
@Composable
internal fun PersonneNommee(personne: PersonneLiee, liens: LiensDeFiche, coordonnees: Boolean = false) {
    Column {
        FlowCapsules(espace = 8.dp) {
            LienDeFiche(personne.nom, liens.personne(personne), liens)
            if (personne.id == null && !personne.source.isNullOrBlank()) PastilleSansCompte()
        }
        if (coordonnees) Coordonnees(personne.courriel, listOfNotNull(personne.telephone))
    }
}

/** Plusieurs personnes, l'une sous l'autre : les occupants d'un lot, ses copropriétaires. */
@Composable
internal fun PersonnesNommees(personnes: List<PersonneLiee>, liens: LiensDeFiche) =
    Column { personnes.forEach { PersonneNommee(it, liens) } }

/** « 01/03/2026 → 28/02/2027 » ; une fin qui manque se dit d'un tiret, comme le site. */
internal fun periode(debut: LocalDate, fin: LocalDate?): String = periode(FormatsDuSite.date(debut.toString()), fin)

/** La même, dont le début est déjà dit : « non renseignée → … » (coprofirst#3956). */
internal fun periode(debut: String, fin: LocalDate?): String = debut + Separateur.fleche + FormatsDuSite.date(fin?.toString())

/** Des morceaux servis, joints par « · », sans les vides ; `null` : rien à dire. */
internal fun jointsParPoint(vararg morceaux: String?): String? =
    morceaux.filterNot { it.isNullOrBlank() }.joinToString(Separateur.point).ifEmpty { null }
