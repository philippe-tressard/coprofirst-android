// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.commun.acces

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Le côté SERVEUR des demandes de badge et du stock (coprofirst#4370, #812) pour les tests : le résident demande, le conseil traite, et
 * les deux lisent la même demande. L'ordre des étapes est à lui (`suite`) : l'app ne le connaît pas. Une étape faite deux fois, un code
 * déjà pris : 409. Rien ne part, tout est inventé.
 */
class DemandesSimulees {
    /** Une demande : ses étapes dans l'ordre, et celles qui sont faites. */
    private class Demande(val id: Int, val type: String, val quantite: Int, val raison: String?, val commentaire: String?, val etapes: List<String>) {
        val faites = mutableListOf<String>()
        var statut = "en_attente"
        var demandeur = "Camille EXEMPLE"
        var sansCompte = false
        var lot = "Appartement 101"
        var saisie = false
        var codes: List<String> = emptyList()
        var anciens: List<Int> = emptyList()
        var commentaireCs: String? = null
        var motifRefus: String? = null
        var listeEnvoyee = false
        var listeVerifiee = false
        var remise: JsonObject? = null
        var centimes: Int? = null
        val etape: String? get() = etapes.firstOrNull { it !in faites }.takeIf { statut == "en_attente" }
        val typeLibelle get() = if (type == VIGIK) "Badge Vigik" else "Télécommande"
    }

    private val demandes = mutableListOf<Demande>()
    private var suivant = 40

    /** Les étapes d'une demande à venir ; `null` : celles du serveur d'aujourd'hui. */
    var suite: List<String>? = null

    /** Un autre membre du conseil a fait l'étape entre-temps : la prochaine étape est refusée, et déjà faite. */
    var faiteAilleurs = false

    /** La lecture qui échoue (503) : le début de `MÉTHODE /route?requête` ; `null` : aucune. */
    @Volatile
    var enPanne: String? = null

    /** Le prix d'un badge ; `null` : pas réglé. */
    var prixCentimes: Int? = 2500

    /** Pourquoi le courriel au syndic ne peut pas partir ; `null` : il le peut. */
    var envoiImpossible: String? = null

    /** Le compte pour qui le conseil saisit n'a aucun lot. */
    var sansLot = false

    /** Le lot demandé est loué : le bailleur sera facturé. */
    var locataire = false

    /** Les codes libres de chaque case ; une case absente n'a jamais été comptée. */
    private val libres = mutableMapOf(VIGIK to mutableListOf("V-2101", "V-2102", "V-2103"))
    private var stockEnvoye = false

    /** Les courriels partis, par leur objet. */
    val envois = mutableListOf<String>()

    /** Une demande déjà faite, avant l'essai. */
    @Synchronized
    fun demander(type: String = VIGIK, quantite: Int = 1, raison: String? = "supplementaire", commentaire: String? = null): Int {
        val etapes = suite ?: if (raison == "supplementaire") ETAPES - "ancien" else ETAPES
        demandes += Demande(suivant, type, quantite, raison, commentaire, etapes)
        return suivant++
    }

    @Synchronized
    fun vider(type: String) {
        libres[type]?.clear()
    }

    /** Les badges Vigik libres, tels que la liste de tous les badges les sert (`AccesAdminOut`) : sans lot ni porteur. */
    @Synchronized
    fun enStock(): List<JsonElement> = libres[VIGIK].orEmpty().mapIndexed { rang, code ->
        objet(
            "id" to JsonPrimitive(900 + rang), "code" to texte(code), "porteur_nom" to texte("En stock"), "porteur_cle" to texte("stock"), "porteur_rang" to JsonPrimitive(99), "statut" to texte("actif"),
            "chez_locataire" to JsonPrimitive(false), "perimetre_cible" to textes(emptyList()), "perimetre_libelle" to texte(""),
            "cree_le" to texte("2026-12-20T09:00:00Z"),
        )
    }

    /** Celles qui attendent, telles que la fiche de la personne les sert (`CommandeFiche`) ; l'étape depuis le contrat 4.49.0. */
    @Synchronized
    fun surLaFiche(): JsonArray = JsonArray(
        demandes.filter { it.statut == "en_attente" }.map {
            objet(
                "id" to JsonPrimitive(it.id), "type_libelle" to texte("Badge Vigik"), "quantite" to JsonPrimitive(it.quantite), "lot_nom" to texte("Appartement 101"),
                "cree_le" to texte(INSTANT), "etape" to texte(it.etape), "rang" to JsonPrimitive(it.faites.size + 1), "total" to JsonPrimitive(it.etapes.size),
            )
        },
    )

    @Synchronized
    fun codesDe(demande: Int): List<String> = une(demande).codes

    /** La réponse d'une de ces routes, ou `null` si la route n'est pas la sienne. `requete` : ce qui suit le `?`. */
    @Synchronized
    fun repondre(methode: String, route: String, requete: String, corps: String): Pair<Int, String>? {
        if (enPanne?.let { "$methode $route?$requete".startsWith(it) } == true) return 503 to """{"detail": "Serveur en maintenance"}"""
        val envoye = corps.takeIf { it.startsWith("{") }?.let { Json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())
        verifiee.matchEntire(route)?.let { m ->
            val demande = une(m.groupValues[1].toInt()).apply { listeVerifiee = true }
            return 200 to suivie(demande).toString()
        }
        geste.matchEntire(route)?.let { m ->
            val demande = demandes.firstOrNull { it.id == m.groupValues[1].toInt() } ?: return 404 to """{"detail": "Demande introuvable"}"""
            return surUne(methode, demande, m.groupValues[2], requete, envoye)
        }
        return when ("$methode $route") {
            "GET /acces/commandes/conditions" -> 200 to objet(
                "prix" to prix(), "facture_au_bailleur" to JsonPrimitive(locataire),
            ).toString()
            "POST /acces/commandes" -> {
                val id = demander(envoye.mot("type") ?: VIGIK, envoye.entier("quantite") ?: 1, envoye.mot("raison"), envoye.mot("motif"))
                201 to suivie(une(id)).toString()
            }
            "GET /acces/mes-commandes" -> 200 to JsonArray(demandes.reversed().map(::suivie)).toString()
            "GET /acces/demandes" -> 200 to JsonArray(demandes.filter { (it.statut == "en_attente") != ("etat=closes" in requete) }.map { JsonObject(ligne(it)) }).toString()
            "POST /acces/demandes" -> saisir(envoye)
            "GET /acces/demandes/demandeurs/31" -> 200 to demandeur(if (sansLot) emptyList() else listOf(12 to "Logement 31 (lot 12)", 45 to "Cave (lot 45)"))
            "GET /acces/demandes/demandeurs-sans-compte/bail-5" -> 200 to demandeur(listOf(12 to "Logement 31 (lot 12)"))
            "GET /acces/stock" -> 200 to stock().toString()
            "POST /acces/stock" -> ajouter(envoye)
            "GET /acces/stock/apercu" -> 200 to courriel("État du stock", STOCK_HTML).toString()
            "POST /acces/stock/envoi" -> {
                stockEnvoye = true
                envois += "État du stock"
                200 to stock().toString()
            }
            else -> null
        }
    }

    /** Le conseil saisit : son compte OU sa fiche, sinon 422 ; ses lots, tels que `/demandeurs` les sert. */
    private fun saisir(envoye: JsonObject): Pair<Int, String> {
        val fiche = envoye.mot("fiche_sans_compte")
        if ((fiche == null) == (envoye.entier("user_id") == null)) return 422 to """{"detail": "Un compte ou une fiche, pas les deux"}"""
        val demande = une(demander(envoye.mot("type") ?: VIGIK, envoye.entier("quantite") ?: 1, envoye.mot("raison"))).apply {
            sansCompte = fiche != null
            demandeur = if (sansCompte) "Céleste MODÈLE" else "Sacha EXEMPLE"
            lot = "Logement 31 (lot 12)"
            saisie = true
            commentaireCs = envoye.mot("commentaire_cs")
        }
        return 201 to detail(demande).toString()
    }

    /** Pour qui l'on saisit → `DemandeurOut`. `lots` : 12 et 45. */
    private fun demandeur(lots: List<Pair<Int, String>>) = objet(
        "prix" to prix(),
        "lots" to JsonArray(lots.map { (id, nom) -> objet("id" to JsonPrimitive(id), "nom_du_lot" to texte(nom), "batiment_situation" to texte("Bâtiment A"), "facture_au_bailleur" to JsonPrimitive(locataire)) }),
    ).toString()

    private fun prix() = JsonArray(listOf(VIGIK, "telecommande").map { objet("type" to texte(it), "prix_centimes" to nombre(prixCentimes)) })

    private fun une(id: Int) = demandes.first { it.id == id }

    private fun surUne(methode: String, d: Demande, suite: String, requete: String, envoye: JsonObject): Pair<Int, String> {
        when ("$methode $suite") {
            "DELETE " -> {
                if (!d.sansCompte || d.codes.isNotEmpty()) return 409 to """{"detail": "Un badge est posé : terminez d'abord la demande"}"""
                demandes.remove(d)
                return 204 to ""
            }
            "GET " -> return 200 to detail(d).toString()
            "PUT /commentaire" -> d.commentaireCs = envoye.mot("commentaire")
            "POST /liste" -> d.listeEnvoyee = true
            "GET /facturation/apercu" -> return 200 to courriel("Badge à facturer", "<p>Montant : ${requete.substringAfter('=')} centimes</p>").toString()
            "GET /recap/apercu" -> return 200 to courriel("Votre badge", "<p>Votre badge est remis.</p>").toString()
            "POST /refus" -> {
                d.statut = "refusee"
                d.motifRefus = envoye.mot("motif")
            }
            else -> return if (methode == "POST") etape(d, suite.removePrefix("/"), envoye) else 404 to """{"detail": "Not Found"}"""
        }
        return 200 to detail(d).toString()
    }

    private fun etape(d: Demande, nom: String, envoye: JsonObject): Pair<Int, String> {
        val cle = if (nom == "codes") "stock" else nom
        if (faiteAilleurs) {
            faiteAilleurs = false
            d.etape?.let { d.faites += it }
            return 409 to DEJA_FAITE
        }
        // La courante, ou celle qui vient d'être faite tant que la suivante attend.
        if (cle != d.etape && cle != d.faites.lastOrNull()) return 409 to DEJA_FAITE
        when (cle) {
            "ancien" -> d.anciens = envoye.liste("objet_ids").mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            "stock" -> {
                val codes = envoye.liste("codes").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                if (codes.size != d.quantite) return 422 to """{"detail": "Il faut ${d.quantite} codes"}"""
                libres[d.type]?.let { l ->
                    l.addAll(0, d.codes)
                    l.removeAll(codes)
                }
                d.codes = codes
            }
            "remise" -> d.remise = envoye
            "facturation" -> {
                d.centimes = envoye.entier("montant_centimes")
                d.statut = "acceptee"
                if ((envoye["sans_envoi"] as? JsonPrimitive)?.booleanOrNull != true) envois += "Badge à facturer"
                envois += "Votre badge"
            }
        }
        if (cle !in d.faites) d.faites += cle
        return 200 to detail(d).toString()
    }

    private fun ligne(d: Demande): Map<String, JsonElement> = mapOf(
        "id" to JsonPrimitive(d.id), "type" to texte(d.type), "type_libelle" to texte(d.typeLibelle), "quantite" to JsonPrimitive(d.quantite), "statut" to texte(d.statut),
        "cree_le" to texte(INSTANT), "demandeur_nom" to texte(d.demandeur), "sans_compte" to JsonPrimitive(d.sansCompte), "lot" to texte(d.lot), "batiment_situation" to texte("Bâtiment A"),
        "rang" to JsonPrimitive(d.etape?.let { d.etapes.indexOf(it) + 1 } ?: d.etapes.size), "total" to JsonPrimitive(d.etapes.size), "raison" to texte(d.raison),
        "commentaire" to texte(d.commentaire), "etape" to texte(d.etape), "traite_le" to texte(INSTANT.takeIf { d.statut != "en_attente" }),
        "en_attente_de_stock" to JsonPrimitive(d.etape == "stock" && libres[d.type].isNullOrEmpty()),
    )

    private fun detail(d: Demande): JsonObject {
        val remplacables = if (d.raison == "supplementaire") emptyList() else listOf(badge(7, d, "V-1007"), badge(8, d, "V-1008"))
        return JsonObject(
            ligne(d) + mapOf(
                "saisie_le" to texte(INSTANT.takeIf { d.saisie }), "saisie_par" to texte("Alix DEMO".takeIf { d.saisie }), "peut_effacer" to JsonPrimitive(d.sansCompte),
                "user_id" to JsonPrimitive(if (d.sansCompte) 0 else 3), "lot_id" to JsonPrimitive(1), "peut_refuser" to JsonPrimitive(d.statut == "en_attente" && "remise" !in d.faites),
                "etapes" to JsonArray(d.etapes.map { objet("cle" to texte(it), "fait_le" to texte(INSTANT.takeIf { _ -> it in d.faites }), "fait_par" to texte("Alix DEMO".takeIf { _ -> it in d.faites })) }),
                "badges" to JsonArray(listOf(badge(7, d, "V-1007"))), "remplacables" to JsonArray(remplacables), "disponibles" to textes(libres[d.type].orEmpty()),
                "stock_libelle" to texte(LIBELLES[d.type]), "stock_compte" to JsonPrimitive(d.type in libres), "codes" to textes(d.codes), "ouvre" to texte("Hall et parking"),
                "site" to texte(if (d.type == VIGIK) "" else "Télécommandes du Parc (fictif)"), "locataire" to JsonPrimitive(locataire), "proprietaire_nom" to texte("Dominique FICTIF"),
                "remettants" to JsonArray(listOf(objet("id" to JsonPrimitive(1), "nom" to texte("Alix DEMO")), objet("id" to JsonPrimitive(2), "nom" to texte("Sacha ESSAI")))),
                "recap_a" to textes(listOf("Camille EXEMPLE")), "commentaire_cs" to texte(d.commentaireCs), "motif_refus" to texte(d.motifRefus),
                "liste_envoyee_le" to texte(INSTANT.takeIf { d.listeEnvoyee }), "liste_verifiee_le" to texte(INSTANT.takeIf { d.listeVerifiee }),
                "anciens" to JsonArray(d.anciens.map { badge(it, d, "V-100$it") }), "remis_par_id" to (d.remise?.get("remis_par_id") ?: JsonNull),
                "remis_par_nom" to (d.remise?.get("remis_par_nom") ?: JsonNull), "remis_le" to (d.remise?.get("le") ?: JsonNull), "remis_lieu" to (d.remise?.get("lieu") ?: JsonNull),
                "montant_propose_centimes" to nombre(prixCentimes?.let { it * d.quantite }), "montant_centimes" to nombre(d.centimes), "envoi_impossible" to texte(envoiImpossible),
            ),
        )
    }

    private fun suivie(d: Demande): JsonObject {
        val suivi = when {
            d.statut == "refusee" -> "refusee" to "Refusée"
            d.statut == "acceptee" -> "terminee" to "Terminée"
            "remise" in d.faites -> "remise" to "Remise"
            d.faites.isEmpty() -> "recue" to "Reçue"
            else -> "en_preparation" to "En préparation"
        }
        return JsonObject(
            ligne(d).filterKeys { it in setOf("id", "type", "type_libelle", "quantite", "statut", "cree_le", "lot", "raison") } + mapOf(
                "user_id" to JsonPrimitive(3), "lot_id" to JsonPrimitive(1), "suivi" to texte(suivi.first), "suivi_libelle" to texte(suivi.second),
                "codes" to textes(if ("remise" in d.faites) d.codes else emptyList()), "motif" to texte(d.commentaire), "remis_le" to (d.remise?.get("le") ?: JsonNull),
                "remise" to texte(if (d.remise == null) "" else "En main propre"), "motif_refus" to texte(d.motifRefus),
                // Hors du contrat, servi exprès : le demandeur ne doit jamais le lire.
                "commentaire_cs" to texte(d.commentaireCs), "a_verifier" to JsonPrimitive(d.listeEnvoyee && !d.listeVerifiee),
            ),
        )
    }

    private fun badge(id: Int, d: Demande, code: String) = objet(
        "id" to JsonPrimitive(id), "type" to texte(d.type), "type_libelle" to texte(d.typeLibelle), "code" to texte(code),
        "statut" to texte("actif"), "statut_libelle" to texte("Actif"), "lot" to texte("Appartement 101"),
    )

    private fun stock(): JsonObject {
        val lignes = LIBELLES.map { (type, libelle) ->
            val n = libres[type].orEmpty().size
            objet(
                "type" to texte(type), "batiment_id" to JsonNull, "libelle" to texte(libelle), "nombre" to JsonPrimitive(n), "compte" to JsonPrimitive(type in libres),
                "sans_batiment" to JsonPrimitive(false), "en_attente" to JsonPrimitive(demandes.count { it.type == type && it.etape == "stock" }), "bas" to JsonPrimitive(type in libres && n < SEUIL),
            )
        }
        return objet(
            "lignes" to JsonArray(lignes), "total_vigik" to JsonPrimitive(libres[VIGIK].orEmpty().size), "a_initialiser" to JsonPrimitive(LIBELLES.keys.any { it !in libres }),
            "dernier_envoi_le" to texte(INSTANT.takeIf { stockEnvoye }),
        )
    }

    private fun ajouter(envoye: JsonObject): Pair<Int, String> {
        val verifier = (envoye["verifier"] as? JsonPrimitive)?.booleanOrNull == true
        val lues = envoye.liste("entrees").map { it.jsonObject }.map { entree ->
            val type = entree.mot("type") ?: VIGIK
            val (deja, nouveaux) = entree.mot("codes").orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }.partition { it in libres[type].orEmpty() }
            if (!verifier) libres.getOrPut(type) { mutableListOf() } += nouveaux
            objet(
                "type" to texte(type), "batiment_id" to JsonNull, "nouveaux" to textes(nouveaux),
                "ecartes" to JsonArray(deja.map { objet("code" to texte(it), "motif" to texte("en_stock"), "precision" to texte("")) }),
            )
        }
        return 200 to objet("entrees" to JsonArray(lues), "stock" to if (verifier) JsonNull else stock()).toString()
    }

    private fun courriel(sujet: String, html: String): JsonObject {
        val actif = envoiImpossible == null || sujet == "Votre badge"
        return objet(
            "canal" to texte("email"), "actif" to JsonPrimitive(actif), "inactif_motif" to texte(envoiImpossible.takeUnless { actif }), "destinataires" to textes(listOf("Gestion FICTIF")),
            "ecartes" to JsonArray(emptyList()), "sujet" to texte(sujet), "corps_html" to texte(html), "texte" to JsonNull,
        )
    }

    companion object {
        const val VIGIK = "vigik"

        /** L'ordre du serveur d'aujourd'hui, pour un badge perdu ou volé ; un badge de plus n'a pas d'ancien. */
        val ETAPES = listOf("ancien", "stock", "affectation", "site", "remise", "facturation")
        private const val INSTANT = "2026-12-20T09:00:00Z"
        private const val SEUIL = 3

        /** Le refus du serveur quand un autre est passé avant (409) → erreur. */
        private const val DEJA_FAITE = """{"detail": "Cette étape est déjà faite"}"""
        private const val STOCK_HTML = "<table><tr><td>Badges Vigik</td><td>3</td></tr><tr><td>Télécommandes</td><td>?</td></tr></table>"
        private val LIBELLES = mapOf(VIGIK to "Badges Vigik", "telecommande" to "Télécommandes")
        private val geste = Regex("""/acces/demandes/(\d+)(/[a-z/]+)?""")
        private val verifiee = Regex("""/acces/mes-commandes/(\d+)/liste-verifiee""")

        private fun objet(vararg champs: Pair<String, JsonElement>) = JsonObject(champs.toMap())
        private fun texte(valeur: String?): JsonElement = JsonPrimitive(valeur)
        private fun nombre(valeur: Int?): JsonElement = JsonPrimitive(valeur)
        private fun textes(valeurs: List<String>) = JsonArray(valeurs.map(::JsonPrimitive))
        private fun JsonObject.mot(cle: String) = (get(cle) as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.entier(cle: String) = (get(cle) as? JsonPrimitive)?.intOrNull
        private fun JsonObject.liste(cle: String): List<JsonElement> = (get(cle) as? JsonArray)?.jsonArray.orEmpty()
    }
}
