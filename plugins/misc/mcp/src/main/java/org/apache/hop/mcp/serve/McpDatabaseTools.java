/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.hop.mcp.serve;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.hop.core.database.Database;
import org.apache.hop.core.database.DatabaseMeta;
import org.apache.hop.core.database.DatabaseObjectName;
import org.apache.hop.core.database.types.DatabaseColumn;
import org.apache.hop.core.database.types.DatabaseTypeMapper;
import org.apache.hop.core.exception.HopDatabaseException;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.logging.LoggingObjectType;
import org.apache.hop.core.logging.SimpleLoggingObject;
import org.apache.hop.core.row.IValueMeta;
import org.apache.hop.core.variables.IVariables;

/**
 * The tools of the {@code run} scope that look at what a database of the project has: list_tables
 * finds its tables and views, and get_table gives the columns of one.
 *
 * <p>They read the catalog of the database through JDBC, and no table: they run no SQL of their
 * own, and what they are asked for is only compared with the names the database has.
 */
final class McpDatabaseTools {
  static final String LIST_TABLES = "list_tables";
  static final String GET_TABLE = "get_table";

  static final int DEFAULT_LIMIT = 200;
  static final int MAX_TABLES = 1_000;
  static final int MAX_COLUMNS = 1_000;

  /** What databases list next to their tables and views, and their own tables. */
  private static final Pattern NOT_A_TABLE =
      Pattern.compile(".*(SYSTEM|INDEX|SEQUENCE).*|TYPE", Pattern.CASE_INSENSITIVE);

  /** Where databases keep what is about themselves. Not all of them list that as system tables. */
  private static final Pattern OWN_SCHEMA =
      Pattern.compile("INFORMATION_SCHEMA|SYS|PG_.*", Pattern.CASE_INSENSITIVE);

  /** How the catalog tells that a column has no default, next to not telling anything. */
  private static final Pattern NO_DEFAULT =
      Pattern.compile("NULL(::.*)?", Pattern.CASE_INSENSITIVE);

  private static final String CONNECTION = "connection";
  private static final String SCHEMA = "schema";
  private static final String TABLE = "table";
  private static final String SEARCH = "search";
  private static final String LIMIT = "limit";
  private static final String NAME = "name";
  private static final String TYPE = "type";
  private static final String COMMENT = "comment";
  private static final String MORE = "more";

  private final IVariables variables;
  private final McpRedactor redactor;
  private final ILogChannel log;
  private final McpConnections connections;

  /**
   * @param variables the variables of the active project
   * @param redactor what keeps secrets out
   * @param log where it is logged who looks at which database
   * @param connections the connections of the active project
   */
  McpDatabaseTools(
      IVariables variables, McpRedactor redactor, ILogChannel log, McpConnections connections) {
    this.variables = variables;
    this.redactor = redactor;
    this.log = log;
    this.connections = connections;
  }

  /**
   * The tools.
   *
   * @param owner who calls, for the log, or null for the one client over STDIO
   */
  List<SyncToolSpecification> specifications(McpJsonMapper jsonMapper, String owner) {
    return List.of(
        McpTools.projectSpecification(
            jsonMapper,
            LIST_TABLES,
            "List the tables and views of a database connection of the active Hop project, with"
                + " their schema and what kind they are. Reads the catalog of the database, not"
                + " its data. Leaves out the tables the database keeps for itself. 'found' is how"
                + " many there are: with more than the limit, give a schema or a search.",
            """
            {"type": "object",
             "properties": {
               "connection": {"type": "string", "description": "The name of the database connection (metadata type rdbms)"},
               "schema": {"type": "string", "description": "Only this schema, or database for one without schemas, such as MySQL"},
               "search": {"type": "string", "description": "Only names that contain this text, ignoring case"},
               "limit": {"type": "integer", "minimum": 1, "maximum": 1000, "description": "The most to return, 200 by default"}},
             "required": ["connection"]}
            """,
            McpTools.REACHES_OUT,
            null,
            redactor,
            arguments -> listTables(arguments, owner)),
        McpTools.projectSpecification(
            jsonMapper,
            GET_TABLE,
            "Describe a table or view of a database connection of the active Hop project, such as"
                + " before you read or write it with a transform: its primary key and its columns,"
                + " each with its type in the database, the hopType Hop gives such a column, and"
                + " whether it is nullable. A row needs a value for a column that isn't nullable,"
                + " unless it says hasDefault or autoIncrement. Reads the catalog of the database,"
                + " not the rows of the table.",
            """
            {"type": "object",
             "properties": {
               "connection": {"type": "string", "description": "The name of the database connection (metadata type rdbms)"},
               "schema": {"type": "string", "description": "The schema of the table, or its database for one without schemas, such as MySQL. Needed when several have a table of this name"},
               "table": {"type": "string", "description": "The name of the table or view, as list_tables gives it"}},
             "required": ["connection", "table"]}
            """,
            McpTools.REACHES_OUT,
            null,
            redactor,
            arguments -> getTable(arguments, owner)));
  }

