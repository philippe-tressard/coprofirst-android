#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# tests-interface.sh — les tests d'interface au poste, sur l'émulateur (AVD
# « coprofirst »). La CI les joue aussi (job « Interface ») : c'est elle qui fait foi.
#
# - Une seule tâche lourde au poste à la fois : une suite xcodebuild ou un autre
#   émulateur en cours → on n'ouvre pas le nôtre (sortie 3), on attend leur fin.
# - L'instrumentation tourne DÉTACHÉE sur l'appareil : l'adb du poste redémarre
#   parfois, et un `am instrument` attaché mourrait avec lui (constaté le 15/11/2026).
# - Toute attente est BORNÉE (#836) : le 31/12/2026, un émulateur qui s'éteignait est passé
#   inaperçu, le second lancé sur le même AVD s'est refermé, et le script l'a attendu 26 minutes
#   en tenant le verrou du poste. Passé le délai, il dit ce qu'il attendait et rend le verrou
#   (sortie 2) — `scripts/test_tests_interface.py`.
# - L'émulateur s'arrête à la fin s'il a été démarré ici, et le verrou n'est rendu qu'une fois son
#   processus fini.
# - Aucun résultat lu : INCONNU (sortie 2), jamais OK.
#   $1 (facultatif) : une classe ou une méthode (`-e class`).
#   ARGUMENTS (environnement, facultatif) : d'autres `-e clé valeur` de l'instrumentation.
#   RAPATRIER (environnement, facultatif) : `<dossier de l'appareil>:<dossier du poste>`,
#   copié avant l'arrêt de l'émulateur (les captures du Play Store : captures-play.sh).
set -uo pipefail
cd "$(dirname "$0")/.."
# Une tâche lourde du poste : sous le verrou commun (#55), elle attend son tour.
[ -n "${VERROU_POSTE_TENU:-}" ] || exec bash scripts/sous-verrou.sh "tests d'interface Android" -- bash scripts/tests-interface.sh "$@"
SDK=${ANDROID_HOME:-$(brew --prefix 2>/dev/null)/share/android-commandlinetools}
ADB=$SDK/platform-tools/adb
export ANDROID_HOME=$SDK
export JAVA_HOME=${JAVA_HOME:-$(brew --prefix openjdk@21 2>/dev/null)/libexec/openjdk.jdk/Contents/Home}

# Les bornes, en secondes : le démarrage, l'arrêt, les tests ; un appel d'adb, qui se fige parfois.
ATTENTE_EMULATEUR=${ATTENTE_EMULATEUR:-300}
ATTENTE_ARRET=${ATTENTE_ARRET:-60}
ATTENTE_RESULTAT=${ATTENTE_RESULTAT:-720}
ATTENTE_ADB=${ATTENTE_ADB:-10}
borne() { perl -e 'alarm shift; exec @ARGV or exit 127' "$@"; }  # macOS n'a pas `timeout`

# Les émulateurs par leur EXÉCUTABLE (le premier mot de la commande), pas par tout son texte :
# `pgrep -f` trouvait aussi la ligne de commande de qui lance ce script, si elle nommait
# l'émulateur. Pas par `comm` : macOS le coupe à 16 caractères, et aucun n'était jamais vu (#836).
emulateurs() { ps -axww -o pid=,args= | awk '$2 ~ /qemu-system[^\/]*$/'; }
le_notre() { emulateurs | grep -q -- '-avd coprofirst'; }
if [ -n "$(emulateurs)" ] && ! le_notre; then
  echo "⏸  un autre émulateur tourne : une seule tâche lourde au poste — relancer à sa fin" >&2
  exit 3
fi
# Une commande d'adb, reprise 30 s s'il redémarre ; figée, elle ne l'est qu'une fois (installer dure).
a() {
  local fin=$((SECONDS + 30))
  while [ "$SECONDS" -lt "$fin" ]; do
    [ "$(borne "$ATTENTE_ADB" "$ADB" get-state 2>/dev/null)" = device ] && borne 300 "$ADB" "$@" 2>/dev/null && return 0
    le_notre || return 1
    sleep 2
  done
  return 1
}

