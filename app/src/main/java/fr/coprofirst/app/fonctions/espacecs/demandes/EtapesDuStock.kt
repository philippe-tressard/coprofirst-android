// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs.demandes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.BadgeConnu
import fr.coprofirst.api.modeles.DemandeDetail
import fr.coprofirst.app.LocalCouleurs
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonDeCarte
import fr.coprofirst.app.commun.ChoixDansUneListe
import fr.coprofirst.app.commun.EncartAvertissement
import fr.coprofirst.app.commun.EnteteRequis
import fr.coprofirst.app.commun.FlowCapsules
import fr.coprofirst.app.commun.LigneACocher
import fr.coprofirst.app.commun.MotsDeListe
import fr.coprofirst.app.commun.Note
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.Pastille
import fr.coprofirst.app.commun.Precision
import fr.coprofirst.app.commun.acces.TypeAcces
import fr.coprofirst.app.commun.formats.FormatsDuSite
import fr.coprofirst.app.commun.texte.Separateur

/** Ce que l'ancien badge devient dans l'étape : `0` dans `choix`, il n'est pas dans la liste ; `null`, pas encore dit. */
private data class AnciensDits(
    val choix: Int?,
    val coches: List<Int> = emptyList(),
    val absents: Boolean = false,
    /** Marqué « Perdu » ici, et coupé là où il ouvre : les deux sont exigés, sinon il ouvrirait encore. */
    val marque: Boolean = false,
    val coupe: Boolean = false,
) {
    /** Un de plus que demandé chasse le premier. */
    fun cocher(id: Int, quantite: Int) =
        if (id in coches) copy(coches = coches - id) else copy(coches = coches.takeLast((quantite - 1).coerceAtLeast(0)) + id, absents = false)

    companion object {
        val Saver = listSaver<AnciensDits, Any?>(
            save = { listOf(it.choix, it.coches, it.absents, it.marque, it.coupe) },
            restore = {
                @Suppress("UNCHECKED_CAST")
                AnciensDits(it[0] as Int?, it[1] as List<Int>, it[2] as Boolean, it[3] as Boolean, it[4] as Boolean)
            },
        )
    }
}

/** Désactiver le badge perdu ou volé, ici et là où il ouvre ; deux badges demandés, deux anciens au plus (`EtapeAncien.svelte`). */
@Composable
internal fun EtapeAncien(geste: GesteDEtape, nomIci: String) {
    val demande = geste.demande
    val connus = demande.remplacables
    val plusieurs = demande.quantite > 1 && connus.size > 1
    var dits by rememberSaveable(stateSaver = AnciensDits.Saver) {
        mutableStateOf(AnciensDits(if (connus.isEmpty()) PAS_DANS_LA_LISTE else connus.singleOrNull()?.id))
    }
    val anciens = if (plusieurs) dits.coches else listOfNotNull(dits.choix?.takeIf { it != PAS_DANS_LA_LISTE })
    val aChoisir = if (plusieurs) dits.coches.isEmpty() && !dits.absents else dits.choix == null
    val vole = demande.raison == DemandeDetail.Raison.VOL
    when {
        plusieurs -> Column {
            EnteteRequis(stringResource(if (vole) R.string.demandes_badges_voles else R.string.demandes_badges_perdus), vide = aChoisir)
            connus.forEach { badge ->
                LigneACocher(badge.situe(), badge.id in dits.coches, Modifier.testTag(ReperesDemandes.ancien(badge.id))) { dits = dits.cocher(badge.id, demande.quantite) }
            }
            LigneACocher(stringResource(R.string.demandes_pas_dans_la_liste_plusieurs), dits.absents, Modifier.testTag(ReperesDemandes.ancien(PAS_DANS_LA_LISTE))) {
                dits = dits.copy(absents = it, coches = if (it) emptyList() else dits.coches)
            }
            Precision(stringResource(R.string.demandes_ouvrent_encore))
        }
        connus.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val libelle = stringResource(if (vole) R.string.demandes_badge_vole else R.string.demandes_badge_perdu)
            ChoixDansUneListe(
                libelle, connus.map { OptionDeListe(it.id, it.situe()) } + OptionDeListe(PAS_DANS_LA_LISTE, stringResource(R.string.demandes_pas_dans_la_liste)),
                dits.choix, ReperesDemandes.geste("ancien.choix"),
                MotsDeListe(
                    stringResource(R.string.demandes_choisir_badge), stringResource(R.string.raccourci_rechercher),
                    stringResource(R.string.espacecs_badges_aucun_resultat), ReperesDemandes.RECHERCHE, ReperesDemandes::ancien,
                ),
            ) { dits = dits.copy(choix = it) }
            Precision(stringResource(R.string.demandes_ouvre_encore))
        }
        else -> Precision(stringResource(R.string.demandes_aucun_de_ce_type))
    }
    Column {
        if (anciens.isNotEmpty()) {
            val marquer = if (anciens.size > 1) R.string.demandes_marquer_perdus else R.string.demandes_marquer_perdu
            LigneACocher(stringResource(marquer, nomIci), dits.marque, Modifier.testTag(ReperesDemandes.geste("ancien.marque"))) { dits = dits.copy(marque = it) }
        }
        val coupe = when {
            demande.site.isNotBlank() -> stringResource(R.string.demandes_desactive_dans, demande.site)
            demande.deVigik -> stringResource(R.string.demandes_desactive_lecteur)
            else -> stringResource(R.string.demandes_desactivee_site)
        }
        LigneACocher(coupe, dits.coupe, Modifier.testTag(ReperesDemandes.geste("ancien.coupe"))) { dits = dits.copy(coupe = it) }
    }
    geste.Pied(
        "ancien.valider", stringResource(if (plusieurs) R.string.demandes_anciens_desactives else R.string.demandes_ancien_desactive),
        actif = !aChoisir && dits.coupe && (anciens.isEmpty() || dits.marque),
    ) { repere ->
        val annonce = if (demande.quantite > 1) R.string.demandes_fait_anciens else R.string.demandes_fait_ancien
        geste.jouer(repere, { getString(annonce) }) { desactiver(demande.id, anciens) }
    }
}