  Map<String, Object> listTables(Map<String, Object> arguments, String owner) throws HopException {
    String connection = McpTools.text(arguments, CONNECTION).trim();
    String schema = optional(arguments, SCHEMA);
    String search = optional(arguments, SEARCH);
    int limit = Math.clamp(McpTools.integer(arguments, LIMIT, DEFAULT_LIMIT), 1, MAX_TABLES);

    List<Map<String, Object>> tables =
        ask(connection, owner, (database, secrets) -> tables(database, schema, search, secrets));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put(CONNECTION, connection);
    result.put("tables", tables.stream().limit(limit).toList());
    result.put("found", tables.size());
    if (tables.size() > limit) {
      result.put(MORE, true);
    }
    return result;
  }

  Map<String, Object> getTable(Map<String, Object> arguments, String owner) throws HopException {
    String connection = McpTools.text(arguments, CONNECTION).trim();
    String schema = optional(arguments, SCHEMA);
    String table = McpTools.text(arguments, TABLE).trim();

    Map<String, Object> result = new LinkedHashMap<>();
    result.put(CONNECTION, connection);
    result.putAll(
        ask(connection, owner, (database, secrets) -> describe(database, schema, table, secrets)));
    return result;
  }

  private static String optional(Map<String, Object> arguments, String name) {
    return StringUtils.trimToNull(Objects.toString(arguments.get(name), null));
  }

  /** What was asked for isn't the name of one table. */
  private static final class NoOneTableException extends IllegalArgumentException {
    NoOneTableException(String message) {
      super(message);
    }
  }

  /** What a tool wants to know from a database it is connected to. */
  private interface Question<T> {
    T ask(Database database, Set<String> secrets) throws Exception;
  }

  private <T> T ask(String connection, String owner, Question<T> question) throws HopException {
    DatabaseMeta meta = connections.load(DatabaseMeta.class, McpConnections.DATABASE, connection);
    Set<String> secrets = connections.secrets(meta.getPassword());
    log.logBasic(
        "Reading the catalog of database '"
            + connection
            + "'"
            + (owner == null ? "" : " for " + owner));
    SimpleLoggingObject parent =
        new SimpleLoggingObject("MCP database tools", LoggingObjectType.GENERAL, null);
    try {
      return connections.call(
          () -> {
            try (Database database = new Database(parent, variables, meta)) {
              database.connect();
              return question.ask(database, secrets);
            }
          });
    } catch (TimeoutException e) {
      throw new HopException(
          "Database '"
              + connection
              + "' didn't answer within "
              + connections.waitSeconds()
              + " seconds");
    } catch (ExecutionException e) {
      if (e.getCause() instanceof NoOneTableException refusal) {
        throw refusal;
      }
      log.logError("Unable to read the catalog of database '" + connection + "'", e.getCause());
      throw new HopException(
          "Unable to read the catalog of database '"
              + connection
              + "' ("
              + McpConnections.category(e.getCause())
              + "): "
              + connections.served(McpConnections.reason(e.getCause()), secrets));
    }
  }

