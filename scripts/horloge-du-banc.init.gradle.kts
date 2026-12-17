// SPDX-FileCopyrightText: 2026 Philippe TRESSARD
// SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
//
// L'horloge du banc décalé (#599) : chaque tâche de tests JVM tourne sous libfaketime, l'heure
// avancée de BANC_DECALAGE (« +365d »). Un test qui juge une date figée contre l'heure réelle
// (Instant.now(), le `maintenant` par défaut) rougit ici avant de rougir le jour venu — le
// 17/12/2026, une liaison de la montre expirée à 10:00 UTC faisait tomber tout commit (#597).
// Seul le workflow « Tests JVM dans un an » s'en sert (Linux : LD_PRELOAD ; macOS ne décale
// pas les attentes de la JVM, qui y pend). La sonde HorlogeDuBancTest prouve que le décalage
// a pris : sans lui, INCONNU, jamais vert. Le build du dépôt n'en sait rien.
gradle.allprojects {
    tasks.withType(Test::class.java).configureEach {
        val bibliotheque = System.getenv("BANC_LIB") ?: error("BANC_LIB : le chemin de libfaketime")
        val decalage = System.getenv("BANC_DECALAGE") ?: error("BANC_DECALAGE : « +365d »")
        val attendu = System.getenv("BANC_JOUR_ATTENDU") ?: error("BANC_JOUR_ATTENDU : le jour UTC que la sonde attend au moins")
        environment("LD_PRELOAD", bibliotheque)
        environment("FAKETIME", decalage)
        environment("FAKETIME_DONT_FAKE_MONOTONIC", "1")
        environment("BANC_JOUR_ATTENDU", attendu)
        outputs.upToDateWhen { false }
    }
}
