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

import org.apache.hop.core.extension.ExtensionPoint;
import org.apache.hop.core.extension.IExtensionPoint;
import org.apache.hop.core.logging.ILogChannel;
import org.apache.hop.core.variables.IVariables;

/** Has the window with the proposals of AI agents follow the project that is opened. */
@ExtensionPoint(
    id = "McpReviewProjectExtension",
    extensionPointId = "HopGuiProjectAfterEnabled",
    description = "Show the proposals of AI agents for the project that was opened")
public class McpReviewProjectExtension implements IExtensionPoint<Object> {
  @Override
  public void callExtensionPoint(ILogChannel log, IVariables variables, Object project) {
    McpReviewDialog.projectChanged();
  }
}
