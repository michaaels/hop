#!/usr/bin/env python3
"""Escribe publicar-en-apache-hop.sh con los textos de textos/.

El guion responde a las revisiones y publica lo que ya se puede publicar, con una sola pregunta. Lo
que ya está puesto, o depende de algo que Apache Hop aún no ha fusionado, no aparece.
"""

from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
FIN = "FIN_DEL_TEXTO"

# Los pull requests con una respuesta pendiente en textos/<número>.comment.md
RESPUESTAS = ["10349", "10350", "10352", "10354", "10276", "10322", "10327", "10334"]

# Los pull requests con un comentario al que hay que quitarle la nota de quién lo escribió
CON_NOTA = []

# Los pull requests que la llevan en la descripción
CON_NOTA_PR = []

# entrega, rama, en qué se apoya (pull request, rama o nada), título del aviso si le falta, título
# del pull request y qué es. Sin rama es solo un aviso
ENTREGAS = [
    ("1j", "gui-save-asks-first", "",
     "[Bug]: Hop GUI: saving a tab silently undoes what something else wrote to its file",
     "Hop GUI asks before a save undoes what something else wrote, fixes #ISSUE",
     "Que Hop pregunte antes de pisar un archivo que cambió otro"),
    ("1k", "list-newest-executions", "",
     "[Bug]: Listing the newest executions of a Caching File location reads all of them, twice",
     "A Caching File location only reads the newest executions it lists, fixes #ISSUE",
     "Que listar la auditoría no se vuelva lento al crecer"),
    ("1l", "remote-list-one-request", "",
     "[Feature Request]: List the executions of a Remote location with one request",
     "A Remote location lists its executions with one request, fixes #ISSUE",
     "Listar la auditoría de un servidor con una sola petición"),
    ("1m", "execution-never-gone", "",
     "[Bug]: An execution is gone for a moment each time a Caching File location saves it",
     "An execution is there while a Caching File location saves it, fixes #ISSUE",
     "Que una ejecución no desaparezca mientras se guarda"),
    ("19", "gui-mark-changes", "gui-save-asks-first",
     "[Feature Request]: Hop GUI: mark what something else changed in the file of a tab",
     "Hop GUI marks what something else changed in the file of a tab, fixes #ISSUE",
     "Live Sync: ver en el lienzo lo que cambia el agente"),
    ("5", "", "",
     "[Feature Request]: Hop GUI: a person and an agent in the same project",
     "",
     "Propuesta de Live Sync, sin código"),
    ("2", "mcp-start-execution", "", "",
     "hop mcp serve: a run scope, to start and stop pipelines and workflows, part of #10277",
     "Ejecutar y parar flujos en local"),
    ("3", "mcp-run-remote", "mcp-start-execution", "",
     "hop mcp serve: the run scope on a Hop server, part of #10277",
     "Ejecutar y parar flujos en un Hop Server"),
    ("4", "mcp-run-checks", "mcp-start-execution", "",
     "hop mcp serve: verify_file and test_connection in the run scope, part of #10277",
     "Probar conexiones y verificar archivos"),
    ("8", "mcp-configure-pipeline", "",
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
    ("14", "mcp-execution-rows", "mcp-start-execution",
     "[Feature Request]: hop mcp serve: sample rows of an execution",
     "hop mcp serve: get_execution_rows gives sample rows of an execution, fixes #ISSUE",
     "Ver filas de muestra de una ejecución"),
    ("15", "mcp-xml-named-secrets", "10276",
     "[Bug]: hop mcp serve shows a secret of a pipeline when its name is next to it",
     "hop mcp serve: hide a secret that has its name next to it in a pipeline or workflow, fixes #ISSUE",
     "Tapar la clave de un parámetro o una variable"),
    ("16", "mcp-arrange", "",
     "[Feature Request]: hop mcp serve: arrange a pipeline or workflow",
     "hop mcp serve: arrange_transforms and arrange_actions lay out a proposal, fixes #ISSUE",
     "Ordenar el dibujo de un flujo"),
    ("17", "mcp-database-tables", "mcp-run-checks",
     "[Feature Request]: hop mcp serve: look up the tables and columns of a database",
     "hop mcp serve: list_tables and get_table look up what a database has, fixes #ISSUE",
     "Ver las tablas y columnas de una base de datos"),
    ("18", "mcp-find-in-files", "",
     "[Feature Request]: hop mcp serve: find where a project uses a text",
     "hop mcp serve: search_files and get_file serve the text of a project, fixes #ISSUE",
     "Buscar un texto en los flujos y scripts"),
    ("20", "mcp-review-in-gui", "gui-mark-changes",
     "[Feature Request]: Hop GUI: apply or reject the proposals of an agent",
     "Hop GUI shows the proposals of an agent, to apply or reject them, fixes #ISSUE",
     "Live Sync: aplicar o rechazar en Hop lo que propone el agente"),
]

# De qué parte de Hop es cada aviso, cuando no es del MCP
COMPONENTES = {
    "1j": "Component: Hop Gui",
    "1k": "Component: Hop Server",
    "1l": "Component: Hop Server",
    "1m": "Component: Hop Server",
    "5": "Component: AI, Component: Hop Gui",
    "19": "Component: Hop Gui",
    "20": "Component: AI, Component: Hop Gui",
}

AVISO = """### What would you like to happen?

%s

### Issue Priority

Priority: 3

### Issue Component

%s"""


FALLO = """### Apache Hop version?

SNAPSHOT-20261230

### Java version?

OpenJDK 21

### Operating system

Linux

### What happened?

%s

### Issue Priority

Priority: 3

### Issue Component

%s"""


def texto(nombre):
    return (RAIZ / "textos" / (nombre + ".md")).read_text(encoding="utf-8").strip()


def archivos():
    for n in RESPUESTAS:
        yield "respuesta" + n, texto(n + ".comment")
    for n, rama, _, aviso, _, _ in ENTREGAS:
        if aviso:
            plantilla = FALLO if aviso.startswith("[Bug]") else AVISO
            yield "issue" + n, plantilla % (texto(n + ".issue"), COMPONENTES.get(n, "Component: AI"))
        if rama:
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
    return (PLANTILLA.replace("@TEXTOS@", textos).replace("@ENTREGAS@\n", filas)
            .replace("@RESPUESTAS@", " ".join(RESPUESTAS)).replace("@CON_NOTA@", " ".join(CON_NOTA))
            .replace("@CON_NOTA_PR@", " ".join(CON_NOTA_PR)))


PLANTILLA = r"""#!/usr/bin/env bash
# Responde a las revisiones de apache/hop y publica allí lo que ya está listo de lo preparado en
# michaaels/hop. Mira qué toca, lo enseña y hace una sola pregunta. Usa tu propia sesión de GitHub (el
# programa gh): ni guarda ni muestra tu contraseña. Se puede repetir sin duplicar nada.
set -euo pipefail

REPO=apache/hop
export CUENTA=michaaels

if ! command -v gh >/dev/null; then
  if [ -n "${TERMUX_VERSION:-}" ]; then
    echo "Falta GitHub CLI. Instálalo con:  pkg install gh git"
  else
    echo "Falta GitHub CLI. Instálalo con:  sudo dnf install gh"
  fi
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
al_salir() {
  local estado=$?
  rm -rf "$carpeta"
  if [ "$estado" != 0 ]; then
    echo >&2
    echo "Se ha cortado a medias. Repite la misma orden: sigue por donde iba y no duplica nada." >&2
  fi
}
trap al_salir EXIT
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

# El número de un aviso por su título, o nada si no existe
numero_del_aviso() {
  export TITULO_ISSUE=$1
  pide "repos/$REPO/issues?creator=$CUENTA&state=all&per_page=100" \
    '[.[] | select(.title == env.TITULO_ISSUE and (has("pull_request") | not)) | .number][0] // empty'
}

# El aviso de una entrega: lo crea si no existe y deja su número en 'numero'
aviso() {
  numero=$(numero_del_aviso "$2")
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

# Una respuesta falta si el pull request sigue abierto y no la tiene, aunque la pegaras a mano
: > "$carpeta/respuestas"
for n in @RESPUESTAS@; do
  abierto=$(pide "repos/$REPO/pulls/$n" 'select(.state == "open") | .number')
  [ -n "$abierto" ] || continue
  EMPIEZA=$(head -c 60 "$carpeta/respuesta$n.md")
  export EMPIEZA
  puesta=$(pide "repos/$REPO/issues/$n/comments?per_page=100" \
    '[.[] | select(.user.login == env.CUENTA and (.body | startswith(env.EMPIEZA)))] | length')
  [ "$puesta" != 0 ] || echo "$n" >> "$carpeta/respuestas"
done

# Tus comentarios que acaban con la nota "Generated by Claude Code": su número y el texto sin ella
export NOTA='\s*---\s*_Generated by \[Claude Code\]\(https://claude\.ai/code\)_\s*$'
: > "$carpeta/con_nota"
for n in @CON_NOTA@; do
  suyos=$(pide "repos/$REPO/issues/$n/comments?per_page=100" \
    '.[] | select(.user.login == env.CUENTA and (.body | test(env.NOTA))) | .id')
  for id in $suyos; do
    sin_nota=$(pide "repos/$REPO/issues/comments/$id" '.body | sub(env.NOTA; "")')
    printf '%s' "$sin_nota" > "$carpeta/nota$id.md"
    echo "$n|$id" >> "$carpeta/con_nota"
  done
done

# Las descripciones de tus pull requests que llevan la misma nota: su número y el texto sin ella
export NOTA_PR='\s*🤖 Generated with \[Claude Code\]\(https://claude\.com/claude-code\)\s*(https://claude\.ai/code/\S+)?\s*$'
: > "$carpeta/descripciones"
for n in @CON_NOTA_PR@; do
  sin_nota=$(pide "repos/$REPO/pulls/$n" \
    'select(.user.login == env.CUENTA and (.body | test(env.NOTA_PR))) | .body | sub(env.NOTA_PR; "")')
  if [ -n "$sin_nota" ]; then
    printf '%s' "$sin_nota" > "$carpeta/descripcion$n.md"
    echo "$n" >> "$carpeta/descripciones"
  fi
done

# Está lista si no se apoya en nada, o si se fusionó aquello en lo que se apoya y la rama ya lo lleva
: > "$carpeta/listas"
while IFS='|' read -r -u 3 n rama base titulo_aviso titulo que; do
  if [ -n "$rama" ]; then
    publicado=$(pull_request "$rama")
  else
    publicado=$(numero_del_aviso "$titulo_aviso")
  fi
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

hay=""
for lista in listas respuestas con_nota; do
  [ ! -s "$carpeta/$lista" ] || hay=s
done
if [ -z "$hay" ] && [ ! -s "$carpeta/descripciones" ]; then
  echo "Ahora mismo no hay nada que publicar."
  exit 0
fi

if [ -n "$hay" ]; then
  echo "Esto se publica en https://github.com/$REPO con tu cuenta ($quien), a la vista de todos:"
  echo
  while IFS='|' read -r -u 3 n _; do
    echo "  Quitar «Generated by Claude Code» de tu comentario en el pull request $n"
  done 3< "$carpeta/con_nota"
  while read -r -u 3 n; do
    echo "  Respuesta a la revisión del pull request $n"
  done 3< "$carpeta/respuestas"
  while IFS='|' read -r -u 3 n _ _ _ que; do
    echo "  $n. $que"
  done 3< "$carpeta/listas"
  echo
  pregunta="¿Lo publico todo? (s/n) "
  if [ -s "$carpeta/listas" ]; then
    echo "Hop pide esta declaración para aceptar tu código:"
    echo "  \"I hereby declare this contribution to be licensed under the Apache License 2.0\""
    echo "  (Declaro que esta contribución se cede con la licencia Apache 2.0)"
    echo
    pregunta="¿Haces esa declaración y lo publico todo? (s/n) "
  fi
  read -r -p "$pregunta" respuesta || respuesta=n
  case "$respuesta" in
    [sS]*) ;;
    *)
      echo "No se ha publicado nada."
      exit 0
      ;;
  esac
  sed -i 's/^- \[ \] I hereby declare/- [x] I hereby declare/' "$carpeta"/pr*.md
fi

quitar=n
if [ -s "$carpeta/descripciones" ]; then
  echo
  echo "Las descripciones de estos pull requests también dicen «Generated with Claude Code»:"
  echo "  $(tr '\n' ' ' < "$carpeta/descripciones")"
  read -r -p "¿Lo quito también de ahí? (s/n) " quitar || quitar=n
fi

echo
while IFS='|' read -r -u 3 n id; do
  echo "Sin la nota en el pull request $n"
  puesta=$(gh api -X PATCH "repos/$REPO/issues/comments/$id" -F body=@"$carpeta/nota$id.md" --jq .html_url)
  apunta "$puesta"
done 3< "$carpeta/con_nota"
while read -r -u 3 n; do
  echo "Respuesta en el pull request $n"
  puesta=$(gh api -X POST "repos/$REPO/issues/$n/comments" -F body=@"$carpeta/respuesta$n.md" --jq .html_url)
  apunta "$puesta"
done 3< "$carpeta/respuestas"
while IFS='|' read -r -u 3 n rama titulo_aviso titulo que; do
  echo "$n. $que"
  numero=""
  if [ -n "$titulo_aviso" ]; then
    aviso "$n" "$titulo_aviso"
  fi
  [ -z "$rama" ] || cambio "$n" "$rama" "$titulo"
done 3< "$carpeta/listas"

if [[ $quitar == [sS]* ]]; then
  while read -r -u 3 n; do
    gh api -X PATCH "repos/$REPO/pulls/$n" -F body=@"$carpeta/descripcion$n.md" --jq .number > /dev/null
    echo "Sin la nota en la descripción del pull request $n"
  done 3< "$carpeta/descripciones"
fi

if [ -z "$direcciones" ]; then
  echo "Listo."
  exit 0
fi
echo
echo "Listo. Copia estas direcciones en la conversación con Claude:"
printf '%s' "$direcciones"
"""

if __name__ == "__main__":
    salida = RAIZ / "publicar-en-apache-hop.sh"
    salida.write_text(guion(), encoding="utf-8")
    salida.chmod(0o755)
    print("%s: %d respuestas y %d entregas" % (salida.name, len(RESPUESTAS), len(ENTREGAS)))
