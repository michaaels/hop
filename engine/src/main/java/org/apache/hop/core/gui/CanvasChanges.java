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

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.apache.hop.core.encryption.Encr;
import org.apache.hop.core.exception.HopException;
import org.apache.hop.core.svg.SvgFile;
import org.apache.hop.pipeline.PipelineHopMeta;
import org.apache.hop.pipeline.PipelineMeta;
import org.apache.hop.pipeline.transform.TransformErrorMeta;
import org.apache.hop.pipeline.transform.TransformMeta;
import org.apache.hop.workflow.WorkflowHopMeta;
import org.apache.hop.workflow.WorkflowMeta;
import org.apache.hop.workflow.action.ActionMeta;

/**
 * What changed in a pipeline or workflow between two moments: which of its transforms or actions,
 * and which of its hops. A painter marks them on the canvas.
 *
 * <p>Where something is on the canvas doesn't count, nor a password. What only got another name is
 * changed, not added.
 */
public final class CanvasChanges {
  /** Nothing changed. */
  public static final CanvasChanges NONE = new CanvasChanges(Map.of());

  /** What happened to a transform, an action or a hop. */
  public enum Change {
    ADDED("ui/images/change-added.svg"),
    CHANGED("ui/images/change-changed.svg"),
    DELETED(null);

    private final String image;

    Change(String image) {
      this.image = image;
    }

    /** What marks it on the canvas. Something that is deleted can't be marked. */
    public SvgFile getImage() {
      return new SvgFile(image, CanvasChanges.class.getClassLoader());
    }
  }

  /** A hop, by the names of what it connects. */
  private record Hop(String from, String to) {}

  /** The settings of every transform or action, by its name, and of every hop, at one moment. */
  public static final class Parts {
    private final Map<String, String> nodes = new LinkedHashMap<>();
    private final Map<Hop, String> hops = new LinkedHashMap<>();

    private String of(Object part) {
      return part instanceof Hop ? hops.get(part) : nodes.get(part);
    }
  }

  /** The place on the canvas, which TransformMeta and ActionMeta write and no plugin does. */
  private static final Pattern PLACE = Pattern.compile("<([xy]loc)>[^<]*</\\1>");

  /** The name of a transform or action itself: the first one in its XML. */
  private static final Pattern NAME = Pattern.compile("<name>[^<]*</name>");

  /** What a transform or action was that had another name: not the same, and not new either. */
  private static final String RENAMED = "";

  /** The settings of something before it changed and now, null when it isn't there. */
  private record Settings(String before, String now) {
    Change change() {
      if (now == null) {
        return Change.DELETED;
      }
      return before == null ? Change.ADDED : Change.CHANGED;
    }
  }

  /** What changed, by the name of a transform or action, or by Hop. */
  private final Map<Object, Settings> changes;

  private CanvasChanges(Map<Object, Settings> changes) {
    this.changes = changes;
  }

  /** What a pipeline is like now, to compare with later. */
  public static Parts partsOf(PipelineMeta pipelineMeta) {
    Parts parts = new Parts();
    for (TransformMeta transform : pipelineMeta.getTransforms()) {
      parts.nodes.put(transform.getName(), settings(transform));
    }
    for (PipelineHopMeta hop : pipelineMeta.getPipelineHops()) {
      parts.hops.put(
          new Hop(hop.getFromTransform().getName(), hop.getToTransform().getName()),
          String.valueOf(hop.isEnabled()));
    }
    return parts;
  }

  /** What a workflow is like now, to compare with later. */
  public static Parts partsOf(WorkflowMeta workflowMeta) {
    Parts parts = new Parts();
    for (ActionMeta action : workflowMeta.getActions()) {
      parts.nodes.put(action.getName(), settings(action.getXml()));
    }
    for (WorkflowHopMeta hop : workflowMeta.getWorkflowHops()) {
      parts.hops.put(
          new Hop(hop.getFromAction().getName(), hop.getToAction().getName()),
          hop.isEnabled() + " " + hop.isEvaluation() + " " + hop.isUnconditional());
    }
    return parts;
  }

  private static String settings(TransformMeta transform) {
    try {
      TransformErrorMeta errorHandling = transform.getTransformErrorMeta();
      return settings(transform.getXml())
          + (errorHandling == null ? "" : errorHandling.isEnabled() + errorHandling.getXml());
    } catch (HopException e) {
      // Without its settings only its name counts
      return "";
    }
  }

