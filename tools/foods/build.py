# Builds app/src/main/assets/foods.tsv. Inputs: INDB.xlsx from github.com/lindsayjaacks/Indian-Nutrient-Databank-INDB-,
# mealmate hero-recipes JSON, and match.csv from match.py. Run: python build.py INDB.xlsx hero.json match.csv foods.tsv
import json, csv, sys, re, openpyxl
indb_path, mm_path, match_path, out = sys.argv[1:5]
ws = openpyxl.load_workbook(indb_path, read_only=True).worksheets[0]
rows = list(ws.iter_rows(values_only=True)); h = {k: n for n, k in enumerate(rows[0])}
bowl = {'bowl', 'curry bowl', 'small bowl', 'soup bowl', 'dish', 'shallow dish'}
drink = {'glass': ('1 glass', 200), 'tall glass': ('1 glass', 250), 'juice glass': ('1 glass', 200), 'tea cup': ('1 cup', 125)}
pieces = {'chapati': 40, 'roti': 40, 'parantha': 80, 'poori': 30, 'idli': 40, 'dosa': 100, 'vada': 50, 'samosa': 60, 'kachori': 50,
          'ladoo': 35, 'burfi': 30, 'cheela': 70, 'pakora': 20, 'kebab': 40, 'kabab': 40, 'cutlet': 60, 'egg': 50, 'omelette': 100,
          'uttapam': 120, 'appam': 70, 'kofta': 30, 'sandwich': 120, 'thepla': 50, 'gunjia': 40, 'patty': 60, 'roll': 100}
skip = {'souffle dish', 'souffle cup', 'pie', 'tart', 'pastry', 'swiss roll', 'sundae glass', 'casserole dish', 'small mould', 'jar',
        'ice cream cup', 'ice-cream cup', 'fillet', 'large slice', 'pancake', 'cookie', 'biscuit', 'toasted triangle', 'triangle', 'potato'}
drinky = re.compile(r'tea|coffee|lassi|juice|shake|sharbat|sherbet|chaas|buttermilk|milk|thandai|jeera|soda|cooler|punch|smoothie|panna', re.I)
foods = []
for r in rows[1:]:
    if not r[0]: continue
    k100, p100 = r[h['energy_kcal']] or 0, r[h['protein_g']] or 0
    if not 5 <= k100 <= 900: continue
    unit = (r[h['servings_unit']] or '').strip().lower()
    implied = (r[h['unit_serving_energy_kcal']] or 0) / k100 * 100
    if unit in skip: continue
    if unit in bowl or unit == 'cup' and not drinky.search(r[1]): portion, g = '1 katori', 150
    elif unit == 'plate': portion, g = '1 plate', 250
    elif unit in drink: portion, g = drink[unit]
    elif unit == 'cup' or (unit == '' and drinky.search(r[1])): portion, g = '1 glass', 200
    elif unit == 'tablespoon' or re.search(r'pickle|achaar|chutney', r[1], re.I): portion, g = '1 tbsp', 15
    elif unit == 'chicken': portion, g = '1 piece', 100
    elif unit in pieces: portion, g = f'1 {unit}', pieces[unit]
    elif unit in ('piece', 'slice', 'kofta', 'samosa'): portion, g = f'1 {unit}', implied if 15 <= implied <= 150 else 50
    elif unit == '': portion, g = '1 katori', 150
    else: portion, g = f'1 {unit}', implied if 15 <= implied <= 200 else 80
    # Cooked dishes with more than ~250 kcal/100 g usually mean the recipe weight left out the water; drop rather than mislead.
    dense = k100 > (120 if portion == '1 glass' else 250 if portion in ('1 katori', '1 plate') else 450)
    if dense or p100 * 4 > k100 * 0.8: continue
    foods.append(dict(name=r[1].strip(), portion=portion, kcal=round(k100 * g / 100), protein=round(p100 * g / 100, 1), src='indb'))
strong = {x['dish'] for x in csv.DictReader(open(match_path)) if x['match'] and float(x['score']) >= 0.85}
for d in json.load(open(mm_path))['scored_recipes']:
    n = d.get('nutrition') or {}
    if d['name'] in strong or not n.get('calories') or (n.get('protein_g') or 0) * 4 > n['calories']: continue
    foods.append(dict(name=d['name'].strip(), portion='1 serving', kcal=round(n['calories']), protein=round(n.get('protein_g') or 0, 1), src='est'))
seen, uniq = set(), []
for f in foods:
    if f['name'].lower() in seen: continue
    seen.add(f['name'].lower()); uniq.append(f)
with open(out, 'w') as o:
    for f in uniq: o.write(f"{f['name']}\t{f['portion']}\t{f['kcal']}\t{f['protein']}\t{1 if f['src'] == 'est' else 0}\n")
print(len(uniq), 'foods;', sum(f['src'] == 'indb' for f in uniq), 'from INDB,', sum(f['src'] == 'est' for f in uniq), 'estimated')
