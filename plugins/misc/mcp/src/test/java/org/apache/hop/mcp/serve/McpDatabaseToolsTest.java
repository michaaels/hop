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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.hop.core.database.DatabaseMeta;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.mcp.McpTestEnvironment;
import org.apache.hop.mcp.config.McpConfiguration;
import org.apache.hop.metadata.api.IHopMetadataProvider;
import org.apache.hop.metadata.serializer.json.JsonMetadataProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class McpDatabaseToolsTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String SECRET = "s3cret-value";

  @TempDir Path tempDir;

  private IVariables variables;
  private IHopMetadataProvider metadataProvider;
  private McpDatabaseTools tools;

  /** An H2 database in memory is there as long as somebody is connected to it. */
  private Connection h2;

  @BeforeAll
  static void beforeAll() throws HopException {
    McpTestEnvironment.init();
  }

  @BeforeEach
  void setUp() throws Exception {
    variables = new Variables();
    variables.setVariable("DB_PASSWORD", SECRET);
    metadataProvider =
        new JsonMetadataProvider(
            Encr.getEncoder(), tempDir.resolve("metadata").toString(), variables);
    McpRedactor redactor = new McpRedactor(McpConfiguration.DEFAULT_REDACT_PATTERNS);
    tools =
        new McpDatabaseTools(
            variables,
            redactor,
            LogChannel.GENERAL,
            new McpConnections(variables, metadataProvider, redactor, McpConnections.WAIT));

    String memory = "mem:" + UUID.randomUUID();
    connection("sales", "H2", memory);
    h2 = DriverManager.getConnection("jdbc:h2:" + memory, "etl", SECRET);
    run(
        h2,
        "CREATE TABLE orders ("
            + "id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,"
            + " customer VARCHAR(50) NOT NULL,"
            + " amount DECIMAL(10, 2) DEFAULT 0 NOT NULL,"
            + " shipped TIMESTAMP(3) DEFAULT NULL)",
        "COMMENT ON TABLE orders IS 'What customers ordered, see http://etl:"
            + SECRET
            + "@wiki/orders'",
        "COMMENT ON COLUMN orders.shipped IS 'Empty until it left the warehouse'",
        "CREATE VIEW large_orders AS SELECT * FROM orders WHERE amount > 1000",
        "CREATE SEQUENCE numbers",
        "CREATE INDEX by_customer ON orders(customer)",
        "CREATE SCHEMA staging",
        "CREATE TABLE staging.orders (id INTEGER)",
        "CREATE TABLE staging.\"Load log\" (id INTEGER, at DATE, PRIMARY KEY (at, id))");
  }

  @AfterEach
  void tearDown() throws SQLException {
    h2.close();
  }

  private void connection(String name, String type, String database) throws HopException {
    metadataProvider
        .getSerializer(DatabaseMeta.class)
        .save(
            new DatabaseMeta(name, type, "Native", null, database, null, "etl", "${DB_PASSWORD}"));
  }

  private static void run(Connection connection, String... statements) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      for (String sql : statements) {
        statement.execute(sql);
      }
    }
  }

  private JsonNode list(Map<String, Object> arguments) throws HopException {
    return JSON.valueToTree(tools.listTables(arguments, null));
  }

  private JsonNode table(Map<String, Object> arguments) throws HopException {
    return JSON.valueToTree(tools.getTable(arguments, "alice"));
  }

  private static List<String> names(JsonNode result) {
    List<String> names = new ArrayList<>();
    result
        .path("tables")
        .forEach(
            table -> names.add(table.path("schema").asText() + "." + table.path("name").asText()));
    return names;
  }

  private static JsonNode json(String text) throws Exception {
    return JSON.readTree(text);
  }

  private static String refused(Class<? extends Exception> type, Executable call) {
    return assertThrows(type, call).getMessage().trim();
  }

  @Test
  void theTablesAndViewsAreListed() throws Exception {
    JsonNode result = list(Map.of("connection", "sales"));

    // Without the index, the sequence and what H2 has on itself
    assertEquals(
        List.of("PUBLIC.LARGE_ORDERS", "PUBLIC.ORDERS", "STAGING.Load log", "STAGING.ORDERS"),
        names(result));
    assertEquals(4, result.path("found").asInt());
    assertFalse(result.has("more"), result.toString());
    assertEquals("VIEW", result.at("/tables/0/type").asText());
    assertEquals(
        "What customers ordered, see http://****@wiki/orders",
        result.at("/tables/1/comment").asText().replaceAll("\\*+", "****"));
  }

  @Test
  void theListCanBeNarrowed() throws Exception {
    assertEquals(
        List.of("STAGING.Load log", "STAGING.ORDERS"),
        names(list(Map.of("connection", "sales", "schema", "staging"))));
    assertEquals(
        List.of("PUBLIC.LARGE_ORDERS"),
        names(list(Map.of("connection", "sales", "search", "large_"))));
    assertEquals(
        List.of(),
        names(list(Map.of("connection", "sales", "schema", "public", "search", "load"))));
    JsonNode first = list(Map.of("connection", "sales", "limit", 1));
    assertEquals(List.of("PUBLIC.LARGE_ORDERS"), names(first));
    assertEquals(4, first.path("found").asInt());
    assertTrue(first.path("more").asBoolean());
    // What the database has on itself, for who asks for it
    assertEquals(
        List.of("INFORMATION_SCHEMA.INDEX_COLUMNS"),
        names(
            list(
                Map.of(
                    "connection", "sales",
                    "schema", "information_schema",
                    "search", "index_col"))));
  }

  @Test
  void aTableTellsItsColumns() throws Exception {
    JsonNode result = table(Map.of("connection", "sales", "schema", "public", "table", "orders"));

    assertEquals(
        json(
            """
            {"connection": "sales", "schema": "PUBLIC", "name": "ORDERS", "primaryKey": ["ID"],
             "columns": [
               {"name": "ID", "type": "BIGINT", "hopType": "Integer", "nullable": false, "autoIncrement": true},
               {"name": "CUSTOMER", "type": "CHARACTER VARYING(50)", "hopType": "String", "nullable": false},
               {"name": "AMOUNT", "type": "DECIMAL(10, 2)", "hopType": "Number", "nullable": false, "hasDefault": true},
               {"name": "SHIPPED", "type": "TIMESTAMP(3)", "hopType": "Timestamp", "nullable": true,
                "comment": "Empty until it left the warehouse"}]}
            """),
        result);
  }

  @Test
  void aTableIsFoundByItsNameAlone() throws Exception {
    JsonNode log = table(Map.of("connection", "sales", "table", "Load log"));
    assertEquals("STAGING", log.path("schema").asText());
    assertEquals("Load log", log.path("name").asText());
    assertEquals(json("[\"AT\", \"ID\"]"), log.path("primaryKey"));

    assertEquals(
        "Several tables have this name, so give the 'schema' too: PUBLIC.ORDERS, STAGING.ORDERS",
        refused(
            IllegalArgumentException.class,
            () -> table(Map.of("connection", "sales", "table", "orders"))));
  }

  /** What a transform uses when it has a table without a schema. */
  @Test
  void theConnectionCanPreferASchema() throws Exception {
    DatabaseMeta sales = metadataProvider.getSerializer(DatabaseMeta.class).load("sales");
    sales.setPreferredSchemaName("${SCHEMA}");
    metadataProvider.getSerializer(DatabaseMeta.class).save(sales);
    variables.setVariable("SCHEMA", "STAGING");

    assertEquals(
        json(
            "[{\"name\": \"ID\", \"type\": \"INTEGER\", \"hopType\": \"Integer\", \"nullable\": true}]"),
        table(Map.of("connection", "sales", "table", "orders")).path("columns"));
  }

  /** An underscore stands for any character in what JDBC is asked. */
  @Test
  void onlyTheTableWithExactlyThisNameIsMeant() throws Exception {
    run(h2, "CREATE TABLE a_b (one INTEGER)", "CREATE TABLE axb (two INTEGER)");
    assertEquals(
        List.of("ONE"),
        table(Map.of("connection", "sales", "table", "a_b"))
            .path("columns")
            .findValuesAsText("name"));

    run(h2, "CREATE TABLE \"a_b\" (three INTEGER)");
    for (Map.Entry<String, String> column : Map.of("a_b", "THREE", "A_B", "ONE").entrySet()) {
      assertEquals(
          List.of(column.getValue()),
          table(Map.of("connection", "sales", "table", column.getKey()))
              .path("columns")
              .findValuesAsText("name"));
    }
  }

  @Test
  void whatIsAskedForIsNeverRun() throws Exception {
    String table = "orders\"; DROP TABLE staging.orders; --";
    assertEquals(
        "The database has no table or view '"
            + table
            + "' in schema 'public': list_tables finds the names",
        refused(
            IllegalArgumentException.class,
            () -> table(Map.of("connection", "sales", "schema", "public", "table", table))));
    assertEquals(4, list(Map.of("connection", "sales")).path("found").asInt());
  }

  @Test
  void aDatabaseWithoutSchemasWorksToo() throws Exception {
    Path file = tempDir.resolve("orders.db");
    connection("files", "SQLITE", file.toString());
    try (Connection sqlite = DriverManager.getConnection("jdbc:sqlite:" + file)) {
      run(sqlite, "CREATE TABLE Orders (id INTEGER PRIMARY KEY, customer VARCHAR(50) NOT NULL)");
    }

    assertEquals(List.of(".Orders"), names(list(Map.of("connection", "files"))));
    JsonNode orders = table(Map.of("connection", "files", "table", "ORDERS"));
    assertEquals("Orders", orders.path("name").asText());
    assertEquals(json("[\"id\"]"), orders.path("primaryKey"));
    assertEquals("VARCHAR(50)", orders.at("/columns/1/type").asText());
    assertFalse(orders.at("/columns/1/nullable").asBoolean(true));
  }

  @Test
  void aConnectionThatDoesntWorkTellsWhyWithoutItsPassword() throws Exception {
    connection("lost", "SQLITE", tempDir.resolve("none/${DB_PASSWORD}.db").toString());
    String message = refused(HopException.class, () -> list(Map.of("connection", "lost")));
    assertTrue(message.startsWith("Unable to read the catalog of database 'lost' ("), message);
    assertTrue(message.contains("SQLITE_CANTOPEN"), message);
    assertFalse(message.contains(SECRET), message);

    assertEquals(
        "The project has no rdbms 'warehouse', only: lost, sales",
        refused(IllegalArgumentException.class, () -> list(Map.of("connection", "warehouse"))));
  }
}
