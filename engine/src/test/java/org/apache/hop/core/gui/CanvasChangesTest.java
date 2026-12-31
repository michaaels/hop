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

package org.apache.hop.core.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.hop.core.gui.CanvasChanges.Change;
import org.apache.hop.core.gui.CanvasChanges.Parts;
import org.apache.hop.junit.rules.RestoreHopEngineEnvironmentExtension;
import org.apache.hop.pipeline.PipelineHopMeta;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.transform.TransformErrorMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.pipeline.transforms.dummy.DummyMeta;
import org.apache.hop.pipeline.transforms.injector.InjectorMeta;
import org.apache.hop.workflow.WorkflowHopMeta;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.action.ActionMeta;
import org.apache.hop.workflow.actions.dummy.ActionDummy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

class CanvasChangesTest {
  @RegisterExtension
  static RestoreHopEngineEnvironmentExtension env = new RestoreHopEngineEnvironmentExtension();

  private final PipelineMeta pipeline = pipeline();
  private final Parts before = CanvasChanges.partsOf(pipeline);

  /** Read to Write. */
  private static PipelineMeta pipeline() {
    PipelineMeta pipeline = new PipelineMeta();
    TransformMeta read = new TransformMeta("Read", new InjectorMeta());
    TransformMeta write = new TransformMeta("Write", new DummyMeta());
    pipeline.addTransform(read);
    pipeline.addTransform(write);
    pipeline.addPipelineHop(new PipelineHopMeta(read, write));
    return pipeline;
  }

  private CanvasChanges changes() {
    return CanvasChanges.between(before, CanvasChanges.partsOf(pipeline));
  }

  @Test
  void nothingChangedWhenItWasOnlyMoved() {
    pipeline.findTransform("Read").setLocation(300, 200);
    pipeline.findTransform("Write").setSelected(true);

    assertSame(CanvasChanges.NONE, changes());
  }

  @Test
  void whatIsNewIsAdded() {
    TransformMeta count = new TransformMeta("Count", new DummyMeta());
    pipeline.addTransform(count);
    pipeline.addPipelineHop(new PipelineHopMeta(pipeline.findTransform("Write"), count));

    CanvasChanges changes = changes();

    assertEquals(Change.ADDED, changes.of("Count"));
    assertEquals(Change.ADDED, changes.of("Write", "Count"));
    assertNull(changes.of("Read"));
    assertNull(changes.of("Write"));
    assertNull(changes.of("Read", "Write"));
  }

  @Test
  void whatHasOtherSettingsIsChanged() {
    pipeline.findTransform("Read").setDescription("The orders of today");
    pipeline.getPipelineHop(0).setEnabled(false);

    CanvasChanges changes = changes();

    assertEquals(Change.CHANGED, changes.of("Read"));
    assertEquals(Change.CHANGED, changes.of("Read", "Write"));
    assertNull(changes.of("Write"));
  }

  @Test
  void theErrorHandlingOfATransformIsOneOfItsSettings() {
    TransformMeta read = pipeline.findTransform("Read");
    read.setTransformErrorMeta(new TransformErrorMeta(read, pipeline.findTransform("Write")));

    assertEquals(Change.CHANGED, changes().of("Read"));
  }

  @Test
  void anotherNameIsAChange() {
    pipeline.findTransform("Write").setName("Done");

    CanvasChanges changes = changes();

    assertEquals(Change.CHANGED, changes.of("Done"));
    assertNull(changes.of("Read", "Done"), "its hop is the one it had");
    assertNull(changes.of("Write"));
  }

  @Test
  void whatWasDeletedIsNotOnTheCanvas() {
    pipeline.removePipelineHop(0);
    pipeline.removeTransform(1);

    CanvasChanges changes = changes();

    assertNull(changes.of("Read"));
    assertNull(changes.of("Write"));
    assertNull(changes.of("Read", "Write"));
  }

  @Test
  void allThatChangedHasWhatWasDeletedToo() {
    TransformMeta read = pipeline.findTransform("Read");
    TransformMeta count = new TransformMeta("Count", new DummyMeta());
    read.setDescription("The orders of today");
    pipeline.removePipelineHop(0);
    pipeline.addTransform(count);
    pipeline.addPipelineHop(new PipelineHopMeta(read, count));

    Map<String, Change> all = new LinkedHashMap<>();
    all.put("Count", Change.ADDED);
    all.put("Read", Change.CHANGED);
    all.put("Read \u2192 Count", Change.ADDED);
    all.put("Read \u2192 Write", Change.DELETED);
    assertEquals(List.copyOf(all.entrySet()), List.copyOf(changes().all().entrySet()));
    assertEquals(Map.of(), CanvasChanges.NONE.all());
  }

