// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.api.NulsExplicites
import fr.coprofirst.api.modeles.Archivage
import fr.coprofirst.api.modeles.DetentionRead
import fr.coprofirst.api.modeles.ObjetCree
import fr.coprofirst.api.modeles.ObjetModifie
import fr.coprofirst.api.modeles.ObjetRead
import fr.coprofirst.api.modeles.Perte
import fr.coprofirst.api.modeles.Reapprovisionnement
import fr.coprofirst.api.modeles.Remise
import fr.coprofirst.api.modeles.RetoucheObjet
import fr.coprofirst.api.modeles.RetourPrevu
import fr.coprofirst.api.modeles.Sortie
import fr.coprofirst.api.routes.AdminApi
import fr.coprofirst.api.routes.MaterielApi
import fr.coprofirst.api.routes.PrestatairesApi
import fr.coprofirst.api.routes.UploadsApi
import fr.coprofirst.app.commun.OptionDeListe
import fr.coprofirst.app.commun.pieces.FichierProtege
import fr.coprofirst.app.commun.pieces.Ouverture
import fr.coprofirst.app.commun.pieces.envoyerLaPhoto
import fr.coprofirst.app.commun.texte.Recherche
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.Call
import java.io.File
import java.time.LocalDate

/** À qui l'on peut confier : les comptes actifs et les prestataires du carnet. */
internal data class DetenteursPossibles(val comptes: List<OptionDeListe>, val prestataires: List<OptionDeListe>)

/** Par nom de famille. `anciens` : les comptes désactivés et les prestataires archivés aussi — un badge peut être resté chez l'un d'eux. */
internal suspend fun SessionOuverte.detenteursPossibles(anciens: Boolean = false): DetenteursPossibles = coroutineScope {
    val comptes = async { appeler { b, c -> AdminApi(b, c).getAdminUtilisateurs() } }
    val prestataires = async { appeler { b, c -> PrestatairesApi(b, c).getPrestataires() } }
    DetenteursPossibles(
        comptes.await().filter { anciens || it.actif }.sortedWith(compareBy({ Recherche.replier(it.nom) }, { Recherche.replier(it.prenom) }))
            .map { OptionDeListe(it.id, it.nomAffiche, it.email) },
        prestataires.await().filter { anciens || it.archivee != true }.map { OptionDeListe(it.id, it.nom) },
    )
}

/**
 * Ce que « Matériel & clés » demande au serveur (`/materiel`, contrat 4.47.0, #814). Il décide des droits et de tout état ; chaque
 * geste rend l'objet tel qu'il est devenu, sauf l'archivage et la suppression.
 */
internal interface ServiceMateriel {
    /** Les objets courants et archivés, lus ensemble : une fiche visée par une alerte se cherche dans les deux. */
    suspend fun tout(): List<ObjetRead>
    suspend fun historique(objet: Int): List<DetentionRead>
    suspend fun detenteurs(): DetenteursPossibles

    suspend fun ajouter(fiche: ObjetCree): ObjetRead
    suspend fun corriger(objet: Int, fiche: ObjetModifie): ObjetRead
    suspend fun archiver(objet: Int, archivee: Boolean)
    suspend fun supprimer(objet: Int)

    /** Dépose une photo et rend son adresse. */
    suspend fun deposer(jpeg: ByteArray): String
    suspend fun retoucherPhotos(objet: Int, ajouter: List<String> = emptyList(), retirer: List<String> = emptyList()): ObjetRead

    /** De sa place, ou des mains de qui l'avait (`detention`). */
    suspend fun prendre(objet: Int, detention: Int?): ObjetRead
    suspend fun rendre(detention: Int): ObjetRead
    suspend fun confier(objet: Int, remise: Remise): ObjetRead

    /** `null` : une garde permanente. */
    suspend fun changerRetour(detention: Int, jour: LocalDate?): ObjetRead
    suspend fun vu(objet: Int): ObjetRead

    /** Le stock d'un consommable (contrat 4.54.0) : un de moins, ou `nombre` de plus. */
    suspend fun consommer(objet: Int): ObjetRead
    suspend fun reapprovisionner(objet: Int, nombre: Int): ObjetRead
    suspend fun perdre(objet: Int, detention: Int?): ObjetRead
    suspend fun retrouver(objet: Int): ObjetRead
    suspend fun panne(objet: Int, enPanne: Boolean): ObjetRead

