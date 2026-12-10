// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.profil

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.charte.Mise
import fr.coprofirst.app.commun.AvisDuGeste
import fr.coprofirst.app.commun.Carte
import fr.coprofirst.app.commun.Chargement
import fr.coprofirst.app.commun.MessageErreur
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.gesteEnLigne
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService
import java.time.Instant
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Les pièces d'un appareil qu'on APPAIRE par le code court qu'il affiche — la TV du compte
 * (Profil › Mes TV, #431), comme le site (`MesTelevisions.svelte`) : le code, la carte avec sa
 * dernière lecture, le retrait confirmé en rouge, la relecture après appairage. Nées partagées
 * avec l'écran du hall (#283), retiré le 01/12/2026 (#437) : leur seul usage est ici.
 */

/** Le code court d'appairage (`appairage` du serveur, que le site lit aussi). */
object CodeCourt {
    /**
     * Sa longueur (`LONGUEUR_CODE` du serveur et du site).
     * ⚠️ Divergence déclarée : elle n'est pas publiée avec la release (le contrat ne borne
     * `code_court` qu'à 32) ; écrite ici comme l'iOS, le serveur refuse un code faux de toute façon.
     */
    const val LONGUEUR = 8

    /** Les lettres du code tel que l'appareil l'affiche (`BCDF-GHJK`) : tiret, espaces et casse libres — le serveur normalise de nouveau. */
    fun lettres(code: String): String = code.uppercase().filter { it in 'A'..'Z' }
}

/** Le champ du code court : en capitales, à chasse fixe, sans correction. */
@Composable
internal fun ChampCodeCourt(code: String, changer: (String) -> Unit, repere: String) {
    OutlinedTextField(
        code, changer,
        Modifier.fillMaxWidth().testTag(repere),
        placeholder = { Text(stringResource(R.string.televisions_code_exemple)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
    )
}

/** Le champ du nom de l'appareil, à `max` caractères au plus (`nom` du contrat). */
@Composable
internal fun ChampNomAppareil(nom: String, changer: (String) -> Unit, @StringRes exemple: Int, repere: String, max: Int = Int.MAX_VALUE) {
    OutlinedTextField(
        nom, { changer(it.take(max)) },
        Modifier.fillMaxWidth().testTag(repere),
        placeholder = { Text(stringResource(exemple)) },
        singleLine = true,
    )
}

/**
 * La liste se relit quand l'appareil a eu le temps de venir chercher son accès (il interroge
 * toutes les 5 s, `RELECTURE_APRES_APPAIRAGE_MS` du site). Rend la clé de relecture, et le geste
 * à appeler à chaque appairage confirmé.
 */
@Composable
internal fun rememberRelectureApresAppairage(): Pair<Int, () -> Unit> {
    var appairages by remember { mutableIntStateOf(0) }
    var relectures by remember { mutableIntStateOf(0) }
    LaunchedEffect(appairages) {
        if (appairages > 0) {
            delay(RELECTURE_APRES_APPAIRAGE)
            relectures++
        }
    }
    return relectures to { appairages++ }
}

/** Le temps qu'un appareil met à venir chercher son accès, puis la liste se relit une fois. */
private val RELECTURE_APRES_APPAIRAGE = 8.seconds

/**
 * Un appareil appairé : son nom, ses pastilles, sa dernière lecture et sa date d'appairage
 * (`appaireLe`, au genre de l'appareil), puis « Retirer » en rouge.
 */
@Composable
internal fun CarteAppareil(
    nom: String,
    vuLe: Instant?,
    creeLe: Instant,
    @StringRes appaireLe: Int,
    @StringRes retirerLibelle: Int,
    repere: String,
    repereRetirer: String,
    retirer: () -> Unit,
    pastilles: @Composable RowScope.() -> Unit = {},
) {
    val c = LocalCouleurs.current
    val lu = vuLe?.let { stringResource(R.string.televisions_derniere_lecture, FormatsDuSite.dateHeure(it)) }
        ?: stringResource(R.string.televisions_aucune_lecture)
    Carte(Modifier.testTag(repere)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("📺 $nom", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = pastilles)
                Text(
                    lu + Separateur.point + stringResource(appaireLe, FormatsDuSite.dateCourte(creeLe)),
                    style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                )
            }
            val geste = gesteEnLigne()
            val libelle = stringResource(retirerLibelle, nom)
            TextButton(
                onClick = retirer,
                enabled = geste.actif,
                modifier = geste.modifier.heightIn(min = Mise.cible).semantics { contentDescription = libelle }.testTag(repereRetirer),
            ) { Text(stringResource(R.string.televisions_retirer), color = if (geste.actif) c.danger else c.textMuted) }
        }
    }
}

/**
 * La liste des appareils et ses trois états (`Chargement` : jamais un « aucun » qui prendrait un
 * échec pour une absence), puis le retrait confirmé : l'avis `retire` sur un succès, la phrase du
 * serveur au-dessus de la liste sur un refus. `cle` : sa valeur change, la liste se relit.
 */
@Composable
internal fun <T> ListeDesAppareils(
    charger: suspend () -> List<T>,
    cle: Any,
    squelette: String,
    avis: AvisDuGeste,
    vide: @Composable () -> Unit,
    retrait: RetraitAppareil<T>,
    carte: @Composable (T, retirer: () -> Unit) -> Unit,
) {
    val portee = rememberCoroutineScope()
    var erreur by remember { mutableStateOf<ErreurService?>(null) }
    var aRetirer by remember { mutableStateOf<T?>(null) }
    Chargement(charger = charger, cle = cle, squelette = { SqueletteAppareils(squelette) }) { appareils, recharger ->
        Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
            erreur?.let { MessageErreur(it) }
            if (appareils.isEmpty()) vide()
            appareils.forEach { appareil -> carte(appareil) { aRetirer = appareil } }
        }
        aRetirer?.let { appareil ->
            ConfirmationRetrait(retrait.titre, retrait.message(appareil), retrait.repere, annuler = { aRetirer = null }) {
                aRetirer = null
                erreur = null
                portee.launch {
                    try {
                        retrait.retirer(appareil)
                        avis.dire(retrait.retire)
                        recharger()
                    } catch (e: ErreurService) {
                        erreur = e
                    }
                }
            }
        }
    }
}

