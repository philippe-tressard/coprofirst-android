// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.CodeEcarteOut
import fr.coprofirst.api.modeles.EntreeIn
import fr.coprofirst.api.modeles.EntreeLueOut
import fr.coprofirst.api.modeles.LigneStockOut
import fr.coprofirst.api.modeles.StockOut
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonsFeuille
import fr.coprofirst.app.commun.ConfirmationDAbandon
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.FeuilleDeSaisie
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.phrase
import fr.coprofirst.app.commun.rememberEtatDeFeuille
import fr.coprofirst.app.session.ErreurService
import kotlinx.coroutines.delay

/** Laisser finir le mot avant de demander au serveur. */
private const val ATTENTE_MS = 400L

/** Ce que le serveur dit des codes écrits, et pourquoi il n'a pas pu le dire. */
private data class Verification(val lues: List<EntreeLueOut> = emptyList(), val echec: ErreurService? = null)

/**
 * Mettre des badges en stock (`AjoutStock.svelte`, #812) : une case par stock, un code par ligne ; le même écran l'initialise et y
 * ajoute une commande reçue. Chaque code se vérifie pendant la saisie : écrit deux fois, déjà en stock ou au nom de quelqu'un, il est
 * laissé de côté, et l'écran le dit avant d'enregistrer. À l'initialisation, une case laissée vide note « 0 » : un compte, pas un oubli.
 * `type` : celui que la demande attend ; `""`, tous.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeuilleAjoutStock(stock: StockOut, type: String, gestes: GestesDemandes) {
    val cases = remember(stock, type) { CasesDeStock(stock, type) }
    // Une valeur par case, dans l'ordre servi : la feuille garde le stock sur lequel elle s'est ouverte.
    var textes by rememberSaveable(type) { mutableStateOf(cases.montrees.map { "" }) }
    var abandon by rememberSaveable { mutableStateOf(false) }
    val ecrits = cases.montrees.mapIndexedNotNull { rang, ligne -> ligne.entree(textes.getOrElse(rang) { "" })?.takeIf { decouperCodes(it.codes.orEmpty()).isNotEmpty() } }
    val verification = verifier(gestes.service, ecrits)
    val ecartes = verification.lues.sumOf { it.ecartes.size }
    val retenus = (ecrits.sumOf { decouperCodes(it.codes.orEmpty()).size } - ecartes).coerceAtLeast(0)
    val annuler = { if (textes.any { it.isNotBlank() }) abandon = true else gestes.fermerAjout() }
    val envoi = gestes.envoiDeFeuille
    FeuilleDeSaisie(
        envoi, rememberEtatDeFeuille(envoi.enCours, retenue = textes.any { it.isNotBlank() }),
        stringResource(if (cases.initiale) R.string.stock_initialiser else R.string.stock_ajouter_titre), annuler,
    ) {
        Precision(stringResource(R.string.stock_saisie_aide))
        cases.montrees.forEachIndexed { rang, ligne ->
            val lue = verification.lues.firstOrNull { cleDeStock(it.type, it.batimentId) == ligne.cle }
            CaseDeStock(ligne, textes.getOrElse(rang) { "" }, lue?.ecartes.orEmpty()) { ecrit ->
                textes = cases.montrees.indices.map { if (it == rang) ecrit else textes.getOrElse(it) { "" } }
            }
        }
        val vides = cases.montrees.filterIndexed { rang, _ -> cases.initiale && decouperCodes(textes.getOrElse(rang) { "" }).isEmpty() }
        Bilan(retenus, ecartes, vides)
        verification.echec?.let {
            EncartAvertissement {
                val couleur = LocalCouleurs.current.warningTexte
                Note(stringResource(R.string.stock_non_verifies), couleur = couleur, fort = true)
                Note(it.phrase(), couleur = couleur)
            }
        }
        BoutonsFeuille(envoi.enCours, ReperesDemandes.STOCK_ENREGISTRER, annuler, actif = retenus > 0 || cases.initiale) {
            val partent = if (cases.initiale) cases.montrees.mapIndexedNotNull { rang, ligne -> ligne.entree(textes.getOrElse(rang) { "" }) } else ecrits
            envoi.lancer(effacer = true) { gestes.ajouter(partent) }
        }
    }
    if (abandon) {
        ConfirmationDAbandon(stringResource(R.string.materiel_abandonner_titre), ReperesDemandes.STOCK_ABANDONNER, { abandon = false }, gestes::fermerAjout)
    }
}

/** `null` : un type que l'app ne sait pas entrer ; `CasesDeStock` ne le montre pas. */
private fun LigneStockOut.entree(codes: String): EntreeIn? = typeDEntree(type)?.let { EntreeIn(it, batimentId, codes) }

