import { describe, it } from "node:test";
import assert from "node:assert/strict";
import * as fs from "node:fs";
import * as path from "node:path";
import {
  buildSeed,
  computeDueDate,
  isValidCalendarDate,
  PlannerTemplate,
  validateTemplate,
} from "../src/seed";
import { loadPlannerTemplate } from "../src/moves";

interface DueDateVector {
  moveDate: string;
  offsetDays: number;
  expected: string;
}

function loadDueDateVectors(): DueDateVector[] {
  const candidates = [
    path.resolve(__dirname, "./vectors.json"),
    path.resolve(__dirname, "../../test/vectors.json"),
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) {
      const parsed = JSON.parse(fs.readFileSync(p, "utf8")) as { dueDates: DueDateVector[] };
      return parsed.dueDates;
    }
  }
  throw new Error("test/vectors.json not found");
}

describe("Planner template validation and seeding (seed.ts)", () => {
  const template = loadPlannerTemplate();
  const dueDateVectors = loadDueDateVectors();

  it("F-SEED-01: template validates (unique keys, valid phaseIds, valid priorities, integer or null offsets)", () => {
    assert.doesNotThrow(() => validateTemplate(template));
    assert.equal(template.phases.length, 11);
    assert.equal(template.tasks.length, 80);
    assert.equal(template.defaultCategories.length, 6);
    assert.equal(template.defaultSpaces.length, 6);

    // Rejects duplicate task keys
    const dupTemplate: PlannerTemplate = {
      ...template,
      tasks: [template.tasks[0], { ...template.tasks[0] }],
    };
    assert.throws(() => validateTemplate(dupTemplate), /Duplicate task key/);

    // Rejects unknown phaseId
    const badPhaseTemplate: PlannerTemplate = {
      ...template,
      tasks: [{ ...template.tasks[0], key: "bad-phase-task", phaseId: "nonexistent" }],
    };
    assert.throws(() => validateTemplate(badPhaseTemplate), /unknown phaseId/);

    // Rejects invalid priority
    const badPriorityTemplate: PlannerTemplate = {
      ...template,
      tasks: [{ ...template.tasks[0], key: "bad-prio-task", priority: "URGENT" }],
    };
    assert.throws(() => validateTemplate(badPriorityTemplate), /invalid priority/);

    // Rejects fractional dueOffsetDays
    const badOffsetTemplate: PlannerTemplate = {
      ...template,
      tasks: [{ ...template.tasks[0], key: "bad-offset-task", dueOffsetDays: 1.5 }],
    };
    assert.throws(() => validateTemplate(badOffsetTemplate), /non-integer dueOffsetDays/);
  });

  it("F-SEED-02: seeding twice yields identical ids and counts; date vectors match exactly; origin omitted", () => {
    for (const vec of dueDateVectors) {
      assert.equal(
        computeDueDate(vec.moveDate, vec.offsetDays),
        vec.expected,
        `computeDueDate(${vec.moveDate}, ${vec.offsetDays})`,
      );
    }

    assert.equal(isValidCalendarDate("2028-02-29"), true);
    assert.equal(isValidCalendarDate("2027-02-29"), false);
    assert.equal(isValidCalendarDate("2027-04-31"), false);
    assert.equal(isValidCalendarDate("2027-13-01"), false);

    const sentinelTs = { _sentinel: "SERVER_TS" };
    const first = buildSeed(template, {
      createdBy: "uid-creator",
      timestamp: sentinelTs,
      moveDate: "2027-03-15",
    });
    const second = buildSeed(template, {
      createdBy: "uid-creator",
      timestamp: sentinelTs,
      moveDate: "2027-03-15",
    });

    assert.equal(first.tasks.length, 80);
    assert.equal(first.categories.length, 6);
    assert.equal(first.spaces.length, 6);
    assert.deepEqual(first, second);

    for (const task of first.tasks) {
      assert.match(task.id, /^tpl-[a-z0-9-]+$/);
      assert.equal("origin" in (task.data as unknown as Record<string, unknown>), false);
      if (task.data.dueOffsetDays === null) {
        assert.equal(task.data.dueSource, "NONE");
        assert.equal(task.data.dueDate, null);
      } else {
        assert.equal(task.data.dueSource, "TEMPLATE");
        assert.equal(task.data.dueDate, computeDueDate("2027-03-15", task.data.dueOffsetDays));
      }
    }

    for (const cat of first.categories) {
      assert.match(cat.id, /^cat-[a-z0-9_]+$/);
      assert.equal("order" in (cat.data as unknown as Record<string, unknown>), false);
    }

    const seenIcons = new Set<string>();
    for (const spc of first.spaces) {
      assert.match(spc.id, /^spc-[a-z0-9_]+$/);
      assert.equal("systemKey" in (spc.data as unknown as Record<string, unknown>), false);
      assert.equal(typeof spc.data.icon, "string");
      assert.equal(seenIcons.has(spc.data.icon), false);
      seenIcons.add(spc.data.icon);
    }
    assert.equal(seenIcons.size, 6);
  });
});
