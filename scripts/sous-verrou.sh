#!/bin/bash
# SPDX-FileCopyrightText: 2026 Philippe TRESSARD
# SPDX-License-Identifier: AGPL-3.0-or-later WITH LicenseRef-CoproFirst-Magasins
#
# sous-verrou.sh <libellé> -- <commande…> — lance une TÂCHE LOURDE du poste (Gradle,
# émulateur) sous le verrou commun du poste (`~/.claude/bin/verrou_poste.py`,
# claude-config#552, #55) : une seule à la fois sur le Mac, dans l'ordre d'arrivée. Le
# verrou DEVIENT ce script (même pid), qui attend la commande et rend son code.
#
# - Arrêté par son pid (TERM, INT, HUP), il emporte tout ce que la commande a lancé, PUIS sort et
#   relâche le verrou (#853) : Gradle ou l'émulateur continuaient hors verrou, à côté de la tâche
#   suivante. Le démon Gradle, partagé, n'est pas un descendant : son client arrêté, il annule le build,
#   en quelques secondes. Qui n'obéit pas en ATTENTE_DESCENDANTS secondes est forcé. `kill -9` ne laisse
#   rien faire : ne pas s'en servir.
# - Déjà sous le verrou (`VERROU_POSTE_TENU`) : la commande tourne telle quelle.
# - Sans le verrou commun (la CI, un autre poste) : la commande tourne telle quelle, et il
#   le dit.
# `VERROU_POSTE` remplace le chemin du verrou (les tests).
set -uo pipefail

# Les descendants de $1, chacun avant les siens : un script ne passe pas à sa commande suivante parce
# que la courante vient d'être arrêtée. Par filiation, jamais par nom — à partir de la COMMANDE : le
# gardien du verrou est lui aussi un enfant de ce script, et l'arrêter rendrait le verrou trop tôt.
descendants() {
  local p
  for p in $(pgrep -P "$1"); do
    DESCENDANTS+=("$p")
    descendants "$p"
  done
}
restants() {
  local p
  for p in ${DESCENDANTS[@]+"${DESCENDANTS[@]}"}; do kill -0 "$p" 2>/dev/null && echo "$p"; done
}
emporter() {  # <code de sortie>
  trap '' TERM INT HUP
  COMMANDE=${COMMANDE:-$(jobs -p)}  # un signal reçu entre son lancement et `COMMANDE=$!`
  DESCENDANTS=(${COMMANDE:+"$COMMANDE"})
  [ -z "$COMMANDE" ] || descendants "$COMMANDE"
  local p fin=$((SECONDS + ${ATTENTE_DESCENDANTS:-90}))
  # shellcheck disable=SC2046  # des numéros de processus, un par mot
  kill $(restants) 2>/dev/null
  while [ -n "$(restants)" ] && [ "$SECONDS" -lt "$fin" ]; do sleep 0.2; done
  if [ -n "$(restants)" ]; then
    for p in $(restants); do descendants "$p"; done  # ce qu'un ménage a pu lancer depuis
    # shellcheck disable=SC2046
    kill -KILL $(restants) 2>/dev/null
    sleep 0.5
  fi
  exit "$1"
}
if [ "${1:-}" = "--tenir" ]; then  # la commande, une fois le verrou pris
  shift
  COMMANDE=""
  trap 'emporter 143' TERM
  trap 'emporter 130' INT
  trap 'emporter 129' HUP
  # En arrière-plan : bash ne répond à un signal qu'à la fin d'une commande de premier plan. Mais `&` fait ignorer
  # SIGINT et SIGQUIT à la commande et à tout ce qu'elle lance (#853) : rendus avant de la lancer, sous le même pid.
  python3 -I -c 'import os, signal, sys
for s in (signal.SIGINT, signal.SIGQUIT): signal.signal(s, signal.SIG_DFL)
try: os.execvp(sys.argv[1], sys.argv[1:])
except OSError as e: sys.exit(print(f"{sys.argv[1]} : {e.strerror}", file=sys.stderr) or 127)' "$@" <&0 &
  COMMANDE=$!
  wait "$COMMANDE"
  exit $?
fi

libelle=${1:?libellé attendu}
shift
[ "${1:-}" = "--" ] && shift
VERROU=${VERROU_POSTE:-$HOME/.claude/bin/verrou_poste.py}
if [ -n "${VERROU_POSTE_TENU:-}" ]; then
  exec "$@"
fi
if [ ! -f "$VERROU" ]; then
  echo "ℹ️  sans verrou commun du poste ($VERROU absent) : « $libelle » tourne seul" >&2
  exec "$@"
fi
export VERROU_POSTE_TENU=1
exec python3 "$VERROU" prendre --libelle "$libelle" --depot "$PWD" -- bash "$0" --tenir "$@"
