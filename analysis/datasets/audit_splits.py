"""Audit the author's split lists, using results from analyze.py."""
import argparse
import json
from collections import Counter, defaultdict
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('--source', type=Path, required=True)
parser.add_argument('--results', type=Path, required=True)
args = parser.parse_args()
rows = json.loads((args.results / 'image-manifest.json').read_text(encoding='utf-8'))
summary_path = args.results / 'summary.json'
summary = json.loads(summary_path.read_text(encoding='utf-8'))
memberships = defaultdict(list)
labels = {Path(r['path']).name: r['label'] for r in rows}
stats = {}
for split in ('train', 'val', 'test'):
    entries = [line.split() for line in (args.source / f'one-indexed-files-notrash_{split}.txt').read_text().splitlines() if line.strip()]
    counts = Counter()
    missing = []
    for name, label in entries:
        memberships[name].append(split)
        if name in labels:
            counts[labels[name]] += 1
        else:
            missing.append(name)
    stats[split] = dict(rows=len(entries), classes=dict(counts), missing=missing)
stats['repeated_filenames'] = {name: splits for name, splits in memberships.items() if len(splits) > 1}
stats['not_in_split'] = sorted(set(labels) - set(memberships))
stats['exact_duplicate_cross_split'] = [dict(paths=paths, splits={p: memberships[Path(p).name] for p in paths}) for paths in summary['exact_pixel_duplicates'] if len({s for p in paths for s in memberships[Path(p).name]}) > 1]
pairs = json.loads((args.results / 'near-duplicate-candidates.json').read_text(encoding='utf-8'))
stats['dhash_candidate_cross_split_pairs'] = sum(set(memberships[Path(p['a']).name]) != set(memberships[Path(p['b']).name]) for p in pairs)
summary['author_splits'] = stats
summary_path.write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding='utf-8')
print(json.dumps(stats, indent=2, ensure_ascii=False))
