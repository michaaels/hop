#!/usr/bin/env python3
"""Escribe publicar-en-apache-hop.sh con los textos de textos/.

El guion solo enseña lo que ya se puede publicar y hace una sola pregunta. Lo que depende de algo que
Apache Hop aún no ha fusionado no aparece.
"""

from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
FIN = "FIN_DEL_TEXTO"

# entrega, rama, en qué se apoya (pull request, rama o nada), título del aviso si le falta, título
# del pull request y qué es
ENTREGAS = [
    ("2", "mcp-run-scope", "10274", "",
     "hop mcp serve: a run scope, to start and stop pipelines and workflows, part of #10277",
     "Ejecutar y parar flujos en local"),
    ("3", "mcp-run-remote", "mcp-run-scope", "",
     "hop mcp serve: the run scope on a Hop server, part of #10277",
     "Ejecutar y parar flujos en un Hop Server"),
    ("4", "mcp-run-checks", "mcp-run-scope", "",
     "hop mcp serve: verify_file and test_connection in the run scope, part of #10277",
     "Probar conexiones y verificar archivos"),
    ("8", "mcp-pipeline-settings", "mcp-all-options",
     "[Feature Request]: hop mcp serve: propose parameters, error handling, copies and partitioning",
     "hop mcp serve: propose parameters, error handling, copies and partitioning, fixes #ISSUE",
     "Parámetros, manejo de errores, copias y particiones"),
    ("10", "mcp-table-uses", "",
     "[Feature Request]: hop mcp harvest: the database tables that transforms and actions use",
     "hop mcp harvest: the database tables that transforms and actions use, fixes #ISSUE",
     "Buscar qué flujos usan una tabla"),
    ("11", "mcp-undo-proposal", "",
     "[Feature Request]: hop mcp serve: undo an applied proposal",
     "hop mcp serve: undo_proposal puts the file of an applied proposal back, fixes #ISSUE",
     "Deshacer un cambio aplicado"),
    ("12", "mcp-compare-files", "",
     "[Feature Request]: hop mcp serve: compare two pipelines or workflows",
     "hop mcp serve: compare_files tells how two pipelines or workflows differ, fixes #ISSUE",
     "Comparar dos flujos"),
    ("13", "mcp-compare-environments", "mcp-manage-scope",
     "[Feature Request]: hop mcp serve: compare the variables of two environments",
     "hop mcp serve: compare_environments tells how two environments differ, fixes #ISSUE",
     "Comparar dos entornos"),
    ("14", "mcp-execution-rows", "mcp-run-scope",
     "[Feature Request]: hop mcp serve: sample rows of an execution",
     "hop mcp serve: get_execution_rows gives sample rows of an execution, fixes #ISSUE",
     "Ver filas de muestra de una ejecución"),
]

AVISO = """### What would you like to happen?

%s

### Issue Priority

Priority: 3

### Issue Component

Component: AI"""


def texto(nombre):
    return (RAIZ / "textos" / (nombre + ".md")).read_text(encoding="utf-8").strip()


def archivos():
    for n, _, _, aviso, _, _ in ENTREGAS:
        if aviso:
            yield "issue" + n, AVISO % texto(n + ".issue")
        yield "pr" + n, texto(n + ".pr") + "\n\n" + texto("end-of-every-pr")


def guion():
    textos = ""
    for nombre, contenido in archivos():
        assert FIN not in contenido
        textos += "cat > \"$carpeta/%s.md\" <<'%s'\n%s\n%s\n" % (nombre, FIN, contenido, FIN)
    filas = ""
    for entrega in ENTREGAS:
        assert not any("|" in dato for dato in entrega)
        filas += "|".join(entrega) + "\n"
    return PLANTILLA.replace("@TEXTOS@", textos).replace("@ENTREGAS@\n", filas)


