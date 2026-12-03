import * as crypto from "node:crypto";

export const CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
export const SHORT_CODE_LENGTH = 8;
export const JOIN_CODE_LENGTH = 10;
export const QR_PREFIX = "SM1-";

const ALPHABET_SET = new Set<string>(CROCKFORD_ALPHABET.split(""));
const QR_PAYLOAD_REGEX = /^SM1-[0-9A-HJKMNP-TV-Z]{8}$/;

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

export function generateShortCode(): string {
  return generateCode(SHORT_CODE_LENGTH);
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
  const clean = normaliseCode(code, SHORT_CODE_LENGTH);
  if (!clean) {
    throw new Error("Invalid 8-character short code.");
  }
  return `${clean.slice(0, 4)}-${clean.slice(4, 8)}`;
}

export function formatQrPayload(code: string): string {
  const clean = normaliseCode(code, SHORT_CODE_LENGTH);
  if (!clean) {
    throw new Error("Invalid 8-character short code.");
  }
  return `${QR_PREFIX}${clean}`;
}

export function parseQrPayload(payload: unknown): string | null {
  if (typeof payload !== "string" || !QR_PAYLOAD_REGEX.test(payload)) {
    return null;
  }
  return payload.slice(QR_PREFIX.length);
}
