"""Local dataset audit. Usage: python analyze.py --archive DATA.zip --taco annotations.json --out results"""
import argparse
import hashlib
import io
import json
from collections import Counter, defaultdict
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image, ImageDraw, ImageFont


def sha(data):
    return hashlib.sha256(data).hexdigest()


def duplicates(rows, field):
    groups = defaultdict(list)
    for row in rows:
        groups[row[field]].append(row['path'])
    return [paths for paths in groups.values() if len(paths) > 1]


def audit(archive, taco_file, out):
    out.mkdir(parents=True, exist_ok=True)
    rows, errors, hashes, near_pairs = [], [], [], []
    with ZipFile(archive) as z:
        names = sorted(n for n in z.namelist() if n.lower().endswith(('.jpg', '.jpeg', '.png')) and not n.startswith('__MACOSX/'))
        for name in names:
            data = z.read(name)
            try:
                with Image.open(io.BytesIO(data)) as original:
                    original.load()
                    image = original.convert('RGB')
                    gray = np.asarray(image.convert('L').resize((9, 8), Image.Resampling.LANCZOS))
                    bits = (gray[:, 1:] > gray[:, :-1]).flatten()
                    dhash = sum(int(bit) << i for i, bit in enumerate(bits))
                    pixels = np.asarray(image)
                    mean_gray = pixels.mean(axis=2)
                    laplacian = -4 * mean_gray[1:-1, 1:-1] + mean_gray[:-2, 1:-1] + mean_gray[2:, 1:-1] + mean_gray[1:-1, :-2] + mean_gray[1:-1, 2:]
                    rows.append(dict(path=name, label=Path(name).parent.name, width=image.width, height=image.height, mode=original.mode, bytes=len(data), sha256=sha(data), pixel_sha256=sha(f'{image.size}'.encode() + image.tobytes()), mean_brightness=round(float(mean_gray.mean()), 2), laplacian_variance=round(float(laplacian.var()), 2), dhash=f'{dhash:016x}'))
                    hashes.append(dhash)
            except Exception as error:
                errors.append(dict(path=name, error=str(error)))
        for i, value in enumerate(hashes):
            for j in range(i):
                distance = (value ^ hashes[j]).bit_count()
                if distance <= 4:
                    near_pairs.append(dict(a=rows[j]['path'], b=rows[i]['path'], distance=distance, different_labels=rows[j]['label'] != rows[i]['label']))
        labels = sorted({row['label'] for row in rows})
        font = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', 20) if Path('C:/Windows/Fonts/arial.ttf').exists() else ImageFont.load_default()
        sheet = Image.new('RGB', (1000, len(labels) * 170), '#f3f6f2')
        draw = ImageDraw.Draw(sheet)
        for y, label in enumerate(labels):
            members = [r for r in rows if r['label'] == label]
            draw.text((10, y * 170 + 5), f'{label} ({len(members)})', fill='#173d2b', font=font)
            selected = [members[i] for i in np.linspace(0, len(members) - 1, 5).astype(int)]
            for x, row in enumerate(selected):
                with Image.open(io.BytesIO(z.read(row['path']))) as image:
                    image = image.convert('RGB')
                    image.thumbnail((180, 125))
                    sheet.paste(image, (x * 200 + 10, y * 170 + 34))
        sheet.save(out / 'samples.jpg')
        candidates = sorted(near_pairs, key=lambda p: (not p['different_labels'], p['distance']))[:12]
        if candidates:
            sheet = Image.new('RGB', (700, len(candidates) * 150), 'white')
            draw = ImageDraw.Draw(sheet)
            for y, pair in enumerate(candidates):
                draw.text((5, y * 150 + 5), f"dHash distance={pair['distance']} | {Path(pair['a']).name} / {Path(pair['b']).name}", fill='black', font=font)
                for x, key in enumerate(('a', 'b')):
                    with Image.open(io.BytesIO(z.read(pair[key]))) as image:
                        image = image.convert('RGB')
                        image.thumbnail((240, 110))
                        sheet.paste(image, (x * 350 + 25, y * 150 + 34))
            sheet.save(out / 'duplicate-candidates.jpg')
    counts = Counter(row['label'] for row in rows)
    stats = dict(archive_sha256=sha(archive.read_bytes()), archive_bytes=archive.stat().st_size, images=len(rows), errors=errors, counts=dict(counts), dimensions=dict(Counter(f"{r['width']}x{r['height']}" for r in rows)), modes=dict(Counter(r['mode'] for r in rows)), exact_file_duplicates=duplicates(rows, 'sha256'), exact_pixel_duplicates=duplicates(rows, 'pixel_sha256'), dhash_candidate_pairs=len(near_pairs), dhash_cross_label_candidates=sum(p['different_labels'] for p in near_pairs), majority_accuracy=max(counts.values()) / len(rows), imbalance_ratio=max(counts.values()) / min(counts.values()))
    if taco_file:
        taco = json.loads(taco_file.read_text(encoding='utf-8'))
        categories = {c['id']: c for c in taco['categories']}
        images = {i['id']: i for i in taco['images']}
        instance_counts = Counter(a['category_id'] for a in taco['annotations'])
        bad = []
        for a in taco['annotations']:
            image = images.get(a['image_id'])
            box = a.get('bbox', [])
            if image is None or a['category_id'] not in categories or len(box) != 4:
                bad.append(a['id'])
            elif box[2] <= 0 or box[3] <= 0 or box[0] < -.01 or box[1] < -.01 or box[0] + box[2] > image['width'] + 1 or box[1] + box[3] > image['height'] + 1:
                bad.append(a['id'])
        stats['taco'] = dict(metadata_sha256=sha(taco_file.read_bytes()), images=len(images), annotations=len(taco['annotations']), categories=len(categories), class_counts={categories[k]['name']: v for k, v in instance_counts.most_common()}, classes_under_20=sum(instance_counts[c] < 20 for c in categories), invalid_bbox_or_reference=bad, licenses=taco.get('licenses', []), license_distribution=dict(Counter(str(i.get('license')) for i in images.values())), images_downloaded=False)
    for filename, value in [('summary.json', stats), ('image-manifest.json', rows), ('near-duplicate-candidates.json', near_pairs)]:
        (out / filename).write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({k: v for k, v in stats.items() if k != 'taco'}, ensure_ascii=False, indent=2))
    if 'taco' in stats:
        print(json.dumps({k: v for k, v in stats['taco'].items() if k not in ('licenses', 'class_counts')}, ensure_ascii=False, indent=2))


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--archive', type=Path, required=True)
    parser.add_argument('--taco', type=Path)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    audit(args.archive, args.taco, args.out)
