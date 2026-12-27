// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.apropos

import fr.coprofirst.api.modeles.TexteLegalServi
import fr.coprofirst.api.routes.ConfigApi
import fr.coprofirst.app.commun.LangueDeLInterface
import fr.coprofirst.app.commun.texte.Separateur
import fr.coprofirst.app.session.ErreurService
import fr.coprofirst.app.session.SessionOuverte
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Ce que « À propos » lit de la résidence ouverte, comme l'iOS (`AProposResidence`) : la
 * mention de son pied de page (`CLES_PIED` de GET /config) et ses deux textes légaux
 * (GET /config/legal/{cle}, dans la langue de l'interface, #752).
 */
data class AProposResidence(
    /** L'année de création que l'administration a réglée (« © 2025–2026 »), si elle l'a fait. */
    val anneeDebut: Int? = null,
    /** Le texte libre du pied de page, s'il y en a un. */
    val texte: String? = null,
    val mentionsLegales: TexteLegal? = null,
    val confidentialite: TexteLegal? = null,
) {
    companion object {
        /** Les réponses publiques, lues telles que le serveur les sert ; un texte vide se tait. */
        fun depuis(config: Map<String, String?>, mentions: TexteLegal?, confidentialite: TexteLegal?) = AProposResidence(
            anneeDebut = config[TextesDuPied.cleAnneeDebut]?.trim()?.toIntOrNull(),
            texte = config[TextesDuPied.cleTexte]?.trim()?.ifEmpty { null },
            mentionsLegales = mentions,
            confidentialite = confidentialite,
        )

        /** `mentionAnnee` du site : « © 2026 », ou « © 2025–2026 » quand la création est antérieure. */
        fun mentionAnnee(debut: Int?, courante: Int): String =
            if (debut != null && debut < courante) "© $debut–$courante" else "© $courante"

        /** La mention du pied : l'année, le texte libre, puis la version de l'app (« app 0.8.13 »). */
        fun mention(lu: AProposResidence?, courante: Int, version: String?): String =
            listOfNotNull(mentionAnnee(lu?.anneeDebut, courante), lu?.texte, version?.let { "app $it" }).joinToString(Separateur.point)
    }
}

/**
 * Un texte légal tel que le serveur le sert (`PageLegale.svelte`, coprofirst#3303) : en HTML, rempli de l'identité de la
 * copropriété, dans la langue de l'interface si sa traduction est publiée, sinon en français. L'avis qui le dit et le
 * libellé du lien vers la version qui fait foi sont SERVIS, dans la langue de l'interface : l'app ne les écrit pas.
 */
data class TexteLegal(
    val html: String,
    /** La langue du texte (`fr`, `en`), pas celle de l'interface. */
    val langue: String,
    val avis: String? = null,
    val lienQuiFaitFoi: String? = null,
    val faitFoi: String = LangueDeLInterface.FRANCAIS,
) {
    companion object {
        const val MENTIONS = "mentions_legales"
        const val CONFIDENTIALITE = "politique_confidentialite"

        fun depuis(servi: TexteLegalServi): TexteLegal? = servi.html.takeIf { it.isNotBlank() }?.let {
            TexteLegal(it, servi.langue, servi.avis?.ifBlank { null }, servi.lienVersionQuiFaitFoi?.ifBlank { null }, servi.faitFoi ?: LangueDeLInterface.FRANCAIS)
        }
    }
}

/** GET /config et GET /config/legal/{cle} : des routes publiques, lues ensemble. */
interface ServiceAPropos {
    suspend fun aPropos(): AProposResidence

    /** Un texte légal (`TexteLegal.MENTIONS`, `CONFIDENTIALITE`) dans cette langue ; `null` : la résidence ne l'a pas publié. */
    suspend fun texteLegal(cle: String, langue: String): TexteLegal?
}

/** Par le client GÉNÉRÉ, à travers LA porte de la résidence. */
class ServiceAProposApi(private val session: SessionOuverte) : ServiceAPropos {
    override suspend fun aPropos(): AProposResidence = coroutineScope {
        val langue = LangueDeLInterface.langue
        val config = async { session.appeler { b, c -> ConfigApi(b, c).getConfig() } }
        val mentions = async { texteLegal(TexteLegal.MENTIONS, langue) }
        val confidentialite = async { texteLegal(TexteLegal.CONFIDENTIALITE, langue) }
        AProposResidence.depuis(config.await(), mentions.await(), confidentialite.await())
    }

    /**
     * Le repli : une installation qui ne sert pas la page par langue (404), ou une consultation hors ligne qui n'a gardé
     * que l'ancienne lecture, donne le texte français de GET /config/legal, sans avis — l'écran d'avant #752.
     */
    override suspend fun texteLegal(cle: String, langue: String): TexteLegal? = try {
        TexteLegal.depuis(session.appeler { b, c -> ConfigApi(b, c).getConfigLegalCle(cle, langue) })
    } catch (e: ErreurService) {
        // Un 404 qui porte une phrase du serveur est un `Refus` ; sans phrase, `Introuvable`.
        val absente = e == ErreurService.Introuvable || e == ErreurService.HorsLigne || (e as? ErreurService.Refus)?.statut == 404
        if (!absente) throw e
        session.appeler { b, c -> ConfigApi(b, c).getConfigLegal() }[cle]?.ifBlank { null }?.let { TexteLegal(it, LangueDeLInterface.FRANCAIS) }
    }
}