  private List<Map<String, Object>> tables(
      Database database, String schema, String search, Set<String> secrets) throws Exception {
    DatabaseMetaData catalog = database.getDatabaseMetaData();
    // As in Hop GUI, on a database such as Oracle that has a schema for each of its users
    String wanted =
        schema == null && database.getDatabaseMeta().useSchemaNameForTableList()
            ? database.resolve(database.getDatabaseMeta().getUsername())
            : schema;
    Map<DatabaseObjectName, Map<String, Object>> found = new LinkedHashMap<>();
    for (String pattern : spellings(wanted)) {
      try (ResultSet rows = catalog.getTables(null, pattern, null, null)) {
        while (rows.next()) {
          DatabaseObjectName name = name(rows);
          String type = text(rows, "TABLE_TYPE");
          if (isIn(name, wanted)
              && StringUtils.containsIgnoreCase(name.name(), StringUtils.defaultString(search))
              && !isOfTheDatabase(database, name, type, wanted)) {
            Map<String, Object> table = new LinkedHashMap<>();
            table.put(SCHEMA, StringUtils.defaultString(name.schemaOrCatalog()));
            table.put(NAME, name.name());
            putText(table, TYPE, type, secrets);
            putText(table, COMMENT, text(rows, "REMARKS"), secrets);
            found.put(name, table);
          }
        }
      }
      if (!found.isEmpty()) {
        break;
      }
    }
    preferCurrentCatalog(database, found.keySet());
    List<Map<String, Object>> tables = new ArrayList<>(found.values());
    tables.sort(
        Comparator.comparing((Map<String, Object> table) -> (String) table.get(SCHEMA))
            .thenComparing(table -> (String) table.get(NAME)));
    return tables;
  }

  /** Whether something isn't a table or view, or one that the database keeps for itself. */
  private static boolean isOfTheDatabase(
      Database database, DatabaseObjectName name, String type, String wantedSchema) {
    return (type != null && NOT_A_TABLE.matcher(type).matches())
        || database.isSystemTable(name.name())
        || (wantedSchema == null
            && name.schemaOrCatalog() != null
            && OWN_SCHEMA.matcher(name.schemaOrCatalog()).matches());
  }

  private Map<String, Object> describe(
      Database database, String givenSchema, String table, Set<String> secrets) throws Exception {
    // Without a schema, a transform uses the one its connection prefers
    String schema =
        givenSchema == null
            ? StringUtils.trimToNull(
                database.resolve(database.getDatabaseMeta().getPreferredSchemaName()))
            : givenSchema;
    Map<DatabaseObjectName, List<Map<String, Object>>> found =
        columns(database, schema, table, secrets);
    preferCurrentCatalog(database, found.keySet());
    prefer(found.keySet(), name -> table.equals(name.name()));
    prefer(found.keySet(), name -> Objects.equals(schema, name.schemaOrCatalog()));
    if (found.isEmpty()) {
      throw new NoOneTableException(
          "The database has no table or view '"
              + table
              + "'"
              + (schema == null ? "" : " in schema '" + schema + "'")
              + ": "
              + LIST_TABLES
              + " finds the names");
    }
    if (found.size() > 1) {
      throw new NoOneTableException(
          "Several tables have this name, so give the '"
              + SCHEMA
              + "' too: "
              + String.join(
                  ", ",
                  found.keySet().stream()
                      .map(name -> name.schemaOrCatalog() + "." + name.name())
                      .sorted()
                      .toList()));
    }
    Map.Entry<DatabaseObjectName, List<Map<String, Object>>> only =
        found.entrySet().iterator().next();
    DatabaseObjectName name = only.getKey();
    List<Map<String, Object>> columns = only.getValue();

    Map<String, Object> result = new LinkedHashMap<>();
    result.put(SCHEMA, StringUtils.defaultString(name.schemaOrCatalog()));
    result.put(NAME, name.name());
    // Some drivers refuse a catalog next to a schema
    result.put(
        "primaryKey",
        List.of(
            database.getPrimaryKeyColumnNames(
                StringUtils.isEmpty(name.schema()) ? name.catalog() : null,
                name.schema(),
                name.name())));
    result.put("columns", columns.stream().limit(MAX_COLUMNS).toList());
    if (columns.size() > MAX_COLUMNS) {
      result.put(MORE, true);
    }
    return result;
  }