  @Test
  void theActionsAndHopsOfAWorkflowCountToo() {
    WorkflowMeta workflow = new WorkflowMeta();
    ActionMeta load = new ActionMeta(new ActionDummy("Load"));
    ActionMeta mail = new ActionMeta(new ActionDummy("Mail"));
    workflow.addAction(load);
    workflow.addAction(mail);
    WorkflowHopMeta hop = new WorkflowHopMeta(load, mail);
    workflow.addWorkflowHop(hop);
    Parts start = CanvasChanges.partsOf(workflow);

    mail.setLocation(500, 100);
    mail.setLaunchingInParallel(true);
    hop.setEvaluation(false);
    workflow.addAction(new ActionMeta(new ActionDummy("Archive")));
    CanvasChanges changes = CanvasChanges.between(start, CanvasChanges.partsOf(workflow));

    assertNull(changes.of("Load"));
    assertEquals(Change.CHANGED, changes.of("Mail"));
    assertEquals(Change.CHANGED, changes.of("Load", "Mail"));
    assertEquals(Change.ADDED, changes.of("Archive"));
  }

  @Test
  void laterChangesAreAddedToEarlierOnes() {
    pipeline.addTransform(new TransformMeta("Count", new DummyMeta()));
    CanvasChanges first = changes();
    Parts between = CanvasChanges.partsOf(pipeline);
    pipeline.findTransform("Count").setDescription("How many orders");
    pipeline.findTransform("Read").setDescription("The orders of today");

    CanvasChanges both = first.and(CanvasChanges.between(between, CanvasChanges.partsOf(pipeline)));

    assertEquals(Change.ADDED, both.of("Count"), "it is still new");
    assertEquals(Change.CHANGED, both.of("Read"));
    assertEquals(Change.ADDED, first.and(CanvasChanges.NONE).of("Count"));
  }

  /** As an AI agent does when it is asked to undo what it did. */
  @Test
  void whatIsPutBackAsItWasDidNotChange() {
    TransformMeta read = pipeline.findTransform("Read");
    TransformMeta write = pipeline.findTransform("Write");
    TransformMeta count = new TransformMeta("Count", new DummyMeta());
    read.setDescription("The orders of today");
    write.setName("Done");
    pipeline.removePipelineHop(0);
    pipeline.addTransform(count);
    pipeline.addPipelineHop(new PipelineHopMeta(read, count));
    CanvasChanges changes = changes();
    Parts between = CanvasChanges.partsOf(pipeline);
    assertEquals(Change.CHANGED, changes.of("Read"));
    assertEquals(Change.CHANGED, changes.of("Done"));

    read.setDescription(null);
    write.setName("Write");
    pipeline.removePipelineHop(0);
    pipeline.removeTransform(2);
    pipeline.addPipelineHop(new PipelineHopMeta(read, write));

    assertSame(
        CanvasChanges.NONE,
        changes.and(CanvasChanges.between(between, CanvasChanges.partsOf(pipeline))));
  }

  @Test
  void anUndoTakesTheMarkOfWhatItPutsBack() {
    TransformMeta read = pipeline.findTransform("Read");
    read.setDescription("The orders of today");
    pipeline.addTransform(new TransformMeta("Count", new DummyMeta()));
    CanvasChanges changes = changes();

    read.setDescription(null);
    CanvasChanges left = changes.stillIn(CanvasChanges.partsOf(pipeline));

    assertNull(left.of("Read"));
    assertEquals(Change.ADDED, left.of("Count"));
    assertSame(CanvasChanges.NONE, changes.stillIn(before));
  }

  /** What the person changes in between isn't what something else changed. */
  @Test
  void onlyWhatComesFromOutsideIsCompared() {
    pipeline.findTransform("Read").setDescription("The orders of today");
    CanvasChanges first = changes();

    pipeline.findTransform("Write").setDescription("By hand");
    Parts between = CanvasChanges.partsOf(pipeline);
    pipeline.findTransform("Read").setDescription(null);

    assertSame(
        CanvasChanges.NONE,
        first.and(CanvasChanges.between(between, CanvasChanges.partsOf(pipeline))));
  }
}
