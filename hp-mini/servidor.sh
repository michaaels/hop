#!/usr/bin/env bash
# Prepara y arranca un Hop Server 2.21 de prueba en un equipo Linux con Java 21. No necesita sudo.
#
#   bash servidor.sh instala ARCHIVO    descomprime hop-client-2.21.0-SNAPSHOT.zip en ~/hop-server-221
#   bash servidor.sh actualiza ARCHIVO  lo cambia por el de ese archivo, con la misma contraseña
#   bash servidor.sh clave              pide la contraseña del servidor, sin mostrarla, y la guarda
#   bash servidor.sh arranca [IP]       lo deja en marcha en el puerto 8182, solo en esa dirección
#   bash servidor.sh estado             dice si está en marcha, cuánta memoria usa y qué errores registró
#   bash servidor.sh para               lo detiene
set -euo pipefail

PUERTO=${PUERTO:-8182}
OPCIONES=${OPCIONES:--Xmx256m}
CARPETA=${CARPETA:-$HOME/hop-server-221}
HOP=$CARPETA/hop
REGISTRO=$CARPETA/servidor.log
# Donde el servidor guarda la auditoría. prueba.py usa la misma
AUDITORIA=/var/tmp/hop-221-auditoria

falla() { echo "$*" >&2; exit 1; }
procesos() { pgrep -f "org\.apache\.hop\.www\.HopServer [^ ]+ $PUERTO\$" || true; }

instala() {
  local zip=${1:-}
  command -v java > /dev/null || falla "Falta Java 21. En Debian: sudo apt install openjdk-21-jre-headless"
  [ -f "$zip" ] || falla "Indica el archivo: bash servidor.sh instala hop-client-2.21.0-SNAPSHOT.zip"
  [ ! -e "$HOP" ] || falla "Ya hay un Hop en $HOP. Para poner otro, quita antes esa carpeta."
  mkdir -p "$CARPETA"
  echo "Descomprimiendo. En un equipo lento tarda unos minutos."
  if command -v unzip > /dev/null; then unzip -q "$zip" -d "$CARPETA"; else python3 -m zipfile -e "$zip" "$CARPETA"; fi
  chmod +x "$HOP"/*.sh "$HOP/hop"
  echo "Instalado en $HOP"
}

actualiza() {
  [ -f "${1:-}" ] || falla "Indica el archivo: bash servidor.sh actualiza hop-client-2.21.0-SNAPSHOT.zip"
  [ -d "$HOP" ] || falla "No hay un Hop en $HOP. Usa: bash servidor.sh instala ARCHIVO"
  [ -z "$(procesos)" ] || falla "El servidor está en marcha. Páralo antes: bash servidor.sh para"
  [ ! -e "$HOP-anterior" ] || falla "Ya hay un $HOP-anterior. Quita antes esa carpeta, si no la necesitas."
  mv "$HOP" "$HOP-anterior"
  instala "$1"
  cp -p "$HOP-anterior/pwd/hop.pwd" "$HOP/pwd/hop.pwd"
  echo "Tiene la misma contraseña. El anterior queda en $HOP-anterior"
}

clave() {
  local una otra linea
  [ "$(locale charmap)" = UTF-8 ] || falla "La terminal no usa UTF-8, y así no se puede guardar una ñ."
  read -rsp "Contraseña nueva del servidor, mejor con una ñ o una tilde: " una; echo
  read -rsp "Repítela: " otra; echo
  [ -n "$una" ] && [ "$una" = "$otra" ] || falla "No coinciden o está vacía. No se ha cambiado nada."
  if ! printf '%s' "$una" | LC_ALL=C grep -q '[^ -~]'; then
    echo "Aviso: no lleva ninguna ñ ni tilde, así que la prueba no comprobará esas letras. Se guarda igual."
  fi
  echo "Convirtiendo la contraseña. En un equipo lento tarda más de un minuto."
  linea=$(cd "$HOP" && HOP_OPTIONS=-Xmx128m ./hop-encrypt.sh -server "$una" 2> /dev/null | grep '^OBF:' | tail -1)
  [ -n "$linea" ] || falla "Hop no pudo convertir la contraseña. No se ha cambiado nada."
  (umask 077; printf 'cluster: %s,default\n' "$linea" > "$HOP/pwd/hop.pwd.nuevo")
  mv "$HOP/pwd/hop.pwd.nuevo" "$HOP/pwd/hop.pwd"
  echo "Guardada para el usuario cluster. Si el servidor estaba en marcha, reinícialo."
}

arranca() {
  local ip=${1:-$(ip -4 route get 1.1.1.1 | sed -n 's/.* src \([0-9.]*\).*/\1/p')}
  [ -n "$ip" ] || falla "No encuentro la dirección de este equipo. Indícala: bash servidor.sh arranca 192.168.1.50"
  [ -z "$(procesos)" ] || falla "Ya hay un Hop Server en el puerto $PUERTO."
  ! grep -q 'OBF:1v8w1uh21z7k1ym71z7i1ugo1v9q' "$HOP/pwd/hop.pwd" ||
    falla "Sigue la contraseña inicial de Hop. Cámbiala antes: bash servidor.sh clave"
  cd "$HOP"
  # El servidor necesita en su propio proyecto la ubicación donde guarda la auditoría, para enseñarla
  local ubicaciones=config/projects/default/metadata/execution-info-location
  mkdir -p "$ubicaciones"
  cat > "$ubicaciones/auditoria.json" << FIN
{"name": "auditoria", "dataLoggingDelay": "500", "dataLoggingInterval": "1000", "executionInfoLocation":
 {"caching-file-location": {"rootFolder": "$AUDITORIA", "createParentFolder": true}}}
FIN
  # La dirección concreta, y no 0.0.0.0, para no abrirlo en otras redes ni en direcciones IPv6 públicas
  HOP_OPTIONS=$OPCIONES nohup ./hop-server.sh "$ip" "$PUERTO" > "$REGISTRO" 2>&1 < /dev/null &
  echo "Arrancando. En un equipo lento puede tardar un par de minutos."
  for _ in $(seq 1 300); do
    if (exec 3<> "/dev/tcp/$ip/$PUERTO") 2> /dev/null; then
      echo "En marcha en $ip:$PUERTO"
      return
    fi
    kill -0 $! 2> /dev/null || break
    sleep 1
  done
  tail -15 "$REGISTRO" >&2
  falla "No arrancó. Arriba está el final de $REGISTRO"
}

estado() {
  local p
  p=$(procesos)
  if [ -n "$p" ]; then
    echo "En marcha en el puerto $PUERTO"
    awk '/VmRSS/{printf "Memoria: %d MB\n", $2/1024} /VmSwap/{printf "En swap: %d MB\n", $2/1024}' "/proc/$(echo "$p" | tail -1)/status"
  else
    echo "Detenido"
  fi
  [ ! -f "$REGISTRO" ] || echo "NullPointerException en el registro: $(grep -c NullPointerException "$REGISTRO" || true)"
}

para() {
  local p
  p=$(procesos)
  [ -n "$p" ] || { echo "No estaba en marcha"; return; }
  # shellcheck disable=SC2086
  kill $p
  for _ in $(seq 1 30); do [ -n "$(procesos)" ] || { echo "Detenido"; return; }; sleep 1; done
  falla "No se detuvo en 30 segundos."
}

case "${1:-}" in
  clave | estado | para) "$1" ;;
  instala | actualiza | arranca) "$1" "${2:-}" ;;
  *) sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
