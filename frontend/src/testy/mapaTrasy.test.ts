import { describe, expect, it } from 'vitest';
import { naPixely, vyrez } from '../komponenty/mapaTrasy';

describe('mapa trasy', () => {
  it('stred sveta je v strede mapy', () => {
    const [x, y] = naPixely([0, 0], 1);
    expect(x).toBeCloseTo(256);
    expect(y).toBeCloseTo(256);
  });
  it('celá trasa sa zmestí do výrezu', () => {
    const v = vyrez([[49.2, 18.7], [49.35, 19.0], [49.1, 18.9]]);
    expect(v.z).toBeGreaterThan(8);
    for (const [x, y] of v.body) {
      expect(x - v.x).toBeGreaterThanOrEqual(0);
      expect(x - v.x).toBeLessThanOrEqual(600);
      expect(y - v.y).toBeGreaterThanOrEqual(0);
      expect(y - v.y).toBeLessThanOrEqual(320);
    }
  });
});