/** Demandé après une pause dans la saisie ; un code de plus, et la réponse en route ne compte plus. */
@Composable
private fun verifier(service: ServiceDemandes, ecrits: List<EntreeIn>): Verification {
    var verification by remember { mutableStateOf(Verification()) }
    LaunchedEffect(ecrits) {
        if (ecrits.isEmpty()) {
            verification = Verification()
            return@LaunchedEffect
        }
        delay(ATTENTE_MS)
        verification = try {
            Verification(service.verifier(ecrits).entrees)
        } catch (echec: ErreurService) {
            verification.copy(echec = echec)
        }
    }
    return verification
}

@Composable
private fun CaseDeStock(ligne: LigneStockOut, texte: String, ecartes: List<CodeEcarteOut>, ecrire: (String) -> Unit) {
    val n = decouperCodes(texte).size
    val aide = when {
        n > 0 -> pluralStringResource(R.plurals.stock_codes, n, FormatsDuSite.nombre(n))
        ligne.nombre > 0 -> stringResource(R.string.stock_dans_la_liste, FormatsDuSite.nombre(ligne.nombre))
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = texte,
            onValueChange = ecrire,
            label = { Text(ligne.libelle) },
            placeholder = { Text(if (ligne.type == TypeAcces.Vigik.code) CODE_VIGIK else CODE_TELECOMMANDE) },
            supportingText = aide?.let { { Text(it) } },
            minLines = 2,
            keyboardOptions = CLAVIER_DE_CODES,
            modifier = Modifier.fillMaxWidth().testTag(ReperesDemandes.stockCase(ligne.cle)),
        )
        ecartes.forEach { Note(it.dit(), couleur = LocalCouleurs.current.warningTexte) }
    }
}

/** Ce que l'écran dit d'un code laissé de côté (`phraseEcart`) : `precision` nomme qui, quelle case ou quel statut. */
@Composable
private fun CodeEcarteOut.dit(): String {
    val precision = precision.orEmpty()
    return when (motif) {
        CodeEcarteOut.Motif.DOUBLE -> stringResource(R.string.stock_ecart_double, code)
        CodeEcarteOut.Motif.EN_STOCK -> stringResource(R.string.stock_ecart_en_stock, code)
        CodeEcarteOut.Motif.HORS_SERVICE -> stringResource(R.string.stock_ecart_hors_service, code, precision)
        CodeEcarteOut.Motif.AUTRE_CASE -> stringResource(R.string.stock_ecart_autre_case, code, precision)
        CodeEcarteOut.Motif.ATTRIBUE, CodeEcarteOut.Motif.UNKNOWN_DEFAULT_OPEN_API ->
            if (precision.isBlank()) stringResource(R.string.stock_ecart_attribue, code) else stringResource(R.string.stock_ecart_au_nom, code, precision)
    }
}

/** Ce qui entrera, ce qui sera laissé de côté, et ce qu'on ne compte pas. */
@Composable
private fun Bilan(retenus: Int, ecartes: Int, vides: List<LigneStockOut>) = Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
    if (retenus > 0) Precision(pluralStringResource(R.plurals.stock_entreront, retenus, FormatsDuSite.nombre(retenus)))
    if (ecartes > 0) Precision(pluralStringResource(R.plurals.stock_ecartes, ecartes, FormatsDuSite.nombre(ecartes)))
    if (vides.isNotEmpty()) Precision(stringResource(R.string.stock_rien_pour, vides.joinToString(" ; ") { it.libelle }))
}
