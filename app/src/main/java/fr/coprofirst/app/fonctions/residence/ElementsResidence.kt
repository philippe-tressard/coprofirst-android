// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.residence

import androidx.compose.material3.HorizontalDivider
import fr.coprofirst.app.commun.EnTeteQuiSeMontre
import fr.coprofirst.app.commun.pieces.Ouverture
import fr.coprofirst.app.commun.pieces.documentChoisi
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.Icon
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.charte.Typo
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Libelle
import fr.coprofirst.app.commun.PastilleTeinte
import fr.coprofirst.app.commun.cliquable
import fr.coprofirst.app.commun.formats.FormatsDuSite
import java.time.Instant

// Les pièces que la Fiche, le Carnet et le Règlement partagent, comme l'iOS
// (`ElementsResidence`) : la gouttière d'une carte, l'en-tête de rubrique, une capsule
// neutre, la liste des annexes.

/** La nature d'une carte : son pictogramme et l'abrégé du site (`Gouttiere.svelte`). */
enum class Nature(val icone: ImageVector, @param:StringRes val abrege: Int) {
    Plan(Icons.Outlined.Layers, R.string.residence_nature_plan),
    Reglement(Icons.AutoMirrored.Outlined.MenuBook, R.string.residence_nature_reglement),
    Assemblee(Icons.Outlined.Groups, R.string.residence_nature_ag),
    Diagnostic(Icons.Outlined.MonitorHeart, R.string.residence_nature_diagnostic),
    Regle(Icons.AutoMirrored.Outlined.Assignment, R.string.residence_nature_reglement),
    Contrat(Icons.Outlined.Description, R.string.residence_nature_contrat),
    Intervention(Icons.Outlined.Build, R.string.residence_nature_intervention),
    Affaire(Icons.Outlined.Construction, R.string.residence_nature_affaire),

    /** Une origine servie que l'app ne connaît pas encore (#446) : ni affaire ni contrat, rien d'affirmé. */
    Autre(Icons.AutoMirrored.Outlined.Article, R.string.residence_nature_autre),
    ;

    companion object {
        /**
         * Où mène une entrée du carnet (`ORIGINES` du site). Une origine que l'app ne connaît pas
         * (#424) n'est pas rangée en affaire : « AUTRE », et son lien s'ouvre sur le site (#446).
         */
        fun duCarnet(origine: String) = when (origine) {
            "contrat" -> Contrat
            "intervention" -> Intervention
            "affaire" -> Affaire
            else -> Autre
        }
    }
}

/** La colonne en taille ordinaire : « 28 sept. 26 », la date la plus large, y tient (#719). */
private val LARGEUR_GOUTTIERE = 64.dp

/** Elle suit la taille du texte jusque-là ; au-delà, elle prendrait la place du titre, et ses mots se réduisent. */
private const val GROSSISSEMENT_GOUTTIERE = 1.3f

/**
 * La gouttière d'une carte : la date de l'acte sur UNE ligne, l'année sur deux chiffres (`Gouttiere.svelte`,
 * coprofirst#4088), puis la nature. Au lecteur d'écran, elle se dit par sa date entière seule.
 */
@Composable
fun Gouttiere(nature: Nature, date: Instant? = null, mention: String? = null) {
    val couleurs = LocalCouleurs.current
    val largeur = LARGEUR_GOUTTIERE * LocalDensity.current.fontScale.coerceIn(1f, GROSSISSEMENT_GOUTTIERE)
    val dite = listOfNotNull(date?.let(FormatsDuSite::date), mention).joinToString(", ")
    Column(
        Modifier.width(largeur).clearAndSetSemantics { if (dite.isNotEmpty()) contentDescription = dite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (date != null) SurUneLigne(FormatsDuSite.dateCompacte(date), Modifier.padding(bottom = 4.dp))
        Icon(nature.icone, contentDescription = null, tint = couleurs.textMuted, modifier = Modifier.size(18.dp))
        SurUneLigne(stringResource(nature.abrege), poids = FontWeight.SemiBold)
        // Sous la nature, ce que le site y dit encore (« À venir » d'un contrat, #220).
        mention?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = couleurs.primary, textAlign = TextAlign.Center) }
    }
}

