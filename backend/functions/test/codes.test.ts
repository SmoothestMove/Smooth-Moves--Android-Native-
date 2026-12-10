import { describe, it } from "node:test";
import assert from "node:assert/strict";
import * as fs from "node:fs";
import * as path from "node:path";
import {
  CROCKFORD_ALPHABET,
  deriveInitialsFromName,
  formatJoinCode,
  formatQrPayload,
  formatSequentialBoxCode,
  formatShortCode,
  generateJoinCode,
  JOIN_CODE_LENGTH,
  normaliseBoxCode,
  normaliseCode,
  normaliseInitials,
  parseQrPayload,
} from "../src/codes";

interface VectorsFile {
  alphabet: string;
  normalise: Array<{ input: string; length: number; expected: string | null }>;
  boxCodeNormalise: Array<{ input: string; expected: string | null }>;
  qrPayload: {
    format: Array<{ code: string; expected: string }>;
    parse: Array<{ input: string; expected: string | null }>;
    regex: string;
  };
}

function loadVectors(): VectorsFile {
  const candidates = [
    path.resolve(__dirname, "./vectors.json"),
    path.resolve(__dirname, "../../test/vectors.json"),
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) {
      return JSON.parse(fs.readFileSync(p, "utf8")) as VectorsFile;
    }
  }
  throw new Error("test/vectors.json not found");
}

describe("Codes and QR payloads (codes.ts)", () => {
  const vectors = loadVectors();

  it("F-CODE-01: normaliseCode, normaliseBoxCode, QR helpers, and generators pass test/vectors.json and alphabet invariants", () => {
    assert.equal(CROCKFORD_ALPHABET, vectors.alphabet);

    for (const testCase of vectors.normalise) {
      const actual = normaliseCode(testCase.input, testCase.length);
      assert.equal(
        actual,
        testCase.expected,
        `normaliseCode(${JSON.stringify(testCase.input)}, ${testCase.length})`,
      );
    }

    for (const boxCase of vectors.boxCodeNormalise) {
      const actual = normaliseBoxCode(boxCase.input);
      assert.equal(
        actual,
        boxCase.expected,
        `normaliseBoxCode(${JSON.stringify(boxCase.input)})`,
      );
    }

    for (const fmtCase of vectors.qrPayload.format) {
      assert.equal(formatQrPayload(fmtCase.code), fmtCase.expected);
    }
    for (const parseCase of vectors.qrPayload.parse) {
      assert.equal(
        parseQrPayload(parseCase.input),
        parseCase.expected,
        `parseQrPayload(${JSON.stringify(parseCase.input)})`,
      );
    }

    assert.equal(normaliseInitials(" jk "), "JK");
    assert.equal(normaliseInitials("ABCD"), null);
    assert.equal(deriveInitialsFromName("Justin Ketcham"), "JK");

    const alphabetChars = new Set(CROCKFORD_ALPHABET.split(""));
    const generatedJoinCodes = new Set<string>();
    const qrRegex = new RegExp(vectors.qrPayload.regex);

    for (let i = 0; i < 1000; i++) {
      const joinCode = generateJoinCode();
      assert.equal(joinCode.length, JOIN_CODE_LENGTH);
      for (const ch of joinCode) {
        assert.ok(alphabetChars.has(ch), `Unexpected char ${ch} in joinCode`);
      }
      const formattedJoin = formatJoinCode(joinCode);
      assert.match(formattedJoin, /^[0-9A-HJKMNP-TV-Z]{5}-[0-9A-HJKMNP-TV-Z]{5}$/);
      assert.equal(normaliseCode(formattedJoin, JOIN_CODE_LENGTH), joinCode);
      generatedJoinCodes.add(joinCode);

      const seqCode = formatSequentialBoxCode("JK", i + 1);
      assert.equal(formatShortCode(seqCode), seqCode);
      assert.equal(normaliseBoxCode(seqCode), seqCode);

      const qr = formatQrPayload(seqCode);
      assert.match(qr, qrRegex);
      assert.equal(parseQrPayload(qr), seqCode);
    }

    assert.equal(generatedJoinCodes.size, 1000);
  });
});