  /**
   * A driver can list what is in the other databases of the server too. A name without its database
   * is one in the database that the connection goes to, when that has it.
   */
  private static void preferCurrentCatalog(Database database, Set<DatabaseObjectName> names) {
    try {
      String current = database.getConnection().getCatalog();
      prefer(names, name -> current != null && current.equals(name.catalog()));
    } catch (SQLException e) {
      // A driver that can't tell: all of them are left
    }
  }

  /** Leave only the names that fit best, when there are any. */
  private static void prefer(Set<DatabaseObjectName> names, Predicate<DatabaseObjectName> best) {
    if (names.stream().anyMatch(best)) {
      names.removeIf(best.negate());
    }
  }

  /**
   * The columns of every table with this name.
   *
   * <p>JDBC takes patterns, in which an underscore stands for any character, and some drivers
   * ignore the one for the schema: what comes back is compared with what was asked for.
   */
  private Map<DatabaseObjectName, List<Map<String, Object>>> columns(
      Database database, String schema, String table, Set<String> secrets) throws Exception {
    DatabaseMetaData catalog = database.getDatabaseMetaData();
    Map<DatabaseObjectName, List<Map<String, Object>>> found = new LinkedHashMap<>();
    for (String schemaPattern : spellings(schema)) {
      for (String tablePattern : spellings(table)) {
        try (ResultSet rows = catalog.getColumns(null, schemaPattern, tablePattern, null)) {
          while (rows.next()) {
            DatabaseObjectName name = name(rows);
            if (table.equalsIgnoreCase(name.name()) && isIn(name, schema)) {
              found
                  .computeIfAbsent(name, key -> new ArrayList<>())
                  .add(column(database, rows, secrets));
            }
          }
        }
        if (!found.isEmpty()) {
          return found;
        }
      }
    }
    return found;
  }

  private Map<String, Object> column(Database database, ResultSet row, Set<String> secrets)
      throws SQLException, HopDatabaseException {
    DatabaseColumn definition = DatabaseColumn.ofColumnsRow(row);
    Map<String, Object> column = new LinkedHashMap<>();
    column.put(NAME, definition.getName());
    putText(column, TYPE, definition.getDefinition(), secrets);
    IValueMeta field =
        DatabaseTypeMapper.getValueMeta(
            database, database.getDatabaseMeta(), definition, false, false);
    if (field != null) {
      column.put("hopType", field.getTypeDesc());
    }
    int nullable = row.getInt("NULLABLE");
    if (nullable != DatabaseMetaData.columnNullableUnknown) {
      column.put("nullable", nullable == DatabaseMetaData.columnNullable);
    }
    String defaultValue = text(row, "COLUMN_DEF");
    if (defaultValue != null && !NO_DEFAULT.matcher(defaultValue.trim()).matches()) {
      column.put("hasDefault", true);
    }
    if (definition.isAutoIncrement()) {
      column.put("autoIncrement", true);
    }
    putText(column, COMMENT, definition.getComment(), secrets);
    return column;
  }

  private void putText(Map<String, Object> to, String key, String text, Set<String> secrets) {
    if (StringUtils.isNotBlank(text)) {
      to.put(key, connections.served(text, secrets));
    }
  }

  private static DatabaseObjectName name(ResultSet row) throws SQLException {
    return new DatabaseObjectName(
        text(row, "TABLE_CAT"), text(row, "TABLE_SCHEM"), row.getString("TABLE_NAME"));
  }

  /** What a driver has in a column of its catalog that not every driver gives. */
  private static String text(ResultSet row, String column) {
    try {
      return row.getString(column);
    } catch (SQLException e) {
      return null;
    }
  }

  private static boolean isIn(DatabaseObjectName name, String schema) {
    return schema == null || schema.equalsIgnoreCase(name.schemaOrCatalog());
  }

  /** A name as it is given, and as a database stores a name that was written without quotes. */
  private static Iterable<String> spellings(String name) {
    if (name == null) {
      return Collections.singletonList(null);
    }
    Set<String> spellings = new LinkedHashSet<>();
    spellings.add(name);
    spellings.add(name.toUpperCase(Locale.ROOT));
    spellings.add(name.toLowerCase(Locale.ROOT));
    return spellings;
  }
}
