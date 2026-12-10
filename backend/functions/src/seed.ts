import * as crypto from "node:crypto";

export const VALID_PRIORITIES = ["LOW", "MEDIUM", "HIGH", "CRITICAL"] as const;
export type TaskPriority = (typeof VALID_PRIORITIES)[number];

export const VALID_COLORS = [
  "BLUE",
  "RED",
  "GREEN",
  "PURPLE",
  "ORANGE",
  "TEAL",
  "PINK",
  "SLATE",
] as const;
export type PaletteColor = (typeof VALID_COLORS)[number];

export const VALID_SPACE_KINDS = ["ROOM", "STORAGE", "UTILITY", "OTHER"] as const;
export type SpaceKind = (typeof VALID_SPACE_KINDS)[number];

export const VALID_SPACE_ICONS = [
  "kitchen",
  "living_room",
  "bedroom",
  "bathroom",
  "garage",
  "basement",
  "dining_room",
  "office",
  "laundry",
  "closet",
  "attic",
  "patio",
  "nursery",
  "gym",
  "storage",
  "other_room",
] as const;
export type SpaceIcon = (typeof VALID_SPACE_ICONS)[number];

export const FIXED_PHASE_IDS = [
  "get_set_up",
  "plan_purge",
  "supplies",
  "logistics",
  "packing",
  "admin",
  "confirmations",
  "home_stretch",
  "day_before",
  "move_day",
  "post_move",
] as const;
export type PhaseId = (typeof FIXED_PHASE_IDS)[number];

export interface TemplatePhase {
  id: string;
  title: string;
  order: number;
  windowStartDays: number | null;
  windowEndDays: number | null;
}

export interface TemplateTaskInput {
  key: string;
  phaseId: string;
  title: string;
  description: string;
  priority: string;
  dueOffsetDays: number | null;
  subtasks: Array<string | { title: string }>;
  origin?: string;
}

export interface TemplateCategoryInput {
  id: string;
  systemKey: string;
  name: string;
  icon: string;
  plannedMinor: number;
  order?: number;
  color: string;
}

export interface TemplateSpaceInput {
  id: string;
  systemKey: string;
  name: string;
  kind: string;
  color: string;
  icon: string;
}

export interface PlannerTemplate {
  templateVersion: number;
  phases: TemplatePhase[];
  tasks: TemplateTaskInput[];
  defaultCategories: TemplateCategoryInput[];
  defaultSpaces: TemplateSpaceInput[];
}

export interface SeedSubtask {
  id: string;
  title: string;
  done: boolean;
}

export interface SeedTaskData<TTimestamp> {
  phaseId: PhaseId;
  title: string;
  description: string;
  status: "TODO";
  priority: TaskPriority;
  dueOffsetDays: number | null;
  dueDate: string | null;
  dueSource: "TEMPLATE" | "NONE";
  assignedPersonId: null;
  subtasks: SeedSubtask[];
  templateKey: string;
  doneAt: null;
  createdAt: TTimestamp;
  createdBy: string;
  updatedAt: TTimestamp;
  updatedBy: string;
}

export interface SeedCategoryData<TTimestamp> {
  name: string;
  plannedMinor: number;
  color: PaletteColor;
  icon: string;
  systemKey: string;
  createdAt: TTimestamp;
  createdBy: string;
  updatedAt: TTimestamp;
  updatedBy: string;
}

export interface SeedSpaceData<TTimestamp> {
  name: string;
  kind: SpaceKind;
  color: PaletteColor;
  icon: SpaceIcon;
  archivedAt: null;
  createdAt: TTimestamp;
  createdBy: string;
  updatedAt: TTimestamp;
  updatedBy: string;
}

export interface SeedDocument<TData> {
  id: string;
  data: TData;
}

export interface SeedBundle<TTimestamp> {
  templateVersion: number;
  tasks: Array<SeedDocument<SeedTaskData<TTimestamp>>>;
  categories: Array<SeedDocument<SeedCategoryData<TTimestamp>>>;
  spaces: Array<SeedDocument<SeedSpaceData<TTimestamp>>>;
}

const DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;