    /** Les étiquettes à découper, en PDF : celle d'un objet, celles d'une nature, ou toutes. */
    fun etiquettes(ouverture: Ouverture, titre: String, nature: ObjetRead.Nature? = null, objet: Int? = null)
}

internal class ServiceMaterielApi(private val session: SessionOuverte) : ServiceMateriel {
    private suspend fun <T> route(appel: MaterielApi.() -> T): T = session.appeler { b, c -> MaterielApi(b, c).appel() }

    override suspend fun tout(): List<ObjetRead> = coroutineScope {
        val courants = async { route { getMateriel() } }
        val archives = async { route { getMaterielArchives() } }
        courants.await() + archives.await()
    }

    override suspend fun historique(objet: Int) = route { getMaterielObjetIdHistorique(objet) }

    override suspend fun detenteurs() = session.detenteursPossibles()

    override suspend fun ajouter(fiche: ObjetCree) = route { postMateriel(fiche) }

    /** Une note vidée part à `null`, écrit : absente, elle resterait. */
    override suspend fun corriger(objet: Int, fiche: ObjetModifie) =
        session.appeler { b, c -> MaterielApi(b, NulsExplicites(c, setOf("note"))).patchMaterielObjetId(objet, fiche) }

    override suspend fun archiver(objet: Int, archivee: Boolean) = route { patchMaterielObjetIdArchivage(objet, Archivage(archivee)) }

    override suspend fun supprimer(objet: Int) = route { deleteMaterielObjetId(objet) }

    override suspend fun deposer(jpeg: ByteArray): String =
        session.envoyerLaPhoto(jpeg) { base, client, fichier -> UploadsApi(base, client).postUploadsFichier(fichier).url }

    override suspend fun retoucherPhotos(objet: Int, ajouter: List<String>, retirer: List<String>) =
        route { postMaterielObjetIdPhotos(objet, RetoucheObjet(ajouter, retirer)) }

    override suspend fun prendre(objet: Int, detention: Int?) = route { postMaterielObjetIdPrendre(objet, Sortie(detentionId = detention)) }

    override suspend fun rendre(detention: Int) = route { postMaterielPretsDetentionIdRendre(detention) }

    override suspend fun confier(objet: Int, remise: Remise) = route { postMaterielObjetIdConfier(objet, remise) }

    override suspend fun changerRetour(detention: Int, jour: LocalDate?) = session.appeler { b, c ->
        MaterielApi(b, NulsExplicites(c, setOf("retour_prevu"))).patchMaterielPretsDetentionId(detention, RetourPrevu(jour))
    }

    override suspend fun vu(objet: Int) = route { postMaterielObjetIdVu(objet) }

    override suspend fun consommer(objet: Int) = route { postMaterielObjetIdConsommer(objet) }

    override suspend fun reapprovisionner(objet: Int, nombre: Int) = route { postMaterielObjetIdReapprovisionner(objet, Reapprovisionnement(nombre)) }

    override suspend fun perdre(objet: Int, detention: Int?) = route { postMaterielObjetIdPerdre(objet, Perte(detention)) }

    override suspend fun retrouver(objet: Int) = route { postMaterielObjetIdRetrouver(objet) }

    override suspend fun panne(objet: Int, enPanne: Boolean) = route { patchMaterielObjetId(objet, ObjetModifie(enPanne = enPanne)) }

    override fun etiquettes(ouverture: Ouverture, titre: String, nature: ObjetRead.Nature?, objet: Int?) =
        ouverture.fichier("etiquettes", objet?.toString() ?: nature?.value ?: "toutes", NOM_DU_PDF, NOM_DU_PDF, titre, compose = true) { base, client ->
            File.createTempFile("etiquettes", null).apply { writeBytes(pdf(base, client, nature, objet)) }
        }

    /** Le client généré type ce PDF en JSON, comme celui de « Ma fiche » : son adresse vient de sa configuration. */
    internal fun pdf(base: String, client: Call.Factory, nature: ObjetRead.Nature?, objet: Int?): ByteArray {
        val filtre = nature?.let { MaterielApi.NatureGetMaterielEtiquettesPdf.valueOf(it.name) }
        val requete = MaterielApi(base, client).getMaterielEtiquettesPdfRequestConfig(filtre, objet, null)
        val parametres = requete.query.entries.joinToString("&") { (cle, valeurs) -> "$cle=${valeurs.single()}" }
        return FichierProtege.lire(base, client, base + requete.path + if (parametres.isEmpty()) "" else "?$parametres")
    }

    private companion object {
        const val NOM_DU_PDF = "etiquettes.pdf"
    }
}
