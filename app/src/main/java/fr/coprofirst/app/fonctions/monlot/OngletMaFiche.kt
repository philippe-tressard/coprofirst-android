// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.monlot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.coprofirst.api.modeles.MaFiche
import fr.coprofirst.api.routes.MaFicheApi
import fr.coprofirst.app.R
import fr.coprofirst.app.commun.BoutonContour
import fr.coprofirst.app.commun.onglets.ListeDOnglet
import fr.coprofirst.app.commun.onglets.chargementDOnglet
import fr.coprofirst.app.commun.pieces.AvisOuverture
import fr.coprofirst.app.commun.pieces.FichierProtege
import fr.coprofirst.app.commun.pieces.Ouverture
import fr.coprofirst.app.commun.pieces.Visionneuse
import fr.coprofirst.app.commun.pieces.rememberOuverture
import fr.coprofirst.app.commun.rememberChargement
import fr.coprofirst.app.fonctions.espacecs.FicheVisee
import fr.coprofirst.app.fonctions.espacecs.LiensDeFiche
import fr.coprofirst.app.fonctions.espacecs.TypeFiche
import fr.coprofirst.app.fonctions.espacecs.lienAffaire
import fr.coprofirst.app.fonctions.espacecs.maFiche
import fr.coprofirst.app.navigation.Destination
import fr.coprofirst.app.session.SessionOuverte
import okhttp3.Call
import java.io.File

/**
 * La fiche du compte connecté (coprofirst#4026, #696), et de lui seul : ni la lecture ni le PDF ne prennent d'identifiant.
 * Elle n'existe que là où l'installation la sert (`ServiceMonLot.maFiche`).
 */
class ServiceMaFiche(private val session: SessionOuverte) {
    /** GET /ma-fiche. */
    suspend fun lire(): MaFiche = session.appeler { b, c -> MaFicheApi(b, c).getMaFiche() }

    /** GET /ma-fiche/pdf, établi à la demande, dans la langue de l'interface ; le serveur en borne le nombre (429, dit tel quel). */
    fun exporter(ouverture: Ouverture, titre: String) = ouverture.fichier("fiche", "moi", NOM_DU_PDF, NOM_DU_PDF, titre, ::pdf)

    /** Le client généré type ce PDF en JSON, comme le logo : l'adresse vient de sa configuration, le fichier se lit par `FichierProtege`. */
    internal fun pdf(base: String, client: Call.Factory): File {
        val octets = FichierProtege.lire(base, client, base + MaFicheApi(base, client).getMaFichePdfRequestConfig(null).path)
        return File.createTempFile("fiche", null).apply { writeBytes(octets) }
    }

    private companion object {
        const val NOM_DU_PDF = "ma-fiche.pdf"
    }
}

/**
 * « Mes lots & accès › Ma fiche » (`OngletMaFiche.svelte`) : la fiche du conseil, lue par la personne elle-même, aux mêmes
 * sections (`maFiche`), et son PDF, qui s'ouvre dans l'app et se partage de là. Une liste paresseuse : `entete`
 * (la barre d'onglets, le descriptif) défile avec elle.
 */
@Composable
internal fun OngletMaFiche(
    service: ServiceMaFiche,
    session: SessionOuverte,
    ouvrir: (Destination) -> Boolean,
    relecture: Int,
    entete: @Composable () -> Unit,
) {
    val chargeur = rememberChargement(service::lire, relecture)
    val ouverture = rememberOuverture(session)
    val titre = stringResource(R.string.monlot_ma_fiche)
    Visionneuse(ouverture)
    ListeDOnglet(entete) {
        chargementDOnglet(chargeur, squelette = { SqueletteFiche() }) { fiche ->
            // Seuls ses propres dossiers s'ouvrent : aucune personne ni aucun lot servi ici ne porte de lien.
            val liens = LiensDeFiche(
                courante = FicheVisee(TypeFiche.Personne, fiche.compte.id),
                fiche = {},
                affaire = { id -> lienAffaire(ouvrir, id) },
                ouvrir = ouvrir,
                adresse = session.installation.url,
            )
            maFiche(fiche, liens) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BoutonContour(R.string.fiches_exporter_pdf, Modifier.testTag(ReperesMonLot.EXPORTER_MA_FICHE), actif = ouverture.enCours == null) {
                        service.exporter(ouverture, titre)
                    }
                    AvisOuverture(ouverture)
                }
            }
        }
    }
}
