// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
//
// Le client de l'API, GÉNÉRÉ à chaque build depuis contrat/openapi.json — la pièce
// jointe de la release de coprofirst au plancher (contrat/plancher.env). Rien de
// généré n'est versionné ; une route absente est un ticket dans coprofirst.

import greffe.corpsGreffe
import greffe.coupee
import greffe.ecarter
import greffe.memeSchema
import greffe.memeSchemaHorsGreffes
import greffe.methodeGreffee
import greffe.parametreGreffe
import greffe.parametres
import greffe.reponseGreffee
import greffe.schemasCites
import greffe.valeursDuParametre
import greffe.valeursGreffees

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.openapi.generator)
}

kotlin { jvmToolchain(21) }

val genere = layout.buildDirectory.dir("generated/openapi")

// AU-DESSUS du plancher (#282) : le contrat du plancher, plus les chemins de GREFFES
// (contrat/plancher.env) pris dans contrat/au-dessus/openapi.json, avec les schémas qu'ils
// citent, et les champs de CHAMPS (`Schéma.champ`, #412). Comme l'iOS (« Au-dessus du
// plancher »). Refusé : un chemin ou un champ greffé déjà au plancher (la greffe est morte :
// retirer la ligne), un champ requis (une installation plus ancienne ne le sert pas), un
// schéma cité qui a changé entre les deux hors de ses champs greffés (la greffe ne réécrit
// jamais le plancher, elle n'y AJOUTE que des champs facultatifs), un dossier au-dessus/ sans greffe.
// FACULTATIFS (#661) : un champ REQUIS d'un schéma greffé, né après la porte de sa route — l'installation
// que cette porte ouvre ne le sert pas, et toute la réponse échouerait au décodage. Le client le lit facultatif.
// Un champ de CHAMPS requis au-dessus du plancher s'y déclare de même (#664).
// CORPS (#758) : une route du plancher dont le corps prend au-dessus un schéma neuf, celui du plancher plus des champs
// facultatifs (`corpsGreffe`).
// METHODES (#798) : une méthode qu'une route du plancher gagne au-dessus, écrite `/route:methode` (`methodeGreffee`).
// REPONSES (#812) : la réponse d'une route du plancher sous un schéma neuf, celui du plancher plus des champs, `/route:methode` (`reponseGreffee`).
// PARAMETRES (#772) : un paramètre de requête facultatif qu'une route du plancher prend au-dessus (`parametreGreffe`).
// VALEURS (#779) : une valeur qu'une énumération du plancher gagne au-dessus, seule, dans un champ (`valeursGreffees`) ou dans un paramètre de requête (`valeursDuParametre`).
// ECARTEES (#747) : les routes dépréciées du plancher que l'app n'appelle pas, laissées hors du client (`ecarter`).
val greffe = layout.buildDirectory.file("generated/greffe/openapi.json")
val greffer by tasks.registering {
    val plancher = rootProject.file("contrat/openapi.json")
    val auDessus = rootProject.file("contrat/au-dessus/openapi.json")
    val env = rootProject.file("contrat/plancher.env")
    val sortie = greffe
    inputs.files(plancher, env)
    inputs.files(rootProject.fileTree("contrat/au-dessus"))
    outputs.file(sortie)
    doLast {
        val cles = lirePlancherEnv(env)
        val chemins = cles["GREFFES"].orEmpty().split(' ').filter { it.isNotBlank() }
        val champs = cles["CHAMPS"].orEmpty().split(' ').filter { it.isNotBlank() }
        val facultatifs = cles["FACULTATIFS"].orEmpty().split(' ').filter { it.isNotBlank() }
        val corps = cles["CORPS"].orEmpty().split(' ').filter { it.isNotBlank() }
        val methodes = cles["METHODES"].orEmpty().split(' ').filter { it.isNotBlank() }
        val rendues = cles["REPONSES"].orEmpty().split(' ').filter { it.isNotBlank() }
        val aAjouter = cles["PARAMETRES"].orEmpty().split(' ').filter { it.isNotBlank() }
        val valeurs = cles["VALEURS"].orEmpty().split(' ').filter { it.isNotBlank() }
        val lecteur = groovy.json.JsonSlurper()
        @Suppress("UNCHECKED_CAST")
        val contrat = lecteur.parse(plancher) as MutableMap<String, Any?>
        @Suppress("UNCHECKED_CAST")
        ecarter(cles["ECARTEES"].orEmpty().split(' ').filter { it.isNotBlank() }, contrat["paths"] as MutableMap<String, Any?>)
        if (chemins.isEmpty() && champs.isEmpty() && corps.isEmpty() && methodes.isEmpty() && rendues.isEmpty() && aAjouter.isEmpty() && valeurs.isEmpty()) {
            require(!auDessus.exists()) { "contrat/au-dessus/ sans GREFFES, CHAMPS, CORPS, METHODES, REPONSES, PARAMETRES ni VALEURS : la greffe est morte, retirer le dossier" }
        } else {
            require(auDessus.exists()) { "GREFFES, CHAMPS, CORPS, METHODES, REPONSES, PARAMETRES ou VALEURS sans contrat/au-dessus/openapi.json : bash scripts/importer-contrat.sh" }
            @Suppress("UNCHECKED_CAST")
            val haut = lecteur.parse(auDessus) as Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val routes = contrat["paths"] as MutableMap<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val schemas = (contrat["components"] as MutableMap<String, Any?>)["schemas"] as MutableMap<String, Any?>
            val schemasHaut = (haut["components"] as Map<*, *>)["schemas"] as Map<*, *>
            val aGreffer = ArrayDeque<String>()
            // Avant tout le reste : un schéma cité plus bas se juge contre l'énumération complétée.
            valeurs.groupBy({ it.substringBeforeLast('.') }, { it.substringAfterLast('.') }).forEach { (cible, neuves) ->
                if (cible.startsWith('/')) {
                    val (methode, completes) = valeursDuParametre(cible, neuves, routes, haut["paths"] as Map<*, *>)
                    val chemin = cible.substringBefore('?')
                    val route = routes[chemin] as Map<*, *>
                    routes[chemin] = route + (methode to (route[methode] as Map<*, *>) + ("parameters" to completes))
                    return@forEach
                }
                val nom = cible.substringBefore('.')
                schemas[nom] = valeursGreffees(cible, neuves, schemas, schemasHaut)
                aGreffer += nom // le reste du schéma se juge plus bas, hors de ses champs greffés
            }
            // Un champ facultatif AJOUTÉ à un schéma du plancher (#412) : le schéma d'en haut,
            // moins ses champs greffés, doit être celui du plancher, à l'octet près hors des
            // descriptions ; le plancher garde les siennes, seuls les champs greffés s'y ajoutent.
            val greffesParSchema = champs.groupBy({ it.substringBefore('.') }, { it.substringAfter('.') })
            greffesParSchema.forEach { (nom, noms) ->
                @Suppress("UNCHECKED_CAST")
                val bas = schemas[nom] as? MutableMap<String, Any?> ?: error("CHAMPS : schéma $nom absent du plancher")
                val haute = schemasHaut[nom] as? Map<*, *> ?: error("CHAMPS : schéma $nom absent de contrat/au-dessus/openapi.json")
                @Suppress("UNCHECKED_CAST")
                val proprietes = bas["properties"] as MutableMap<String, Any?>
                val hautes = haute["properties"] as Map<*, *>
                val requisHauts = (haute["required"] as? List<*>).orEmpty()
                noms.forEach { champ ->
                    require(champ !in proprietes) { "greffe morte : $nom.$champ est au plancher — le retirer de CHAMPS" }
                    require(champ in hautes) { "CHAMPS : $nom.$champ absent de contrat/au-dessus/openapi.json" }
                    require(champ !in requisHauts || "$nom.$champ" in facultatifs) {
                        "CHAMPS : $nom.$champ est requis, et une installation plus ancienne ne le sert pas — le déclarer dans FACULTATIFS"
                    }
                }
                require(memeSchemaHorsGreffes(bas, haute, noms)) {
                    "schéma $nom changé au-dessus du plancher hors de CHAMPS : la greffe ne réécrit pas le plancher"
                }
                noms.forEach { proprietes[it] = hautes[it] }
                aGreffer += noms.flatMap { schemasCites(hautes[it]) }
            }
            chemins.forEach { chemin ->
                require(chemin !in routes) { "greffe morte : $chemin est au plancher — le retirer de GREFFES" }
                val route = (haut["paths"] as Map<*, *>)[chemin] ?: error("$chemin absent de contrat/au-dessus/openapi.json")
                routes[chemin] = route
                aGreffer += schemasCites(route)
            }
            corps.forEach { chemin ->
                @Suppress("UNCHECKED_CAST")
                val route = routes[chemin] as? MutableMap<String, Any?>
                val change = corpsGreffe(chemin, route, (haut["paths"] as Map<*, *>)[chemin] as? Map<*, *>, schemas, schemasHaut)
                route!![change.methode] = (route[change.methode] as Map<*, *>) + ("requestBody" to change.corps)
                aGreffer += change.schema
            }
            methodes.forEach { cite ->
                val operation = methodeGreffee(cite, routes, haut["paths"] as Map<*, *>)
                val (chemin, methode) = coupee(cite)
                routes[chemin] = (routes[chemin] as Map<*, *>) + (methode to operation)
                aGreffer += schemasCites(operation)
            }
            rendues.forEach { cite ->
                val change = reponseGreffee(cite, routes, haut["paths"] as Map<*, *>, schemas, schemasHaut)
                val (chemin, methode) = coupee(cite)
                val route = routes[chemin] as Map<*, *>
                routes[chemin] = route + (methode to (route[methode] as Map<*, *>) + ("responses" to change.reponses))
                aGreffer += change.schema
            }
            // Tous jugés contre le plancher avant d'en poser un : deux paramètres d'une même route se déclarent ensemble.
            aAjouter.map { cite -> cite to parametreGreffe(cite, routes, haut["paths"] as Map<*, *>, aAjouter) }.forEach { (cite, ajoute) ->
                @Suppress("UNCHECKED_CAST")
                val route = routes[cite.substringBefore('?')] as MutableMap<String, Any?>
                route[ajoute.methode] = (route[ajoute.methode] as Map<*, *>) + ("parameters" to parametres(route, ajoute.methode) + ajoute.parametre)
                aGreffer += schemasCites(ajoute.parametre)
            }
            while (aGreffer.isNotEmpty()) {
                val nom = aGreffer.removeFirst()
                // Un schéma de CHAMPS est jugé plus haut, hors de ses champs greffés et des défauts (`UserRead`, que `revue` rend, #758).
                if (nom in greffesParSchema) continue
                val haute = schemasHaut[nom] ?: error("schéma $nom absent de contrat/au-dessus/openapi.json")
                if (nom in schemas) {
                    require(memeSchema(schemas[nom], haute)) { "schéma $nom changé au-dessus du plancher : la greffe ne réécrit pas le plancher" }
                } else {
                    schemas[nom] = haute
                    aGreffer += schemasCites(haute)
                }
            }
            val auPlancher = ((lecteur.parse(plancher) as Map<*, *>)["components"] as Map<*, *>)["schemas"] as Map<*, *>
            // Un champ greffé par CHAMPS n'est jamais posé dans `required` du plancher : il n'est jugé qu'ici.
            facultatifs.filter { it in champs }.forEach { cite ->
                val haute = schemasHaut[cite.substringBefore('.')] as Map<*, *>
                require(cite.substringAfter('.') in (haute["required"] as? List<*>).orEmpty()) { "FACULTATIFS : $cite n'est pas requis — le retirer de la liste" }
            }
            facultatifs.filter { it !in champs }.forEach { cite ->
                val nom = cite.substringBefore('.')
                val champ = cite.substringAfter('.')
                require(nom !in auPlancher) { "FACULTATIFS : $nom est au plancher, que la greffe ne réécrit pas" }
                val haute = schemas[nom] as? Map<*, *> ?: error("FACULTATIFS : aucune route de GREFFES ne cite $nom")
                val requis = (haute["required"] as? List<*>).orEmpty()
                require(champ in requis) { "FACULTATIFS : $cite n'est pas requis — le retirer de la liste" }
                schemas[nom] = haute + ("required" to requis - champ)
            }
        }
        // Un point du plan des lots (#660) est un tuple de nombres (`prefixItems`, OpenAPI 3.1), que le générateur ne sait pas
        // lire : il en faisait des `JsonElement`. La même donnée, dite en liste, se lit `List<Double>` ; de même un tuple dont
        // toutes les places portent le même schéma (#639). Des places différentes arrêtent le build plutôt que de se lire à moitié.
        // Un booléen à valeur imposée (`const`, #812 : `AncienIn.desactive`) y devenait une énumération de booléens, qui ne se
        // compile pas : il se lit booléen, et le serveur dit la valeur qu'il refuse.
        fun lisibles(noeud: Any?): Any? = when (noeud) {
            is Map<*, *> -> {
                val tuple = noeud["prefixItems"] as? List<*>
                if (tuple == null) {
                    val lu = if (noeud["type"] == "boolean") noeud - "const" else noeud
                    lu.mapValues { lisibles(it.value) }
                } else {
                    val place = requireNotNull(tuple.distinct().singleOrNull() as? Map<*, *>) { "tuple illisible par le client généré : $noeud" }
                    noeud - "prefixItems" + ("items" to if (place["type"] == "number") place + ("format" to "double") else lisibles(place))
                }
            }
            is List<*> -> noeud.map { lisibles(it) }
            else -> noeud
        }
        sortie.get().asFile.apply {
            parentFile.mkdirs()
            writeText(groovy.json.JsonOutput.toJson(lisibles(contrat)))
        }
    }
}

