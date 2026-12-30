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
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.hop.core.HopClientEnvironment;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.mcp.config.McpConfiguration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class McpNamedValuesTest {
  private static McpRedactor redactor;

  @BeforeAll
  static void beforeAll() throws HopException {
    HopClientEnvironment.init();
    redactor = new McpRedactor(McpConfiguration.DEFAULT_REDACT_PATTERNS);
  }

  /** The element, the name in it and the value, as Hop saves them. */
  @ParameterizedTest
  @CsvSource(
      textBlock =
          """
          # Of a pipeline or workflow, and of the actions and transforms that start one
          parameter, name, DB_PASSWORD, default_value
          parameter, name, DB_PASSWORD, value
          variablemapping, variable, DB_PASSWORD, input
          # Set variables, HTTP, Kafka, dbt and Add constants
          field, variable_name, API_TOKEN, variable_value
          header, header_name, Authorization, header_value
          option, property, ssl.keystore.password, value
          config_option, parameter, aws.secretKey, value
          env_var, name, DBT_PASSWORD, value
          field, name, password, nullif
          field, name, password, ifnull
          # A Repeat action has only one
          action, variable_name, SESSION_TOKEN, variable_value
          # An attribute of a plugin
          attribute, key, client_secret, value
          """)
  void aValueNextToTheNameOfASecretIsRedacted(
      String element, String nameTag, String name, String valueTag) {
    String names = "  <%1$s>%2$s</%1$s>\n".formatted(nameTag, name);
    String values = "  <%1$s>s3cr3t</%1$s>\n".formatted(valueTag);
    for (String siblings :
        new String[] {names + "  <type>String</type>\n" + values, values + names}) {
      String xml = "<%1$s>\n%2$s</%1$s>\n".formatted(element, siblings);
      assertEquals(xml.replace("s3cr3t", McpRedactor.REDACTED), redactor.redactXml(xml));

      // The one who reads it sees which variable has it
      String variable = xml.replace("s3cr3t", "${VAULT_PASSWORD}");
      assertEquals(variable, redactor.redactXml(variable));
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "<parameter><name>DB_HOST</name><default_value>db</default_value></parameter>",
        "<parameter><name>DB_PASSWORD</name><default_value/><description>Ask</description></parameter>",
        // The secret is the one before
        "<field><name>password</name></field><field><name>port</name><nullif>5432</nullif></field>",
        // The key of a table
        "<field><name>key</name><nullif>10</nullif></field>",
        // The name of the transform or action itself, and another setting that isn't called alike
        "<transform><name>Count tokens</name><default_value>5</default_value></transform>",
        "<action><table_name>user_tokens</table_name><max_value>9</max_value></action>",
        // What a denormaliser looks for
        "<field><key_value>db.password</key_value><target_name>password</target_name></field>",
        // As it is written
        "<argument><value>--title=&quot;a &amp; b&quot; &lt;c&gt;</value><hidden>N</hidden></argument>",
        // In a message
        "1 < 2 in </value> of <a"
      })
  void anyOtherValueStaysAsItIsWritten(String xml) {
    assertEquals(xml, redactor.redactXml(xml));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          --user=me --password=s3cr3t                       | --user=me --password=[redacted]
          Bearer s3cr3t-token                               | Bearer [redacted]
          jdbc:mysql://me:s3cr3t@db/sales?a=1&amp;b=2       | jdbc:mysql://[redacted]@db/sales?a=1&amp;b=2
          AccountName=hop;AccountKey=s3cr3t==;Suffix=net    | AccountName=hop;AccountKey=[redacted];Suffix=net
          Login user=&quot;me&quot; password=&quot;s3;cr3t&quot;; | Login user=&quot;me&quot; password=[redacted];
          """)
  void theCredentialsInAnotherValueAreRedacted(String value, String expected) {
    String xml = "<option><property>login</property><value>%s</value></option>";
    assertEquals(xml.formatted(expected), redactor.redactXml(xml.formatted(value)));
  }

  @Test
  void anArgumentThatAShellActionHidesIsRedacted() {
    String xml = "<argument><value>s3cr3t</value><hidden>Y</hidden></argument>";
    assertEquals(xml.replace("s3cr3t", McpRedactor.REDACTED), redactor.redactXml(xml));
  }

  @Test
  void aSecretOfSeveralLinesKeepsThem() {
    String xml =
        """
        <parameter>
          <name>SSH_PRIVATE_KEY</name>
          <default_value>-----BEGIN KEY-----
        s3cr3t
        -----END KEY-----</default_value>
        </parameter>
        """;
    assertEquals(
        """
        <parameter>
          <name>SSH_PRIVATE_KEY</name>
          <default_value>[redacted]
        [redacted]
        [redacted]</default_value>
        </parameter>
        """,
        redactor.redactXml(xml));
  }

  @Test
  void aNameThatIsNotInTheDiffIsFoundInTheFile() {
    String constant =
        """
        <field>
          <name>password</name>
          <type>String</type>
          <format/>
          <currency/>
          <decimal/>
          <nullif>%s</nullif>
          <length>-1</length>
        </field>
        """;

    String served = servedDiff(constant.formatted("old-s3cr3t"), constant.formatted("new-s3cr3t"));

    assertFalse(served.contains("<name>"), served);
    assertFalse(served.contains("s3cr3t"), served);
    assertTrue(served.contains("\n-  <nullif>[redacted]</nullif>\n"), served);
    assertTrue(served.contains("\n+  <nullif>[redacted, changed]</nullif>\n"), served);
    assertTrue(served.endsWith("\n   <length>-1</length>\n </field>\n"), served);
  }

  @Test
  void anotherNameDoesntShowTheSecret() {
    String parameter =
        """
        <parameter>
          <name>%s</name>
          <default_value>s3cr3t</default_value>
        </parameter>
        """;

    String password = parameter.formatted("DB_PASSWORD");
    String host = parameter.formatted("DB_HOST");

    for (String served : new String[] {servedDiff(password, host), servedDiff(host, password)}) {
      assertTrue(served.contains("\n   <default_value>[redacted]</default_value>\n"), served);
    }
  }

  @Test
  void aDiffOfAnotherToolThatDoesntFitTheFileIsRedactedToo() {
    String diff =
        """
        --- a/load.hpl
        +++ b/load.hpl
        @@ -90,4 +90,4 @@
         <parameter>
           <name>DB_PASSWORD</name>
        -  <default_value>old-s3cr3t</default_value>
        +  <default_value>new-s3cr3t</default_value>
         </parameter>
        """;
    String expected =
        diff.replace("old-s3cr3t", "[redacted]").replace("new-s3cr3t", "[redacted, changed]");

    assertEquals(expected, redactor.redactDiff(diff, ""));
    assertEquals(expected, redactor.redactDiff(diff, "<a>\n</b>\n</c>\n<d>\n".repeat(50)));
  }

  private static String servedDiff(String before, String after) {
    return redactor.redactDiff(McpProposeTools.diff("load.hpl", false, before, after), after);
  }
}
