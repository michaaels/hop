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

package org.apache.hop.pipeline.engines.local;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.hop.core.HopEnvironment;
import org.apache.hop.core.row.IRowMeta;
import org.apache.hop.core.row.RowBuffer;
import org.apache.hop.core.row.RowMeta;
import org.apache.hop.core.row.value.ValueMetaInteger;
import org.apache.hop.execution.ExecutionDataBuilder;
import org.apache.hop.execution.ExecutionInfoLocation;
import org.apache.hop.execution.caching.CachingFileExecutionInfoLocation;
import org.apache.hop.execution.profiling.ExecutionDataProfile;
import org.apache.hop.execution.sampler.plugins.first.FirstRowsExecutionDataSampler;
import org.apache.hop.junit.rules.RestoreHopEngineEnvironmentExtension;
import org.apache.hop.metadata.serializer.memory.MemoryMetadataProvider;
import org.apache.hop.pipeline.PipelineHopMeta;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.RowProducer;
import org.apache.hop.pipeline.config.PipelineRunConfiguration;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.pipeline.transforms.dummy.DummyMeta;
import org.apache.hop.pipeline.transforms.injector.InjectorMeta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/** The rows that an execution data profile keeps of a pipeline. */
@ExtendWith(RestoreHopEngineEnvironmentExtension.class)
@Timeout(60)
class LocalPipelineEngineSampleRowsTest {

  @BeforeAll
  static void beforeAll() throws Exception {
    HopEnvironment.init();
  }

  @Test
  void theRowsOfEachCopyAreKept(@TempDir Path folder) throws Exception {
    TransformMeta rows = new TransformMeta("Injector", "rows", new InjectorMeta());
    TransformMeta copies = new TransformMeta("Dummy", "copies", new DummyMeta());
    copies.setCopies(2);
    PipelineMeta pipelineMeta = new PipelineMeta();
    pipelineMeta.setName("samples");
    pipelineMeta.addTransform(rows);
    pipelineMeta.addTransform(copies);
    pipelineMeta.addPipelineHop(new PipelineHopMeta(rows, copies));

    CachingFileExecutionInfoLocation location = new CachingFileExecutionInfoLocation();
    location.setRootFolder(folder.toString());
    MemoryMetadataProvider metadataProvider = new MemoryMetadataProvider();
    metadataProvider
        .getSerializer(ExecutionInfoLocation.class)
        .save(new ExecutionInfoLocation("audit", null, "100", "100", null, null, location));
    metadataProvider
        .getSerializer(ExecutionDataProfile.class)
        .save(
            new ExecutionDataProfile(
                "first-rows", null, List.of(new FirstRowsExecutionDataSampler("10"))));
    LocalPipelineEngine pipeline = new LocalPipelineEngine(pipelineMeta);
    pipeline.setMetadataProvider(metadataProvider);
    pipeline.setPipelineRunConfiguration(
        new PipelineRunConfiguration(
            "local",
            null,
            "audit",
            List.of(),
            new LocalPipelineRunConfiguration(),
            "first-rows",
            false));

    pipeline.prepareExecution();
    RowProducer producer = pipeline.addRowProducer("rows", 0);
    pipeline.startThreads();
    IRowMeta rowMeta = new RowMeta();
    rowMeta.addValueMeta(new ValueMetaInteger("id"));
    for (long id = 0; id < 5; id++) {
      producer.putRow(rowMeta, new Object[] {id});
    }
    producer.finished();
    pipeline.waitUntilFinished();

    location.initialize(pipeline, metadataProvider);
    Map<String, Integer> kept = new TreeMap<>();
    for (Map.Entry<String, RowBuffer> sample :
        location
            .getExecutionData(pipeline.getLogChannelId(), ExecutionDataBuilder.ALL_TRANSFORMS)
            .getDataSets()
            .entrySet()) {
      kept.put(sample.getKey(), sample.getValue().size());
    }
    location.close();
    assertEquals(
        Map.of("FirstOutput/rows.0", 5, "FirstOutput/copies.0", 3, "FirstOutput/copies.1", 2),
        kept);
  }
}
