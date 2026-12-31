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

package org.apache.hop.lint;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.hop.core.ICheckResult;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.logging.LogChannel;
import org.apache.hop.core.variables.IVariables;
import org.apache.hop.core.variables.Variables;
import org.apache.hop.metadata.serializer.memory.MemoryMetadataProvider;
import org.apache.hop.pipeline.CheckTransformsExtension;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.pipeline.transforms.dummy.DummyMeta;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.Test;

/** hop mcp serve verifies pipelines as well, without a Hop GUI to show the findings in. */
class PipelineVerifyLintExtensionHeadlessTest {

  @Test
  void noDisplayIsOpened() throws Exception {
    // The first thread that can't open a display leaves SWT locked, and the next one waits forever
    for (int i = 0; i < 2; i++) {
      Thread thread = new Thread(PipelineVerifyLintExtensionHeadlessTest::verify);
      thread.setDaemon(true);
      thread.start();
      thread.join(TimeUnit.SECONDS.toMillis(30));
      assertFalse(thread.isAlive());
      assertNull(Display.findDisplay(thread));
    }
  }

  private static void verify() {
    PipelineMeta meta = new PipelineMeta();
    meta.setFilename("orders.hpl");
    TransformMeta orders = new TransformMeta("Dummy", "orders", new DummyMeta());
    meta.addTransform(orders);
    List<ICheckResult> remarks = new ArrayList<>();
    IVariables variables = new Variables();
    try {
      new PipelineVerifyLintExtension()
          .callExtensionPoint(
              LogChannel.GENERAL,
              variables,
              new CheckTransformsExtension(
                  remarks,
                  variables,
                  meta,
                  new TransformMeta[] {orders},
                  new MemoryMetadataProvider()));
    } catch (HopException e) {
      throw new IllegalStateException(e);
    }
  }
}