LANCE=""  # le processus de l'émulateur démarré ici
JOURNAL=$(mktemp)
lance_vit() { [ -n "$LANCE" ] && kill -0 "$LANCE" 2>/dev/null; }
# Un émulateur déjà là ne compte pour démarré que s'il répond ; s'il finit de s'éteindre, on en
# lance un. Celui d'ici, mort au lancement, ne se relance pas : la cause est dans son journal.
attendre_emulateur() {
  local fin=$((SECONDS + ATTENTE_EMULATEUR))
  while [ "$SECONDS" -lt "$fin" ]; do
    if ! le_notre && ! lance_vit; then
      if [ -n "$LANCE" ]; then
        echo "❓ INCONNU : l'émulateur « coprofirst » s'est arrêté seul — $(tail -n 3 "$JOURNAL")" >&2
        exit 2
      fi
      nohup "$SDK/emulator/emulator" -avd coprofirst -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect >"$JOURNAL" 2>&1 &
      LANCE=$!
    fi
    [ "$(borne "$ATTENTE_ADB" "$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return 0
    sleep 1
  done
  echo "❓ INCONNU : l'émulateur « coprofirst » n'a pas répondu en $ATTENTE_EMULATEUR s (attendu : sys.boot_completed = 1)." \
    "Processus : $(emulateurs | awk '{print $1}' | tr '\n' ' ')" >&2
  exit 2
}
fini() {  # <secondes> : l'émulateur d'ici est-il arrêté avant ce délai ?
  local fin=$((SECONDS + $1))
  while lance_vit; do [ "$SECONDS" -lt "$fin" ] || return 1; sleep 0.5; done
}
arreter() {
  if lance_vit; then
    borne "$ATTENTE_ADB" "$ADB" emu kill >/dev/null 2>&1
    fini "$ATTENTE_ARRET" || { kill "$LANCE"; fini 5; } || { kill -KILL "$LANCE"; fini 5; } \
      || echo "❌ l'émulateur (processus $LANCE) survit à l'arrêt" >&2
  fi
  rm -f "$JOURNAL"
}
trap arreter EXIT
attendre_emulateur

# Le démon partagé du poste (gradle.properties) : jamais --no-daemon ici.
./gradlew -q :app:assembleDebug :app:assembleDebugAndroidTest || exit 1
attendre_emulateur  # celui d'un autre a pu s'éteindre pendant le build
# `-d` : la version se déduit du nombre de commits ; une branche plus courte que la dernière
# build installée rétrogradait, et l'installation était refusée (en silence : la raison
# d'adb est désormais dite).
installer() {
  local sortie
  sortie=$(a install -r -d "$1") || { echo "❓ INCONNU : installation impossible ($1) — $sortie" >&2; exit 2; }
}
installer app/build/outputs/apk/debug/app-debug.apk
installer app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
FILTRE=${1:+-e class $1}
# L'exécuteur se lit dans le build (une seule déclaration) : recopié ici, il a divergé (#476).
EXECUTEUR=$(sed -n 's/.*testInstrumentationRunner = "\(.*\)".*/\1/p' app/build.gradle.kts)
[ -n "$EXECUTEUR" ] || { echo "❓ INCONNU : testInstrumentationRunner introuvable dans app/build.gradle.kts" >&2; exit 2; }
a shell "rm -f /data/local/tmp/resultat.txt; nohup am instrument -w -r $FILTRE ${ARGUMENTS:-} fr.coprofirst.app.test/$EXECUTEUR > /data/local/tmp/resultat.txt 2>&1 &"
fin=$((SECONDS + ATTENTE_RESULTAT))
while le_notre && [ "$SECONDS" -lt "$fin" ]; do
  sleep 2
  a shell cat /data/local/tmp/resultat.txt | grep -q 'INSTRUMENTATION_CODE' && break
done
le_notre || echo "❓ l'émulateur s'est arrêté pendant les tests" >&2
RESULTAT=$(a shell cat /data/local/tmp/resultat.txt 2>/dev/null)
# Le résultat ENTIER reste au poste (l'émulateur s'éteint et l'emporte) : le nom de chaque
# test en échec et sa pile s'y lisent ; ici, le test en échec puis son message.
mkdir -p app/build/outputs && printf '%s\n' "$RESULTAT" > app/build/outputs/tests-interface-resultat.txt
if [ -n "${RAPATRIER:-}" ]; then
  mkdir -p "${RAPATRIER#*:}" && a pull "${RAPATRIER%%:*}/." "${RAPATRIER#*:}" >/dev/null \
    || echo "❓ INCONNU : rien à rapatrier de ${RAPATRIER%%:*}" >&2
fi
awk '/INSTRUMENTATION_STATUS: class=/{c=$0} /INSTRUMENTATION_STATUS: test=/{t=$0}
     /INSTRUMENTATION_STATUS: stack=/{sub(/.*class=/,"",c); sub(/.*test=/,"",t); print "✗ " c "." t; print "  " $0}' <<< "$RESULTAT" | sed 's/INSTRUMENTATION_STATUS: stack=//'
grep -E 'FAILURES|^OK \(|Tests run' <<< "$RESULTAT"
echo "Résultat entier : app/build/outputs/tests-interface-resultat.txt"
# « OK (0 tests) » : rien n'a été joué (un filtre qui ne trouve rien), ce n'est pas un vert (#477).
if grep -q '^OK (0 tests)' <<< "$RESULTAT"; then echo "❌ aucun test joué" >&2; exit 1; fi
if grep -q '^OK (' <<< "$RESULTAT"; then exit 0; fi
if grep -q 'FAILURES' <<< "$RESULTAT"; then exit 1; fi
echo "❓ INCONNU : aucun résultat lu en $ATTENTE_RESULTAT s au plus (instrumentation interrompue ?)" >&2
exit 2
