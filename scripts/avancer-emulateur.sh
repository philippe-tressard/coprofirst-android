#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# avancer-emulateur.sh JOURS ./gradlew … :app:connectedDebugAndroidTest (#605) — avance l'horloge
# de l'émulateur de JOURS jours, puis lance la commande, à laquelle il ajoute le jour que la sonde
# HorlogeDuBancInterfaceTest doit lire (argument d'instrumentation `banc_jour_attendu`).
# Un test d'interface qui juge une date figée contre l'heure réelle rougit alors avant son jour
# (le pendant JVM : scripts/horloge-du-banc.init.gradle.kts, #599).
# L'heure automatique est coupée (l'émulateur la resynchroniserait), puis la date est posée en
# root (image google_apis). Le serveur local des tests fabrique son certificat sur l'appareil, à
# son heure : il suit le décalage. Une horloge qui n'a pas bougé : INCONNU (sortie 2), jamais vert.
# CI seulement : l'AVD du poste est partagé, et son instantané garderait la date.
set -euo pipefail
[ "${GITHUB_ACTIONS:-}" = true ] || { echo "❌ avancer-emulateur.sh : CI seulement (l'AVD du poste est partagé)" >&2; exit 1; }
[ $# -ge 2 ] && [[ "$1" =~ ^[0-9]+$ ]] || { echo "usage : avancer-emulateur.sh JOURS commande…" >&2; exit 1; }
jours=$1
shift
adb root >/dev/null
adb wait-for-device
for _ in $(seq 1 30); do
  [ "$(adb shell id -u | tr -d '\r')" = 0 ] && break
  sleep 1
done
adb shell settings put global auto_time 0
adb shell date -u "$(date -u -d "+${jours} days" +%m%d%H%M%Y.%S)" >/dev/null
attendu=$(date -u -d "+$((jours - 1)) days" +%F)
lu=$(adb shell date -u +%F | tr -d '\r')
if [[ "$lu" < "$attendu" ]]; then
  echo "❓ INCONNU : l'émulateur dit $lu, le banc l'attendait au $attendu au moins" >&2
  exit 2
fi
echo "Horloge de l'émulateur avancée de $jours jours : $lu"
exec "$@" "-Pandroid.testInstrumentationRunnerArguments.banc_jour_attendu=$attendu"
