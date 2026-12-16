# Builds app/src/main/assets/muscles.tsv from MuscleMap's body outlines (MIT, see LICENSE here).
# Run from the repo root: python3 tools/musclemap/build.py
import re
import urllib.request

COMMIT = "d53ddf4d480b65979f1008b203e6b6eda0e67e54"
BASE = f"https://raw.githubusercontent.com/melihcolpan/MuscleMap/{COMMIT}/Sources/MuscleMap/Data/"
FILES = [("male", "front", "MaleFrontPaths"), ("male", "back", "MaleBackPaths"),
         ("female", "front", "FemaleFrontPaths"), ("female", "back", "FemaleBackPaths")]
# Sub-groups overlap their parent's artwork, so only the parent is kept; the rotator cuff is carved out of the upper back.
DROP = {"upperChest", "lowerChest", "innerQuad", "outerQuad", "hipFlexors", "upperAbs", "lowerAbs", "frontDeltoid",
        "rearDeltoid", "upperTrapezius", "lowerTrapezius", "serratus", "rhomboids"}
RENAME = {"rotatorCuff": "upperBack"}

rows = []
for body, view, name in FILES:
    swift = urllib.request.urlopen(BASE + name + ".swift").read().decode()
    for part in re.split(r"BodyPartPathData\(", swift)[1:]:
        slug = re.search(r"slug: \.(\w+)", part).group(1)
        if slug in DROP:
            continue
        for path in re.findall(r'"([Mm][^"]+)"', part):
            rows.append((body, view, RENAME.get(slug, slug), path))

with open("app/src/main/assets/muscles.tsv", "w") as out:
    for r in rows:
        out.write("\t".join(r) + "\n")
print(len(rows), "paths")