export function isValidCalendarDate(dateStr: unknown): dateStr is string {
  if (typeof dateStr !== "string") {
    return false;
  }
  const match = DATE_PATTERN.exec(dateStr);
  if (!match) {
    return false;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (year < 1970 || year > 9999 || month < 1 || month > 12 || day < 1 || day > 31) {
    return false;
  }
  const utc = new Date(Date.UTC(year, month - 1, day));
  return (
    utc.getUTCFullYear() === year &&
    utc.getUTCMonth() === month - 1 &&
    utc.getUTCDate() === day
  );
}

export function computeDueDate(moveDate: string, offsetDays: number): string {
  if (!isValidCalendarDate(moveDate)) {
    throw new Error("Invalid moveDate format; expected real YYYY-MM-DD.");
  }
  if (!Number.isInteger(offsetDays)) {
    throw new Error("offsetDays must be an integer.");
  }
  const [y, m, d] = moveDate.split("-").map(Number);
  const utc = new Date(Date.UTC(y, m - 1, d + offsetDays));
  const outY = String(utc.getUTCFullYear()).padStart(4, "0");
  const outM = String(utc.getUTCMonth() + 1).padStart(2, "0");
  const outD = String(utc.getUTCDate()).padStart(2, "0");
  return `${outY}-${outM}-${outD}`;
}

/**
 * Deterministic UUID-shaped identifier for seeded subtasks so seeding twice produces identical IDs.
 */
export function stableSubtaskId(taskKey: string, index: number): string {
  const hash = crypto.createHash("sha256").update(`smooth-moves:subtask:v1:${taskKey}:${index}`).digest();
  const bytes = Buffer.from(hash.subarray(0, 16));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  const hex = bytes.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20, 32)}`;
}

export function validateTemplate(template: PlannerTemplate): void {
  if (!Number.isInteger(template.templateVersion) || template.templateVersion < 1) {
    throw new Error("Invalid templateVersion.");
  }
  const phaseIds = new Set(template.phases.map((p) => p.id));
  if (phaseIds.size !== FIXED_PHASE_IDS.length) {
    throw new Error(`Expected ${FIXED_PHASE_IDS.length} unique phases.`);
  }
  for (const expectedPhase of FIXED_PHASE_IDS) {
    if (!phaseIds.has(expectedPhase)) {
      throw new Error(`Missing required phaseId: ${expectedPhase}`);
    }
  }

  const seenTaskKeys = new Set<string>();
  for (const task of template.tasks) {
    if (!task.key || !/^[a-z0-9-]+$/.test(task.key)) {
      throw new Error(`Invalid task key: ${task.key}`);
    }
    if (seenTaskKeys.has(task.key)) {
      throw new Error(`Duplicate task key: ${task.key}`);
    }
    seenTaskKeys.add(task.key);

    if (!phaseIds.has(task.phaseId)) {
      throw new Error(`Task ${task.key} references unknown phaseId: ${task.phaseId}`);
    }
    if (!(VALID_PRIORITIES as readonly string[]).includes(task.priority)) {
      throw new Error(`Task ${task.key} has invalid priority: ${task.priority}`);
    }
    if (task.dueOffsetDays !== null && !Number.isInteger(task.dueOffsetDays)) {
      throw new Error(`Task ${task.key} has non-integer dueOffsetDays.`);
    }
    if (!task.title || task.title.length > 120) {
      throw new Error(`Task ${task.key} has invalid title length.`);
    }
    if (typeof task.description !== "string" || task.description.length > 2000) {
      throw new Error(`Task ${task.key} has invalid description length.`);
    }
    if (!Array.isArray(task.subtasks) || task.subtasks.length > 50) {
      throw new Error(`Task ${task.key} has invalid subtasks array.`);
    }
  }

  const seenCategories = new Set<string>();
  for (const cat of template.defaultCategories) {
    const expectedId = `cat-${cat.systemKey}`;
    if (cat.id !== expectedId || seenCategories.has(cat.id)) {
      throw new Error(`Invalid or duplicate category id: ${cat.id}`);
    }
    seenCategories.add(cat.id);
    if (!(VALID_COLORS as readonly string[]).includes(cat.color)) {
      throw new Error(`Category ${cat.id} has invalid color: ${cat.color}`);
    }
    if (!Number.isInteger(cat.plannedMinor) || cat.plannedMinor < 0) {
      throw new Error(`Category ${cat.id} has invalid plannedMinor.`);
    }
  }

  const seenSpaces = new Set<string>();
  const seenSpaceIcons = new Set<string>();
  for (const spc of template.defaultSpaces) {
    const expectedId = `spc-${spc.systemKey}`;
    if (spc.id !== expectedId || seenSpaces.has(spc.id)) {
      throw new Error(`Invalid or duplicate space id: ${spc.id}`);
    }
    seenSpaces.add(spc.id);
    if (!(VALID_COLORS as readonly string[]).includes(spc.color)) {
      throw new Error(`Space ${spc.id} has invalid color: ${spc.color}`);
    }
    if (!(VALID_SPACE_KINDS as readonly string[]).includes(spc.kind)) {
      throw new Error(`Space ${spc.id} has invalid kind: ${spc.kind}`);
    }
    if (!(VALID_SPACE_ICONS as readonly string[]).includes(spc.icon)) {
      throw new Error(`Space ${spc.id} has invalid icon: ${spc.icon}`);
    }
    if (seenSpaceIcons.has(spc.icon)) {
      throw new Error(`Duplicate space icon in template: ${spc.icon}`);
    }
    seenSpaceIcons.add(spc.icon);
  }
}

export interface BuildSeedOptions<TTimestamp> {
  createdBy: string;
  timestamp: TTimestamp;
  moveDate?: string | null;
}

export function buildSeed<TTimestamp>(
  template: PlannerTemplate,
  options: BuildSeedOptions<TTimestamp>,
): SeedBundle<TTimestamp> {
  validateTemplate(template);
  const { createdBy, timestamp } = options;
  const moveDate = options.moveDate ?? null;
  if (moveDate !== null && !isValidCalendarDate(moveDate)) {
    throw new Error("Invalid moveDate supplied to buildSeed.");
  }

  const provenance = {
    createdAt: timestamp,
    createdBy,
    updatedAt: timestamp,
    updatedBy: createdBy,
  };

  const tasks: Array<SeedDocument<SeedTaskData<TTimestamp>>> = template.tasks.map((t) => {
    const hasOffset = t.dueOffsetDays !== null;
    const dueSource: "TEMPLATE" | "NONE" = hasOffset ? "TEMPLATE" : "NONE";
    const dueDate = hasOffset && moveDate !== null ? computeDueDate(moveDate, t.dueOffsetDays as number) : null;
    const subtasks: SeedSubtask[] = t.subtasks.map((raw, idx) => {
      const title = typeof raw === "string" ? raw : raw.title;
      if (!title || title.length > 120) {
        throw new Error(`Invalid subtask title in task ${t.key}.`);
      }
      return {
        id: stableSubtaskId(t.key, idx),
        title,
        done: false,
      };
    });

    return {
      id: `tpl-${t.key}`,
      data: {
        phaseId: t.phaseId as PhaseId,
        title: t.title,
        description: t.description,
        status: "TODO",
        priority: t.priority as TaskPriority,
        dueOffsetDays: t.dueOffsetDays,
        dueDate,
        dueSource,
        assignedPersonId: null,
        subtasks,
        templateKey: t.key,
        doneAt: null,
        ...provenance,
      },
    };
  });

  const categories: Array<SeedDocument<SeedCategoryData<TTimestamp>>> = template.defaultCategories.map((c) => ({
    id: `cat-${c.systemKey}`,
    data: {
      name: c.name,
      plannedMinor: c.plannedMinor,
      color: c.color as PaletteColor,
      icon: c.icon,
      systemKey: c.systemKey,
      ...provenance,
    },
  }));

  const spaces: Array<SeedDocument<SeedSpaceData<TTimestamp>>> = template.defaultSpaces.map((s) => ({
    id: `spc-${s.systemKey}`,
    data: {
      name: s.name,
      kind: s.kind as SpaceKind,
      color: s.color as PaletteColor,
      icon: s.icon as SpaceIcon,
      archivedAt: null,
      ...provenance,
    },
  }));

  return {
    templateVersion: template.templateVersion,
    tasks,
    categories,
    spaces,
  };
}