/**
 * Un texte de la colonne, toujours sur UNE ligne : en grand texte, il se réduit plutôt que de se couper au
 * milieu du mot (« MEETI / NG », « CONTR / . », mesuré à 1,3 sur l'émulateur, #481).
 */
@Composable
private fun SurUneLigne(texte: String, modifier: Modifier = Modifier, poids: FontWeight? = null) {
    val style = MaterialTheme.typography.labelSmall
    Text(
        texte, modifier, style = style, fontWeight = poids, color = LocalCouleurs.current.textMuted,
        maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = style.fontSize),
    )
}

/** Une carte de rubrique : la gouttière à gauche, le contenu à droite. */
@Composable
fun CarteAGouttiere(
    nature: Nature,
    modifier: Modifier = Modifier,
    date: Instant? = null,
    ouvrir: (() -> Unit)? = null,
    action: String? = null,
    mention: String? = null,
    contenu: @Composable ColumnScope.() -> Unit,
) {
    Carte(modifier, ouvrir = ouvrir, action = action) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Gouttiere(nature, date, mention)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), content = contenu)
        }
    }
}

/** L'en-tête d'une rubrique, en serif de la charte, dit comme un en-tête. */
@Composable
fun EnTeteRubrique(titre: String, modifier: Modifier = Modifier) =
    Text(titre, modifier.fillMaxWidth().semantics { heading() }, style = Typo.titre(MaterialTheme.typography.titleLarge), color = LocalCouleurs.current.text)

/**
 * Le bandeau d'une rubrique (#840, `SectionRepliee.svelte`) : son titre et son compte, puis ce qui se lit sans déplier —
 * `precision` (« Le plus récent : … », « Chargement impossible ») et `alerte`. Ouvert, son contenu dessous. L'écran n'en ouvre
 * qu'un (`EtatAccordeon`). `compte` à `null` : la rubrique n'a pas pu se lire, le bandeau ne dit pas « 0 ».
 */
@Composable
fun RubriquePliable(
    titre: String,
    compte: Int?,
    ouvert: Boolean,
    basculer: () -> Unit,
    repere: String,
    modifier: Modifier = Modifier,
    precision: String? = null,
    alerte: String? = null,
    contenu: @Composable () -> Unit,
) {
    val couleurs = LocalCouleurs.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        EnTeteQuiSeMontre(ouvert, stringResource(if (ouvert) R.string.avis_replier else R.string.avis_deplier), basculer, repere) {
            Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EnTeteRubrique(titre, Modifier.weight(1f).alignByBaseline())
                compte?.let { Text(FormatsDuSite.nombre(it), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted) }
            }
            precision?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = couleurs.textMuted) }
            alerte?.let { PastilleTeinte("⚠️ $it", BADGE_ALERTE, compacte = true) }
        }
        if (ouvert) contenu()
        HorizontalDivider(color = couleurs.border)
    }
}

/** Une liste vide, dite par la phrase du site. */
@Composable
fun RubriqueVide(texte: String) {
    Text(texte, style = MaterialTheme.typography.bodyMedium, color = LocalCouleurs.current.textMuted)
}

/** Une capsule qui DÉCRIT (bâtiment, année, fréquence, numéro) : grise, elle ne signale pas — `badge-gray`. */
@Composable
fun PastilleNeutre(libelle: String) = PastilleTeinte(libelle, BADGE_NEUTRE, compacte = true)

/** La classe neutre du site, et celle de l'alerte. */
const val BADGE_NEUTRE = "badge-gray"
const val BADGE_ALERTE = "badge-orange"

/** Les annexes d'une fiche : chacune s'ouvre dans la visionneuse de l'écran (#274). */
@Composable
fun ListeAnnexes(annexes: List<DocumentResidence>, ouvrir: (DocumentResidence) -> Unit) {
    if (annexes.isEmpty()) return
    val couleurs = LocalCouleurs.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Libelle(stringResource(R.string.residence_annexes))
        annexes.forEach { annexe ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = Mise.cible).documentChoisi(Ouverture.cleDocument(annexe.id))
                    .cliquable(stringResource(R.string.residence_ouvrir_document)) { ouvrir(annexe) },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AttachFile, contentDescription = null, tint = couleurs.primary, modifier = Modifier.size(18.dp))
                Text(annexe.titre, style = MaterialTheme.typography.bodyMedium, color = couleurs.primary)
            }
        }
    }
}
