import { api, type Sezona } from '../api';
import { iso } from '../format';

/** Vyberie sezónu, ktorá obsahuje dnešok, inak najbližšiu budúcu, inak poslednú. */
export async function nacitajSezony(): Promise<{ sezony: Sezona[]; aktualna: Sezona | null }> {
  const sezony = await api<Sezona[]>('/sezony');
  const dnes = iso(new Date());
  const aktualna = sezony.find((s) => s.zaciatok <= dnes && dnes <= s.koniec)
    ?? [...sezony].filter((s) => s.zaciatok > dnes).sort((a, b) => a.zaciatok.localeCompare(b.zaciatok))[0]
    ?? sezony[0] ?? null;
  return { sezony, aktualna };
}
