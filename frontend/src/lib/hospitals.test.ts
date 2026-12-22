import { describe, expect, it } from "vitest";
import { hospitalImageSources } from "./hospitals";

describe("hospitalImageSources", () => {
  it("builds responsive AVIF and WebP srcSets for bundled hospital assets", () => {
    const sources = hospitalImageSources("/assets/hospitals/harbor.jpg");
    expect(sources.avif).toContain("/assets/hospitals/harbor-400.avif 400w");
    expect(sources.avif).toContain("/assets/hospitals/harbor-768.avif 768w");
    expect(sources.webp).toContain("/assets/hospitals/harbor-400.webp 400w");
    expect(sources.fallback).toBe("/assets/hospitals/harbor.jpg");
  });

  it("allows safe https URLs without synthesizing local variants", () => {
    const sources = hospitalImageSources("https://cdn.example.org/clinic.jpg");
    expect(sources.avif).toBeUndefined();
    expect(sources.webp).toBeUndefined();
    expect(sources.fallback).toBe("https://cdn.example.org/clinic.jpg");
  });

  it("falls back to responsive CareGarden sources for missing or unsafe URLs", () => {
    for (const value of [null, undefined, "", "javascript:alert(1)"]) {
      const sources = hospitalImageSources(value);
      expect(sources.avif).toBeTruthy();
      expect(sources.webp).toBeTruthy();
      expect(sources.fallback).toBeTruthy();
    }
  });
});