PLANTILLA = r"""#!/usr/bin/env bash
# Publica en apache/hop lo que ya está listo de lo preparado en michaaels/hop. Mira qué toca, lo
# enseña y hace una sola pregunta. Usa tu propia sesión de GitHub (el programa gh): ni guarda ni
# muestra tu contraseña. Se puede repetir sin duplicar nada.
set -euo pipefail

REPO=apache/hop
CUENTA=michaaels

if ! command -v gh >/dev/null; then
  echo "Falta GitHub CLI. Instálalo con:  sudo dnf install gh"
  exit 1
fi
if ! gh auth status --hostname github.com >/dev/null 2>&1; then
  echo "Primero entra en GitHub con tu cuenta. Se abrirá el navegador."
  gh auth login --hostname github.com --git-protocol https --web
fi
quien=$(gh api user --jq .login)
if [ "$quien" != "$CUENTA" ]; then
  echo "Has entrado como '$quien' y hace falta '$CUENTA'. Cambia de cuenta con:  gh auth login"
  exit 1
fi

carpeta=$(mktemp -d)
trap 'rm -rf "$carpeta"' EXIT
@TEXTOS@
# entrega|rama|en qué se apoya|título del aviso|título del pull request|qué es
cat > "$carpeta/entregas" <<'FIN_DE_LA_LISTA'
@ENTREGAS@
FIN_DE_LA_LISTA

pide() {
  gh api "$1" --jq "$2" || {
    echo "GitHub no ha contestado bien. No sigas: prueba otra vez en un rato." >&2
    return 1
  }
}

# El número del pull request de una rama, o nada si no lo tiene
pull_request() {
  pide "repos/$REPO/pulls?state=all&head=$CUENTA:$1" '.[0].number // empty'
}

direcciones=""
apunta() {
  echo "  $1"
  direcciones="$direcciones$1"$'\n'
}

# El aviso de una entrega: lo crea si no existe y deja su número en 'numero'
aviso() {
  export TITULO_ISSUE=$2
  numero=$(pide "repos/$REPO/issues?creator=$CUENTA&state=all&per_page=100" \
    '[.[] | select(.title == env.TITULO_ISSUE and (has("pull_request") | not)) | .number][0] // empty')
  if [ -z "$numero" ]; then
    numero=$(gh api -X POST "repos/$REPO/issues" -f title="$2" \
      -F body=@"$carpeta/issue$1.md" --jq .number)
  fi
  apunta "https://github.com/$REPO/issues/$numero"
}

cambio() {
  local n=$1 rama=$2 titulo=$3 pr
  sed -i "s/#ISSUE/#$numero/" "$carpeta/pr$n.md"
  pr=$(gh api -X POST "repos/$REPO/pulls" -f title="${titulo/\#ISSUE/#$numero}" \
    -f head="$CUENTA:$rama" -f base=main -F body=@"$carpeta/pr$n.md" --jq .html_url)
  apunta "$pr"
}

# Está lista si no se apoya en nada, o si se fusionó aquello en lo que se apoya y la rama ya lo lleva
: > "$carpeta/listas"
while IFS='|' read -r -u 3 n rama base titulo_aviso titulo que; do
  publicado=$(pull_request "$rama")
  [ -z "$publicado" ] || continue
  if [ -z "$base" ]; then
    echo "$n|$rama|$titulo_aviso|$titulo|$que" >> "$carpeta/listas"
    continue
  fi
  if [[ $base != [0-9]* ]]; then
    base=$(pull_request "$base")
    [ -n "$base" ] || continue
  fi
  fusion=$(pide "repos/$REPO/pulls/$base" 'select(.merged) | .merge_commit_sha')
  [ -n "$fusion" ] || continue
  faltan=$(pide "repos/$REPO/compare/$fusion...$CUENTA:$rama" .behind_by)
  if [ "$faltan" = 0 ]; then
    echo "$n|$rama|$titulo_aviso|$titulo|$que" >> "$carpeta/listas"
  else
    echo "Pídele a Claude que ponga al día la entrega $n: ya se fusionó lo que esperaba (#$base)."
  fi
done 3< "$carpeta/entregas"

if [ ! -s "$carpeta/listas" ]; then
  echo "Ahora mismo no hay nada que publicar."
  exit 0
fi

echo "Esto se publica en https://github.com/$REPO con tu cuenta ($quien), a la vista de todos:"
echo
while IFS='|' read -r -u 3 n _ _ _ que; do
  echo "  $n. $que"
done 3< "$carpeta/listas"
echo
echo "Hop pide esta declaración para aceptar tu código:"
echo "  \"I hereby declare this contribution to be licensed under the Apache License 2.0\""
echo "  (Declaro que esta contribución se cede con la licencia Apache 2.0)"
echo
read -r -p "¿Haces esa declaración y lo publico todo? (s/n) " respuesta || respuesta=n
case "$respuesta" in
  [sS]*) ;;
  *)
    echo "No se ha publicado nada."
    exit 0
    ;;
esac
sed -i 's/^- \[ \] I hereby declare/- [x] I hereby declare/' "$carpeta"/pr*.md

echo
while IFS='|' read -r -u 3 n rama titulo_aviso titulo que; do
  echo "$n. $que"
  numero=""
  if [ -n "$titulo_aviso" ]; then
    aviso "$n" "$titulo_aviso"
  fi
  cambio "$n" "$rama" "$titulo"
done 3< "$carpeta/listas"

echo
echo "Listo. Copia estas direcciones en la conversación con Claude:"
printf '%s' "$direcciones"
"""

if __name__ == "__main__":
    salida = RAIZ / "publicar-en-apache-hop.sh"
    salida.write_text(guion(), encoding="utf-8")
    salida.chmod(0o755)
    print("%s: %d entregas" % (salida.name, len(ENTREGAS)))