  private static String settings(String xml) {
    String settings = PLACE.matcher(NAME.matcher(xml).replaceFirst("")).replaceAll("");
    // AES2 never writes a password twice the same, so an encoded password doesn't count
    for (String prefix : Encr.getEncoder().getPrefixes()) {
      settings = settings.replaceAll(Pattern.quote(prefix) + "[0-9A-Za-z+/=]+", "");
    }
    return settings;
  }

  /** What changed from the one to the other. */
  public static CanvasChanges between(Parts before, Parts after) {
    CanvasChanges changes = new CanvasChanges(new HashMap<>());
    Map<String, String> oldNames = oldNames(before.nodes, after.nodes);
    after.nodes.forEach(
        (name, settings) ->
            changes.put(
                name, oldNames.containsKey(name) ? RENAMED : before.nodes.get(name), settings));
    after.hops.forEach(
        (hop, settings) -> {
          Hop old =
              new Hop(
                  oldNames.getOrDefault(hop.from(), hop.from()),
                  oldNames.getOrDefault(hop.to(), hop.to()));
          changes.put(hop, before.hops.get(old), settings);
        });
    before.nodes.forEach((name, settings) -> changes.putGone(name, settings, after.nodes));
    before.hops.forEach((hop, settings) -> changes.putGone(hop, settings, after.hops));
    return changes.changes.isEmpty() ? NONE : changes;
  }

  private void put(Object part, String before, String now) {
    boolean wasNeverThere = now == null && RENAMED.equals(before);
    if (wasNeverThere || Objects.equals(before, now)) {
      changes.remove(part);
    } else {
      changes.put(part, new Settings(before, now));
    }
  }

  /** What is gone can come back. */
  private void putGone(Object part, String before, Map<?, String> after) {
    if (!after.containsKey(part)) {
      put(part, before, null);
    }
  }

  /** What each transform or action that only got another name was called before. */
  private static Map<String, String> oldNames(
      Map<String, String> before, Map<String, String> after) {
    Map<String, String> gone = new LinkedHashMap<>(before);
    gone.keySet().removeAll(after.keySet());
    Map<String, String> oldNames = new HashMap<>();
    after.forEach(
        (name, settings) -> {
          if (!before.containsKey(name)) {
            Optional<String> oldName =
                gone.keySet().stream().filter(old -> gone.get(old).equals(settings)).findFirst();
            oldName.ifPresent(
                old -> {
                  oldNames.put(name, old);
                  gone.remove(old);
                });
          }
        });
    return oldNames;
  }

  /** These changes, and the ones that came after them. What is as it was at first didn't change. */
  public CanvasChanges and(CanvasChanges later) {
    CanvasChanges all = new CanvasChanges(new HashMap<>(changes));
    later.changes.forEach(
        (part, settings) -> {
          Settings first = changes.get(part);
          all.put(part, first == null ? settings.before() : first.before(), settings.now());
        });
    return all.changes.isEmpty() ? NONE : all;
  }

  /** These changes, without what is as it was before them by now, such as after an undo. */
  public CanvasChanges stillIn(Parts now) {
    CanvasChanges left = new CanvasChanges(new HashMap<>());
    changes.forEach((part, settings) -> left.put(part, settings.before(), now.of(part)));
    return left.changes.isEmpty() ? NONE : left;
  }

  /** What happened to a transform or action, or null when nothing did. */
  public Change of(String name) {
    return change(name);
  }

  /** What happened to the hop between two transforms or actions, or null when nothing did. */
  public Change of(String from, String to) {
    return change(new Hop(from, to));
  }

  /** What is gone isn't on the canvas. */
  private Change change(Object part) {
    Settings settings = changes.get(part);
    return settings == null || settings.now() == null ? null : settings.change();
  }

  /**
   * Everything that changed, what was deleted included: transforms or actions by their name, and
   * then hops by the names of what they connect, with an arrow in between.
   */
  public Map<String, Change> all() {
    Map<String, Change> nodes = new TreeMap<>();
    Map<String, Change> hops = new TreeMap<>();
    changes.forEach(
        (part, settings) -> {
          if (part instanceof Hop hop) {
            hops.put(hop.from() + " \u2192 " + hop.to(), settings.change());
          } else {
            nodes.put((String) part, settings.change());
          }
        });
    Map<String, Change> all = new LinkedHashMap<>(nodes);
    all.putAll(hops);
    return all;
  }
}