private const val PAS_DANS_LA_LISTE = 0

/** « V-2101 — Appartement 214 (Actif) ». */
private fun BadgeConnu.situe() = listOfNotNull(code, lot?.takeIf { it.isNotBlank() }).joinToString(Separateur.tiret) + " ($statutLibelle)"

internal val DemandeDetail.deVigik: Boolean get() = type == TypeAcces.Vigik.code

private val ChoixDeCodesSaver = listSaver<ChoixDeCodes, Any>(
    save = { listOf(it.quantite, it.choisis, it.autre) },
    restore = {
        @Suppress("UNCHECKED_CAST")
        ChoixDeCodes(it[0] as Int, it[1] as List<String>, it[2] as String)
    },
)

/** Prendre dans le stock : les codes libres, les plus anciens d'abord, ou un code qui n'y est pas, reçu aujourd'hui (`EtapeStock.svelte`). */
@Composable
internal fun EtapeStock(geste: GesteDEtape) {
    val demande = geste.demande
    var choix by rememberSaveable(stateSaver = ChoixDeCodesSaver) { mutableStateOf(ChoixDeCodes.de(demande)) }
    var tout by rememberSaveable { mutableStateOf(false) }
    if (demande.disponibles.isEmpty()) {
        RienEnStock(geste)
    } else {
        val n = demande.disponibles.size
        Precision(pluralStringResource(R.plurals.demandes_disponibles, n, demande.stockLibelle, FormatsDuSite.nombre(n)))
        val visibles = if (tout) demande.disponibles else demande.disponibles.take(CODES_MONTRES)
        val enStock = stringResource(R.string.demandes_codes_en_stock)
        FlowCapsules(Modifier.semantics { contentDescription = enStock }, espace = 8.dp) {
            visibles.forEach { code -> Pastille(code, code in choix.choisis, Modifier.testTag(ReperesDemandes.code(code))) { choix = choix.basculer(code) } }
            val reste = n - visibles.size
            if (reste > 0) {
                Pastille(pluralStringResource(R.plurals.demandes_voir_autres, reste, FormatsDuSite.nombre(reste)), retenue = false, Modifier.testTag(ReperesDemandes.geste("codes.tous"))) { tout = true }
            }
        }
    }
    OutlinedTextField(
        value = choix.autre,
        onValueChange = { choix = choix.ecrire(it) },
        label = { Text(stringResource(R.string.demandes_code_libre)) },
        placeholder = { Text(if (demande.deVigik) CODE_VIGIK else CODE_TELECOMMANDE) },
        supportingText = if (demande.quantite > 1) ({ Text(stringResource(R.string.demandes_codes_virgule)) }) else null,
        keyboardOptions = CLAVIER_DE_CODES,
        singleLine = demande.quantite == 1,
        modifier = Modifier.fillMaxWidth().testTag(ReperesDemandes.geste("code.autre")),
    )
    val codes = choix.retenus
    val verbe = when {
        choix.complet -> stringResource(R.string.demandes_prendre, codes.joinToString(", "))
        demande.quantite == 1 -> stringResource(R.string.demandes_choisir_un_code)
        else -> stringResource(R.string.demandes_choisir_codes, FormatsDuSite.nombre(demande.quantite))
    }
    geste.Pied("codes.valider", verbe, actif = choix.complet) { repere ->
        geste.jouer(repere, { getString(R.string.demandes_fait_stock, codes.joinToString(", ")) }) { prendre(demande.id, codes) }
    }
}

/** Au-delà, un bouton montre la suite : on prend presque toujours le plus ancien. */
private const val CODES_MONTRES = 6

@Composable
private fun RienEnStock(geste: GesteDEtape) = EncartAvertissement {
    val demande = geste.demande
    val couleur = LocalCouleurs.current.warningTexte
    val titre = if (demande.stockCompte) R.string.demandes_rien_en_stock else R.string.demandes_stock_a_initialiser
    Note(stringResource(titre, demande.stockLibelle), couleur = couleur, fort = true)
    Note(stringResource(R.string.demandes_attend_depuis, FormatsDuSite.date(demande.creeLe.toInstant())), couleur = couleur)
    if (typeDEntree(demande.type) != null) BoutonDeCarte(
        if (demande.deVigik) R.string.demandes_recu_vigik else R.string.demandes_recu_telecommandes, Modifier.testTag(ReperesDemandes.geste("recu")),
    ) { geste.gestes.ouvrirAjout(demande.type) }
}