openApiGenerate {
    generatorName.set("kotlin")
    // Nos gabarits, là où celui du générateur ne convient pas (lecture des dates, #44).
    templateDir.set(layout.projectDirectory.dir("gabarits").asFile.path)
    library.set("jvm-okhttp4")
    inputSpec.set(greffe)
    outputDir.set(genere)
    packageName.set("fr.coprofirst.api")
    apiPackage.set("fr.coprofirst.api.routes")
    modelPackage.set("fr.coprofirst.api.modeles")
    generateApiTests.set(false)
    generateModelTests.set(false)
    // kotlinx.serialization ne sait pas sérialiser `Any` : un objet libre du schéma
    // (`additionalProperties: true`) se lit en arbre JSON, sans perte.
    typeMappings.set(
        mapOf(
            "AnyType" to "JsonElement",
            "object" to "JsonObject",
        ),
    )
    importMappings.set(
        mapOf(
            "JsonElement" to "kotlinx.serialization.json.JsonElement",
            "JsonObject" to "kotlinx.serialization.json.JsonObject",
        ),
    )
    configOptions.set(
        mapOf(
            "serializationLibrary" to "kotlinx_serialization",
            "enumPropertyNaming" to "UPPERCASE",
            // Une valeur d'énumération qu'une installation plus récente ajoute se lit comme la
            // valeur de repli `UNKNOWN_DEFAULT_OPEN_API` : sans elle, toute la réponse échouait
            // au décodage (le Fil entier pour un registre neuf, #424). EnumerationsInconnuesTest.
            "enumUnknownDefaultCase" to "true",
            "sourceFolder" to "src/main/kotlin",
        ),
    )
}

