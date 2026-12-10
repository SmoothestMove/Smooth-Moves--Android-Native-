import * as crypto from "node:crypto";

export const CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
export const JOIN_CODE_LENGTH = 10;
export const QR_PREFIX = "SM1-";

const ALPHABET_SET = new Set<string>(CROCKFORD_ALPHABET.split(""));
const INITIALS_REGEX = /^[A-Z]{1,3}$/;
const BOX_CODE_REGEX = /^[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$/;
const QR_PAYLOAD_REGEX = /^SM1-[A-Z]{1,3}-(0[1-9]|[1-9][0-9]{1,3})$/;

/**
 * Generates a uniform random code of `length` characters from the 32-char Crockford alphabet.
 * Since 256 is an exact multiple of 32 (256 = 8 * 32), masking `byte & 0x1f` has zero modulo bias.
 */
export function generateCode(length: number): string {
  if (!Number.isInteger(length) || length <= 0) {
    throw new RangeError("Code length must be a positive integer.");
  }
  const bytes = crypto.randomBytes(length);
  let out = "";
  for (let i = 0; i < length; i++) {
    out += CROCKFORD_ALPHABET[bytes[i] & 0x1f];
  }
  return out;
}

export function generateJoinCode(): string {
  return generateCode(JOIN_CODE_LENGTH);
}

export function normaliseInitials(input: unknown): string | null {
  if (typeof input !== "string") {
    return null;
  }
  const cleaned = input.trim().toUpperCase().replace(/[^A-Z]/g, "");
  if (!INITIALS_REGEX.test(cleaned)) {
    return null;
  }
  return cleaned;
}

export function deriveInitialsFromName(name: string): string {
  const parts = name
    .trim()
    .split(/\s+/)
    .map((p) => p.replace(/[^A-Za-z]/g, ""))
    .filter((p) => p.length > 0);
  if (parts.length === 0) {
    return "ME";
  }
  const derived = parts
    .slice(0, 3)
    .map((p) => p[0].toUpperCase())
    .join("");
  return derived.length > 0 ? derived : "ME";
}

export function formatSequentialBoxCode(initials: string, sequenceNumber: number): string {
  const cleanInitials = normaliseInitials(initials);
  if (!cleanInitials) {
    throw new Error("Initials must be 1 to 3 uppercase ASCII letters.");
  }
  if (!Number.isInteger(sequenceNumber) || sequenceNumber < 1 || sequenceNumber > 9999) {
    throw new Error("Box sequence number must be an integer between 1 and 9999.");
  }
  const numStr = sequenceNumber < 10 ? `0${sequenceNumber}` : String(sequenceNumber);
  return `${cleanInitials}-${numStr}`;
}

export function isValidBoxShortCode(code: unknown): code is string {
  return typeof code === "string" && BOX_CODE_REGEX.test(code);
}

export function normaliseBoxCode(input: unknown): string | null {
  if (typeof input !== "string") {
    return null;
  }
  let raw = input.trim();
  if (raw.length === 0) {
    return null;
  }
  if (raw.slice(0, 4).toUpperCase() === QR_PREFIX) {
    raw = raw.slice(4).trim();
  }
  const compact = raw.toUpperCase().replace(/[\s-]+/g, "");
  // Match 1..3 leading ASCII letters followed by 1..4 digit-like characters (0-9 or lookalikes O, I, L)
  // Note: When no hyphen was typed in e.g. "JK-O1" -> compact "JKO1" vs "JK-IL" -> compact "JKIL",
  // preserve explicit hyphen split when a hyphen or space separated initials and digits!
  const explicitParts = raw
    .toUpperCase()
    .split(/[\s-]+/)
    .filter((p) => p.length > 0);

  let lettersPart = "";
  let digitsRaw = "";

  if (explicitParts.length === 2) {
    lettersPart = explicitParts[0];
    digitsRaw = explicitParts[1];
  } else if (explicitParts.length === 1) {
    const match = /^([A-Z]{1,3})([0-9]+)$/.exec(compact);
    if (!match) {
      return null;
    }
    lettersPart = match[1];
    digitsRaw = match[2];
  } else {
    return null;
  }

  if (!INITIALS_REGEX.test(lettersPart) || digitsRaw.length < 1 || digitsRaw.length > 4) {
    return null;
  }

  let digitsClean = "";
  for (let i = 0; i < digitsRaw.length; i++) {
    const ch = digitsRaw[i];
    if (ch === "O") {
      digitsClean += "0";
    } else if (ch === "I" || ch === "L") {
      digitsClean += "1";
    } else if (ch >= "0" && ch <= "9") {
      digitsClean += ch;
    } else {
      return null;
    }
  }

  const seq = Number(digitsClean);
  if (!Number.isInteger(seq) || seq < 1 || seq > 9999) {
    return null;
  }
  return formatSequentialBoxCode(lettersPart, seq);
}

export function normaliseCode(input: unknown, length: number): string | null {
  if (typeof input !== "string" || !Number.isInteger(length) || length <= 0) {
    return null;
  }
  let cleaned = "";
  const upper = input.toUpperCase();
  for (let i = 0; i < upper.length; i++) {
    const ch = upper[i];
    if (ch === " " || ch === "-" || ch === "\t" || ch === "\n" || ch === "\r") {
      continue;
    }
    if (ch === "O") {
      cleaned += "0";
    } else if (ch === "I" || ch === "L") {
      cleaned += "1";
    } else {
      cleaned += ch;
    }
  }
  if (cleaned.length !== length) {
    return null;
  }
  for (let i = 0; i < cleaned.length; i++) {
    if (!ALPHABET_SET.has(cleaned[i])) {
      return null;
    }
  }
  return cleaned;
}

export function formatJoinCode(code: string): string {
  const clean = normaliseCode(code, JOIN_CODE_LENGTH);
  if (!clean) {
    throw new Error("Invalid 10-character join code.");
  }
  return `${clean.slice(0, 5)}-${clean.slice(5, 10)}`;
}

export function formatShortCode(code: string): string {
  const clean = normaliseBoxCode(code);
  if (!clean) {
    throw new Error("Invalid box short code.");
  }
  return clean;
}

export function formatQrPayload(code: string): string {
  if (!isValidBoxShortCode(code)) {
    throw new Error("Invalid canonical box short code for QR payload.");
  }
  return `${QR_PREFIX}${code}`;
}

export function parseQrPayload(payload: unknown): string | null {
  if (typeof payload !== "string" || !QR_PAYLOAD_REGEX.test(payload)) {
    return null;
  }
  return payload.slice(QR_PREFIX.length);
}
