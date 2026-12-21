import { describe, expect, it } from 'vitest';
import { casNaSekundy, dlzkaUsekov } from '../komponenty/sablony';

describe('šablóny tréningov', () => {
  it('číta trvanie v minútach aj minútach a sekundách', () => {
    expect(casNaSekundy('5')).toBe(300);
    expect(casNaSekundy('1:30')).toBe(90);
    expect(casNaSekundy('0:45')).toBe(45);
    expect(casNaSekundy('1:75')).toBeNull();
    expect(casNaSekundy('abc')).toBeNull();
  });
  it('sčíta trvanie vrátane oddychu medzi intervalmi', () => {
    expect(dlzkaUsekov([
      { druh: 'ROZCVICENIE', opakovania: 1, trvanieS: 600, vykonPct: 70, oddychS: 0, oddychPct: 0 },
      { druh: 'INTERVALY', opakovania: 5, trvanieS: 240, vykonPct: 105, oddychS: 180, oddychPct: 50 },
    ])).toBe(45);
  });
});
