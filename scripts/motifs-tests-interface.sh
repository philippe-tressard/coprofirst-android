#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# Les motifs interdits des tests d'interface — lu par verifier-depot.sh (`.`), qui fournit `interdire`, `autotest_motif`,
# `echec` et `FICHIERS` ; il ne se lance pas seul (#535).
[ "${BASH_SOURCE[0]}" != "$0" ] || { echo "❓ INCONNU : motifs-tests-interface.sh se lit par scripts/verifier-depot.sh"; exit 2; }

# Les tests d'interface touchent par LE geste commun, `toucher` (androidTest, commun/Gestes.kt) :
# il amène l'élément à l'écran (liste paresseuse, page ou barre qui défile), vérifie qu'il
# est affiché, puis touche. Un `performClick` direct sur un élément hors de l'écran se
# perd, et le test tombe plus loin sans dire pourquoi (trois chutes le même soir, #119).
# Le geste lui-même touche d'un trait, par `dispatchTouchEvent` (#468) : cette voie lui reste.
CLIC_DIRECT='\.performClick\(|\.dispatchTouchEvent\('
autotest_motif "toucher hors du geste commun" "$CLIC_DIRECT" '        ecran.onNodeWithTag(r).performClick()' '        ecran.toucherTag(r)'
autotest_motif "toucher injecté hors du geste commun" "$CLIC_DIRECT" '        vue.dispatchTouchEvent(appui)' '        ecran.toucherTag(r)'
interdire "$CLIC_DIRECT" "toucher écrit à la main dans un test d'interface — passer par toucher (commun/Gestes.kt)" \
  '^tests-interface-communs/fr/coprofirst/app/commun/Gestes\.kt$' '^((app|montre)/src/androidTest|tests-interface-communs)/.*\.kt$'
# Le retour du système passe par `retourDuSysteme` (androidTest, navigation/NavigationDeTest.kt) :
# `Espresso.pressBack()` attend que la fenêtre ait le focus, jusqu'à 10 s, et rougissait la
# tablette de la CI sans rien dire de l'écran (RootViewWithoutFocusException, #364).
RETOUR_ESPRESSO='Espresso\.pressBack|pressBackUnconditionally|^import androidx\.test\.espresso\.Espresso\.pressBack'
autotest_motif "retour par Espresso" "$RETOUR_ESPRESSO" '        Espresso.pressBack()' '        ecran.retourDuSysteme()'
interdire "$RETOUR_ESPRESSO" "retour du système par Espresso dans un test d'interface — passer par retourDuSysteme (navigation/NavigationDeTest.kt)" \
  '' '^((app|montre)/src/androidTest|tests-interface-communs)/.*\.kt$'

# Une page de « Plus » s'ouvre par LE geste des tests (#69) : la barre latérale d'une fenêtre large
# (la tablette de la CI), sinon « Plus » puis l'entrée. Recopier « Plus » fait tomber la tablette.
PLUS_MAIN='toucherTexte\("Plus"\)'
autotest_motif "« Plus » hors du geste commun" "$PLUS_MAIN" '        ecran.toucherTexte("Plus")' '        ecran.ouvrirLaPageDePlus("profil")'
interdire "$PLUS_MAIN" "« Plus » touché à la main dans un test d'interface — passer par ouvrirLaPageDePlus (navigation/NavigationDeTest.kt)" \
  '^app/src/androidTest/java/fr/coprofirst/app/navigation/NavigationDeTest\.kt$' '^app/src/androidTest/.*\.kt$'

# Les tests d'interface ATTENDENT par les attentes communes (commun/Gestes.kt : attendre,
# attendreTag, attendreTexte, attendreDisparition…, attendreQue) : 24 aides privées les
# recopiaient — chacune son délai, son arbre fusionné ou non, son message (#139).
ATTENTE_PRIVEE='private fun (attendre|disparait|disparu|absent)[A-Za-z]*\('
autotest_motif "attente recopiée" "$ATTENTE_PRIVEE" '    private fun attendre(tag: String) = ecran.waitUntil(DELAI_MS) {' '        ecran.attendreTag(tag)'
interdire "$ATTENTE_PRIVEE" "attente écrite à la main dans un test d'interface — passer par les attentes de commun/Gestes.kt" \
  "" '^((app|montre)/src/androidTest|tests-interface-communs)/.*\.kt$'

# La règle des tests d'interface est la v2 (`junit4.v2.createComposeRule`) : ses effets
# tournent sur un `StandardTestDispatcher`, au fil principal. La v1 (dépréciée) les menait
# sur un `UnconfinedTestDispatcher` : un chargement revenu du fil d'E/S ou une animation
# reprenait sur un autre fil, et Compose y observait des lectures — « Detected
# multithreaded access to SnapshotStateObserver », par intermittence (CI de #80, #119).
REGLE_V1='androidx\.compose\.ui\.test\.junit4\.create[A-Za-z]*ComposeRule'
autotest_motif "règle de test v1" "$REGLE_V1" 'import androidx.compose.ui.test.junit4.createComposeRule' 'import androidx.compose.ui.test.junit4.v2.createComposeRule'
interdire "$REGLE_V1" "règle de test v1 (dépréciée, effets hors du fil principal) — junit4.v2" "" '^((app|montre)/src/(androidTest|test)|tests-interface-communs)/.*\.kt$'

# La résidence simulée des tests d'interface SERT LE PLANCHER (#311, leçon de coprofirst-ios#333) :
# une `Installation(` sans contrat y cache ce que le plancher offre par défaut (signaler,
# masquer), et un test affirme l'absence d'un geste que la vraie app montre. `residenceSimulee`.
INSTALLATION_NUE='(^|[^[:alnum:]_])Installation\('
autotest_motif "installation simulée" "$INSTALLATION_NUE" '    SessionOuverte(Installation("https://r.test", "G"), s)' '    SessionOuverte(residenceSimulee("https://r.test", "G"), s)'
interdire "$INSTALLATION_NUE" "Installation construite à la main dans un test d'interface — residenceSimulee (elle sert le plancher)" '/commun/ResidenceSimulee\.kt$' '^app/src/androidTest/.*\.kt$'
