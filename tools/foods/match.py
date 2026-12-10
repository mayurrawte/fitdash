import json, re, sys, csv, difflib, openpyxl
indb_path, mm_path, out = sys.argv[1:4]
ws = openpyxl.load_workbook(indb_path, read_only=True).worksheets[0]
rows = list(ws.iter_rows(values_only=True)); h = {k: n for n, k in enumerate(rows[0])}
def words(s):
    s = s.lower().replace('/', ' ').replace('-', ' ')
    s = re.sub(r'[^a-z ]', ' ', s)
    stop = {'with','and','the','of','ka','ki','ke','aur','in','style','recipe','a','curry'}
    return {w.rstrip('s') for w in s.split() if w not in stop and len(w) > 2}
indb = []
for r in rows[1:]:
    if not r[0]: continue
    indb.append(dict(code=r[0], name=r[1], kcal100=r[h['energy_kcal']], unit=r[h['servings_unit']] or '',
                     kcal=r[h['unit_serving_energy_kcal']], protein=r[h['unit_serving_protein_g']], w=words(r[1])))
mm = json.load(open(mm_path))['scored_recipes']
res = []
for d in mm:
    w = words(d['name'])
    best, score = None, 0
    for i in indb:
        if not w or not i['w']: continue
        j = len(w & i['w']) / len(w | i['w'])
        r = difflib.SequenceMatcher(None, d['name'].lower(), i['name'].lower()).ratio()
        s = max(j, r * 0.9)
        if s > score: best, score = i, s
    n = d.get('nutrition') or {}
    row = dict(dish=d['name'], diet=d.get('diet'), course=d.get('course'), mm_kcal=n.get('calories'), mm_protein=n.get('protein_g'),
               match='', score=round(score, 2), indb_unit='', indb_kcal='', indb_kcal100='', diff_pct='')
    if best and score >= 0.5:
        row.update(match=best['name'], indb_unit=best['unit'], indb_kcal=round(best['kcal'] or 0), indb_kcal100=round(best['kcal100'] or 0))
        if best['kcal'] and n.get('calories'): row['diff_pct'] = round((n['calories'] - best['kcal']) / best['kcal'] * 100)
    res.append(row)
with open(out, 'w', newline='') as f:
    wr = csv.DictWriter(f, fieldnames=list(res[0])); wr.writeheader(); wr.writerows(res)
m = [r for r in res if r['match']]
print('matched', len(m), 'of', len(res))
print('within 25%', sum(1 for r in m if r['diff_pct'] != '' and abs(r['diff_pct']) <= 25))
print('off by more than 25%', sum(1 for r in m if r['diff_pct'] != '' and abs(r['diff_pct']) > 25))