/** Le retrait d'un appareil : sa question, sa conséquence, le repère de « Retirer », l'envoi et l'avis du succès. */
internal class RetraitAppareil<T>(
    val titre: String,
    val message: (T) -> String,
    val repere: String,
    val retire: String,
    val retirer: suspend (T) -> Unit,
)

/** Le squelette d'une liste d'appareils, estompé par `Chargement`. */
@Composable
private fun SqueletteAppareils(nom: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Mise.ecart)) {
        repeat(2) {
            Carte {
                Text("📺 $nom", style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.televisions_derniere_lecture, FormatsDuSite.dateHeure(EXEMPLE_LECTURE)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Une date d'exemple, le 18 novembre 2026 à 08:42 (Paris), mise en forme dans la langue de l'interface. */
private val EXEMPLE_LECTURE = Instant.parse("2026-11-18T07:42:00Z")

/** Le retrait confirmé : la question, sa conséquence, « Retirer » en rouge et « Annuler ». */
@Composable
private fun ConfirmationRetrait(titre: String, message: String, repere: String, annuler: () -> Unit, confirmer: () -> Unit) {
    AlertDialog(
        onDismissRequest = annuler,
        title = { Text(titre) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = confirmer, modifier = Modifier.testTag(repere)) {
                Text(stringResource(R.string.televisions_retirer), color = LocalCouleurs.current.danger)
            }
        },
        dismissButton = { TextButton(onClick = annuler) { Text(stringResource(R.string.espacecs_annuler)) } },
    )
}
