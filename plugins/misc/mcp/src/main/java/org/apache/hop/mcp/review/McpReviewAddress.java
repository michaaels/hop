/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.hop.mcp.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import org.apache.hop.core.Const;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.json.HopJson;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.vfs.HopVfs;

/**
 * Where a Hop GUI that shows proposals listens on this computer, in a file that only its owner can
 * read. {@code hop mcp serve} looks for it in the configuration folder that both use.
 *
 * <p>Another user of the computer can connect to the port, or listen on it once Hop GUI is gone. So
 * each side starts with a secret of its own from the file, and doesn't go on without the one of the
 * other.
 *
 * @param port the port, on the loopback address
 * @param serveToken what {@code hop mcp serve} says first
 * @param guiToken what Hop GUI answers
 * @param projectHome the home of the project that is open there
 */
record McpReviewAddress(int port, String serveToken, String guiToken, String projectHome) {
  private static final String SUFFIX = ".json";
  private static final int TOKEN_BYTES = 32;

  static McpReviewAddress of(int port, String projectHome) {
    return new McpReviewAddress(port, newToken(), newToken(), projectHome);
  }

  private static String newToken() {
    byte[] token = new byte[TOKEN_BYTES];
    new SecureRandom().nextBytes(token);
    return HexFormat.of().formatHex(token);
  }

  /** Whether the other side said the token it had to, without telling how much of it was right. */
  static boolean isRight(String expected, String token) {
    return token != null
        && MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
  }

  /** The home of a project the way both sides write it. */
  static String home(String projectHome, IVariables variables) throws HopException {
    return HopVfs.getFileObject(projectHome, variables).getName().getURI();
  }

  /** The folder both sides use. */
  static Path folder() {
    return Path.of(Const.HOP_CONFIG_FOLDER).toAbsolutePath().resolve("mcp-review");
  }

  /** Write it to a file of its own, which has to be deleted when nothing listens anymore. */
  Path publish(Path folder) throws IOException {
    Files.createDirectories(folder, onlyForMe("rwx------"));
    Path file = folder.resolve(ProcessHandle.current().pid() + "-" + port + SUFFIX);
    Files.deleteIfExists(file);
    Files.createFile(file, onlyForMe("rw-------"));
    Files.write(file, json().writeValueAsBytes(this), StandardOpenOption.WRITE);
    return file;
  }

  /** On Windows the folders of a user already are for that user alone. */
  private static FileAttribute<?>[] onlyForMe(String permissions) {
    if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
      return new FileAttribute<?>[0];
    }
    return new FileAttribute<?>[] {
      PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(permissions))
    };
  }

  /** Where proposals for a project are shown, the one that was opened last first. */
  static List<Published> find(Path folder, String projectHome) {
    List<Published> found = new ArrayList<>();
    if (!Files.isDirectory(folder)) {
      return found;
    }
    try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*" + SUFFIX)) {
      for (Path file : files) {
        Published published = read(file);
        if (published != null && projectHome.equals(published.address().projectHome())) {
          found.add(published);
        }
      }
    } catch (IOException e) {
      // Another user's, or gone by now
      return found;
    }
    found.sort(Comparator.comparingLong(Published::since).reversed());
    return found;
  }

  private static Published read(Path file) {
    try {
      return new Published(
          json().readValue(Files.readAllBytes(file), McpReviewAddress.class),
          file,
          Files.getLastModifiedTime(file).toMillis());
    } catch (IOException e) {
      // It is being written or deleted
      return null;
    }
  }

  private static ObjectMapper json() {
    return HopJson.newMapper();
  }

  /** An address and the file it is in. */
  record Published(McpReviewAddress address, Path file, long since) {}
}
