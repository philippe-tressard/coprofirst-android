// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins

package fr.coprofirst.app.fonctions.espacecs

import fr.coprofirst.app.commun.perimetres.FixturesPerimetres
import fr.coprofirst.app.fonctions.admin.FixturesUtilisateurs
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
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Le côté SERVEUR de « Matériel & clés » (coprofirst#4362, #814) pour les tests : il tient les objets et ce qui est en main, et sert
 * lui-même l'état, ce qui reste et ce qui tarde. Un exemplaire déjà rendu, ou plus rien à prendre : 409. Un stock de consommables ne se
 * prête pas : 422. Tout est inventé.
 */
class MaterielSimule {
    private var objets: List<JsonObject> = emptyList()
    private var historique: List<JsonObject> = emptyList()
    private var suivant = 100

    /** Le statut à rendre au dépôt d'une photo (`null` : elle arrive). */
    var depotEnEchec: Int? = null

    /** Retient le dépôt d'une photo jusqu'à ce que l'essai le lâche. */
    @Volatile
    var depotRetenu: CountDownLatch? = null

    /** Le dernier corps reçu. */
    var dernierCorps: String = ""
        private set

    init {
        poser(FixturesMateriel.OBJETS)
    }

    @Synchronized
    fun poser(json: String) {
        objets = Json.parseToJsonElement(json).jsonArray.map { it.jsonObject }
    }

    /** Un autre membre du conseil prend un exemplaire entre-temps : l'écran ne le sait pas encore. */
    @Synchronized
    fun prisAilleurs(objet: Int) = changer(objet) { it.avecSortie(detention("compte", "Sacha EXEMPLE", moi = false, retour = JsonPrimitive(RETOUR))) }

    /** Un autre membre du conseil prend la dernière pièce d'un stock. */
    @Synchronized
    fun epuiseAilleurs(objet: Int) = changer(objet) { it.avec("quantite", JsonPrimitive(0)) }

    /** Un second compte actif porte le même nom que le premier. */
    var homonyme = false

    /** Le statut à rendre aux demandes d'étiquettes (`null` : le PDF). */
    var etiquettesEnEchec: Int? = null

    /** Un autre membre du conseil a supprimé la fiche. */
    @Synchronized
    fun supprimeAilleurs(objet: Int) {
        objets = objets.filterNot { it.entier("id") == objet }
    }

    /** La réponse d'une de ces routes, ou `null` si la route n'est pas la sienne. */
    fun repondre(methode: String, route: String, corps: String): Pair<Int, String>? {
        if ("$methode $route" == "POST /uploads/fichier") {
            depotRetenu?.await(20, TimeUnit.SECONDS)
            return depotEnEchec?.let { it to """{"detail": "Le fichier est trop lourd"}""" }
                ?: (200 to """{"url": "/uploads/materiel/photo-${numero()}.jpg", "nom": "photo.jpg", "type": "image"}""")
        }
        when ("$methode $route") {
            "GET /admin/utilisateurs" -> return 200 to listOfNotNull(COMPTE_ACTIF, COMPTE_FERME, HOMONYME.takeIf { homonyme }).toString()
            "GET /prestataires" -> return 200 to FixturesMateriel.PRESTATAIRES
        }
        if (!route.startsWith("/materiel")) return null
        return traiter(methode, route.removePrefix("/materiel"), corps)
    }

    @Synchronized
    private fun numero() = suivant++

    @Synchronized
    private fun traiter(methode: String, route: String, corps: String): Pair<Int, String> {
        if (corps.isNotBlank()) dernierCorps = corps
        val envoye = corps.takeIf { it.startsWith("{") }?.let { Json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())
        when ("$methode $route") {
            "GET " -> return 200 to servis(archives = false)
            "GET /archives" -> return 200 to servis(archives = true)
            "GET /etiquettes.pdf" -> return etiquettesEnEchec?.let { it to "{}" } ?: (200 to "%PDF-1.4")
            "POST " -> return ajouter(envoye)
        }
        PRET.matchEntire(route)?.let { m -> return surPret(methode, m.groupValues[1].toInt(), m.groupValues[2], envoye) }
        val m = OBJET.matchEntire(route) ?: return 404 to FixturesMateriel.INCONNU
        val id = m.groupValues[1].toInt()
        val objet = objets.firstOrNull { it.entier("id") == id } ?: return 404 to FixturesMateriel.INCONNU
        return surObjet(methode, objet, m.groupValues[2], envoye)
    }

    private fun surObjet(methode: String, objet: JsonObject, geste: String, envoye: JsonObject): Pair<Int, String> {
        val id = requireNotNull(objet.entier("id"))
        val reste = objet.entier("quantite") ?: 0
        if (objet.stock() && geste in PRETS) return 422 to """{"detail": "Un consommable ne se rend pas : prenez-le dans le stock."}"""
        return when ("$methode $geste") {
            "POST /consommer" ->
                if (reste == 0) 409 to FixturesMateriel.EPUISE else rendu(id) {
                    // Prendre dans un stock ne note pas qui.
                    JsonObject(it + mapOf("quantite" to JsonPrimitive(reste - 1), "vu_le" to JsonPrimitive(INSTANT), "vu_par_nom" to JsonNull))
                }
            "POST /reapprovisionner" -> rendu(id) { it.avec("quantite", JsonPrimitive(reste + requireNotNull(envoye.entier("nombre")))) }
            "GET /historique" -> 200 to JsonArray(historique.filter { it.entier("objet") == id }.map { JsonObject(it - "objet") }).toString()
            "PATCH " ->
                if (objet.stock() && envoye.bool("en_panne") == true) 422 to """{"detail": "Un consommable ne tombe pas en panne : corrigez son stock."}""" else rendu(id) { JsonObject(it + envoye) }
            "PATCH /archivage" -> 204 to "".also { changer(id) { JsonObject(it + ("archivee" to envoye.getValue("archivee"))) } }
            "DELETE " -> 204 to "".also { supprimeAilleurs(id) }
            "POST /photos" -> rendu(id) { o ->
                val retirer = envoye.liste("retirer")
                o.avec("photos_urls", JsonArray((o.liste("photos_urls").filterNot { it in retirer } + envoye.liste("ajouter")).distinct()))
            }
            "POST /prendre" -> sortir(objet, envoye) { detention("compte", "Alix DEMO", moi = true, retour = envoye.retour()) }
            "POST /confier" -> sortir(objet, envoye) {
                val personne = envoye["personne_exterieure"] as? JsonObject
                when {
                    envoye.entier("utilisateur_id") != null -> detention("compte", "Sacha EXEMPLE", moi = false, retour = envoye.retour())
                    envoye.entier("prestataire_id") != null -> detention("prestataire", "Ascenseurs du Parc (fictif)", moi = false, retour = envoye.retour())
                    else -> JsonObject(
                        detention("exterieur", personne?.texte("nom").orEmpty(), moi = false, retour = envoye.retour()) +
                            listOf("fonction", "telephone").associateWith { personne?.get(it) ?: JsonNull },
                    )
                }
            }
            "POST /vu" -> rendu(id) { JsonObject(it + mapOf("a_verifier" to JsonPrimitive(false), "vu_le" to JsonPrimitive(INSTANT), "vu_par_nom" to JsonPrimitive("Alix DEMO"))) }
            "POST /perdre" -> rendu(id) { o ->
                val sans = envoye.entier("detention_id")?.let {
                    finir(o, it, perdu = true)
                    o.sansSortie(it)
                } ?: o
                sans.avec("perdus", JsonPrimitive((o.entier("perdus") ?: 0) + 1))
            }
            "POST /retrouver" -> rendu(id) { it.avec("perdus", JsonPrimitive((it.entier("perdus") ?: 0) - 1)) }
            else -> 404 to FixturesMateriel.INCONNU
        }
    }

    private fun surPret(methode: String, id: Int, geste: String, envoye: JsonObject): Pair<Int, String> {
        val objet = objets.firstOrNull { o -> o.sorties().any { it.entier("id") == id } } ?: return 409 to """{"detail": "Cet exemplaire est déjà rendu"}"""
        val numero = requireNotNull(objet.entier("id"))
        return when ("$methode $geste") {
            "POST /rendre" -> {
                finir(objet, id, perdu = false)
                rendu(numero) { it.sansSortie(id) }
            }
            "PATCH " -> rendu(numero) { o ->
                o.avec("sorties", JsonArray(o.sorties().map { s ->
                    if (s.entier("id") == id) JsonObject(s + mapOf("retour_prevu" to envoye.getValue("retour_prevu"), "en_retard" to JsonPrimitive(false))) else s
                }))
            }
            else -> 404 to FixturesMateriel.INCONNU
        }
    }

    /** Un emprunt fini entre dans l'historique ; c'est toujours le compte de l'essai qui l'enregistre. */
    private fun finir(objet: JsonObject, detention: Int, perdu: Boolean) {
        val finie = objet.sorties().first { it.entier("id") == detention }
        historique = historique + JsonObject(
            finie + mapOf(
                "objet" to objet.getValue("id"), "rendu_le" to JsonPrimitive(RENDU), "rendu_par_nom" to JsonPrimitive("Alix DEMO"), "perdu" to JsonPrimitive(perdu),
            ),
        )
    }

    private fun sortir(objet: JsonObject, envoye: JsonObject, nouvelle: () -> JsonObject): Pair<Int, String> {
        val de = envoye.entier("detention_id")
        val libre = objet.disponibles() > 0
        if (if (de == null) !libre else objet.sorties().none { it.entier("id") == de }) return 409 to """{"detail": "Il n'en reste plus à sa place"}"""
        return rendu(requireNotNull(objet.entier("id"))) { (if (de == null) it else it.sansSortie(de)).avecSortie(nouvelle()) }
    }

    private fun ajouter(envoye: JsonObject): Pair<Int, String> {
        val repere = mapOf("cle" to "C-09", "materiel" to "M-09", "consommable" to "S-09").getValue(requireNotNull(envoye.texte("nature")))
        val neuf = JsonObject(
            envoye - "photos" + mapOf(
                "id" to JsonPrimitive(suivant++), "repere" to JsonPrimitive(envoye.texte("repere") ?: repere),
                "quantite" to JsonPrimitive(envoye.entier("quantite") ?: 1), "perdus" to JsonPrimitive(0), "a_verifier" to JsonPrimitive(false),
                "en_panne" to JsonPrimitive(false), "archivee" to JsonPrimitive(false), "cree_le" to JsonPrimitive(INSTANT),
                "ouvre_libelle" to JsonPrimitive(""), "photos_urls" to JsonArray(envoye.liste("photos")), "sorties" to JsonArray(emptyList()),
            ),
        )
        objets = objets + neuf
        return 201 to neuf.servi().toString()
    }

    private fun changer(id: Int, devenir: (JsonObject) -> JsonObject) {
        objets = objets.map { if (it.entier("id") == id) devenir(it) else it }
    }

    private fun rendu(id: Int, devenir: (JsonObject) -> JsonObject): Pair<Int, String> {
        changer(id, devenir)
        return 200 to objets.first { it.entier("id") == id }.servi().toString()
    }

    private fun servis(archives: Boolean) = JsonArray(objets.filter { (it.bool("archivee") == true) == archives }.map { it.servi() }).toString()

    private fun detention(genre: String, nom: String, moi: Boolean, retour: JsonElement) = JsonObject(
        mapOf(
            "id" to JsonPrimitive(suivant++), "genre" to JsonPrimitive(genre), "nom" to JsonPrimitive(nom), "pris_le" to JsonPrimitive(INSTANT),
            "moi" to JsonPrimitive(moi), "retour_prevu" to retour, "en_retard" to JsonPrimitive(false), "saisi_par_nom" to JsonPrimitive("Alix DEMO"),
        ),
    )

    private fun JsonObject.retour(): JsonElement =
        if (bool("sans_retour") == true) JsonNull else JsonPrimitive(texte("retour_prevu") ?: RETOUR)

    private fun JsonObject.disponibles() = (entier("quantite") ?: 1) - (entier("perdus") ?: 0) - sorties().size

    /** Sert le périmètre du rangement (contrat 4.56.0, #838) ; une installation plus ancienne n'en dit rien. */
    var perimetreDuRangement = false

    private fun lieu(codes: List<String>) = Json.parseToJsonElement(FixturesPerimetres.libelle(codes)).jsonObject.getValue("badge")

    private fun JsonObject.rangementServi(): Map<String, JsonElement> {
        if (!perimetreDuRangement) return emptyMap()
        val codes = liste("rangement_perimetre")
        return mapOf(
            "rangement_perimetre" to JsonArray(codes),
            "rangement_lieu" to if (codes.isEmpty()) JsonPrimitive("") else lieu(codes.map { it.jsonPrimitive.content }),
        )
    }

    /** L'objet tel que l'API le rend : `disponibles` et `etat` y sont calculés. */
    /** Sert le périmètre du rangement (contrat 4.56.0, #838) ; une installation plus ancienne n'en dit rien. */
    var perimetreDuRangement = false

    private fun lieu(codes: List<String>) = Json.parseToJsonElement(FixturesPerimetres.libelle(codes)).jsonObject.getValue("badge")

    private fun JsonObject.rangementServi(): Map<String, JsonElement> {
        if (!perimetreDuRangement) return emptyMap()
        val codes = liste("rangement_perimetre")
        return mapOf(
            "rangement_perimetre" to JsonArray(codes),
            "rangement_lieu" to if (codes.isEmpty()) JsonPrimitive("") else lieu(codes.map { it.jsonPrimitive.content }),
        )
    }

    private fun JsonObject.servi() = JsonObject(
        this + rangementServi() + mapOf(
            "disponibles" to JsonPrimitive(disponibles()),
            "etat" to JsonPrimitive(
                when {
                    // D'un type né après cette version (#831), l'état est celui qu'on a posé.
                    texte("nature") !in setOf("cle", "materiel", "consommable") -> texte("etat")
                    bool("en_panne") == true -> "en_panne"
                    stock() && disponibles() == 0 -> "epuise"
                    disponibles() > 0 -> "disponible"
                    sorties().isNotEmpty() -> "sorti"
                    else -> "introuvable"
                },
            ),
        ),
    )

    private fun JsonObject.stock() = texte("nature") == "consommable"

    companion object {
        /** Les gestes du prêt, qu'un stock n'a pas. */
        private val PRETS = setOf("/prendre", "/confier", "/perdre", "/retrouver")
        private const val INSTANT = "2026-12-20T09:00:00Z"
        private const val RENDU = "2026-12-21T08:12:00Z"

        /** Ce que le serveur propose quand on prend sans date. */
        const val RETOUR = "2027-01-06"

        private val COMPTE_ACTIF = FixturesUtilisateurs.CAMILLE
        private val COMPTE_FERME = COMPTE_ACTIF.replace("\"id\": 11", "\"id\": 12").replace("\"actif\": true", "\"actif\": false").replace("Camille EXEMPLE", "Marc FICTIF")
        private val HOMONYME = COMPTE_ACTIF.replace("\"id\": 11", "\"id\": 13").replace("camille@", "camille.bis@")
        private val PRET = Regex("""/prets/(\d+)(/rendre)?""")
        private val OBJET = Regex("""/(\d+)(/[a-z]+)?""")

        private fun JsonObject.texte(cle: String) = (get(cle) as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.entier(cle: String) = (get(cle) as? JsonPrimitive)?.intOrNull
        private fun JsonObject.bool(cle: String) = (get(cle) as? JsonPrimitive)?.booleanOrNull
        private fun JsonObject.liste(cle: String): List<JsonElement> = (get(cle) as? JsonArray).orEmpty()
        private fun JsonObject.sorties() = liste("sorties").map { it.jsonObject }
        private fun JsonObject.avec(cle: String, valeur: JsonElement) = JsonObject(this + (cle to valeur))
        private fun JsonObject.avecSortie(sortie: JsonObject) = avec("sorties", JsonArray(sorties() + sortie))
        private fun JsonObject.sansSortie(id: Int) = avec("sorties", JsonArray(sorties().filterNot { it["id"]?.jsonPrimitive?.intOrNull == id }))
    }
}