// La version du contrat sur laquelle le client est généré — le PLANCHER — lue dans le
// contrat lui-même (`info.version`), jamais recopiée : l'app refuse une installation
// qui sert un contrat plus ancien (ses réponses ne se décoderaient pas). Et la version
// LOGICIELLE de la release du plancher (`PLANCHER` de contrat/plancher.env), que lit une
// porte de version logicielle (#485) pour se dire morte.
val contrat = layout.buildDirectory.dir("generated/contrat")
val genererVersionContrat by tasks.registering {
    val source = rootProject.file("contrat/openapi.json")
    val env = rootProject.file("contrat/plancher.env")
    val sortie = contrat
    inputs.files(source, env)
    outputs.dir(sortie)
    doLast {
        val racine = groovy.json.JsonSlurper().parse(source)
        fun lire(vararg chemin: String): Any? = chemin.fold(racine) { noeud, cle -> (noeud as? Map<*, *>)?.get(cle) }
        val version = lire("info", "version") as String
        require(Regex("""\d+\.\d+\.\d+""").matches(version)) { "info.version illisible : $version" }
        val logiciel = lirePlancherEnv(env)["PLANCHER"].orEmpty().removePrefix("v")
        require(Regex("""\d+\.\d+\.\d+""").matches(logiciel)) { "PLANCHER de contrat/plancher.env illisible : $logiciel" }
        // Ce que le contrat BORNE et que le client généré n'expose pas (comme l'iOS,
        // `LimitesNotifications`) : au-delà, le serveur répond 422.
        val selection = lire("components", "schemas", "SuppressionNotifications", "properties", "ids", "maxItems")
        require(selection is Int && selection > 0) { "SuppressionNotifications.ids.maxItems illisible : $selection" }
        // La recherche des affaires (#223) : en dessous de `minLength` de `q`, le serveur répond 422.
        val parametres = lire("paths", "/tickets/recherche", "get", "parameters") as? List<*>
        val recherche = parametres?.filterIsInstance<Map<*, *>>()?.firstOrNull { it["name"] == "q" }
            ?.let { (it["schema"] as? Map<*, *>)?.get("minLength") }
        require(recherche is Int && recherche > 0) { "GET /tickets/recherche, q.minLength illisible : $recherche" }
        val fichier = sortie.get().file("fr/coprofirst/api/Contrat.kt").asFile
        fichier.parentFile.mkdirs()
        fichier.writeText(
            "// GÉNÉRÉ par client-api/build.gradle.kts depuis contrat/openapi.json — NE PAS MODIFIER.\n" +
                "package fr.coprofirst.api\n\n" +
                "/** La version du contrat d'API sur laquelle ce client est généré : le plancher. */\n" +
                "const val VERSION_CONTRAT_PLANCHER = \"$version\"\n\n" +
                "/** La version logicielle de la release du plancher (`PLANCHER` de contrat/plancher.env). */\n" +
                "const val VERSION_LOGICIELLE_PLANCHER = \"$logiciel\"\n\n" +
                "/** Les identifiants qu'accepte UNE requête POST /notifications/supprimer-selection (`maxItems`). */\n" +
                "const val NOTIFICATIONS_SELECTION_PAR_REQUETE = $selection\n\n" +
                "/** En dessous, une frappe n'est pas une recherche d'affaires (`minLength` de `q`, `RECHERCHE_MIN` du site). */\n" +
                "const val RECHERCHE_AFFAIRES_MINIMALE = $recherche\n",
        )
    }
}

sourceSets["main"].kotlin.srcDir(genere.map { it.dir("src/main/kotlin") })
sourceSets["main"].kotlin.srcDir(contrat)
// La règle de la greffe est au build (buildSrc) : ses essais la compilent ici, là où la CI joue des tests.
sourceSets["test"].kotlin.srcDir(rootProject.file("buildSrc/src/main/kotlin/greffe"))
tasks.named("openApiGenerate") { dependsOn(greffer) }
tasks.named("compileKotlin") { dependsOn("openApiGenerate", genererVersionContrat) }

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
}
