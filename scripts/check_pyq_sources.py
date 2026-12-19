"""Run with Python 3 and PyMuPDF to compare the bundled Hindi PYQs to their sources."""
import hashlib
import sys
import json
import re
from pathlib import Path
from collections import Counter

import pymupdf

ASSETS = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
SUBJECTS = {'Geography': (3, 140), 'Economy': (2, 189), 'Environment': (6, 186), 'Polity': (1, 172),
            'Current Affairs': (13, 198), 'Science and Technology': (10, 123)}


def normalize(text):
    text = re.sub(r'\s+', '', text)
    text = re.sub(r'([ाीूेैोौृ])\1+', r'\1', text)
    for fixed, raw in [('द्वारा','द्ारा'), ('सन्तुलन','सन्ुलन'), ('वस्तुएँ','वस्ुएँ'),
                       ('विस्तार','विस्ार'), ('तंत्रों','तंत्ों'), ('ब्लूकार्बन','ब्कार्बन'),
                       ('ब्ूकार्बन','ब्कार्बन'), ('ब्लॉकचेन','ब्ॉकचेन'), ('सैन्यकार्य','सैन्कार्य'),
                       ('कर्तव्यकौन','कर्तव्कौन'), ('•','z')]:
        text = text.replace(fixed, raw)
    return text


def extract(pdf):
    year = None
    items = []
    for index in range(1, len(pdf)):
        page = pdf[index]
        # Exercise every content page, including image and table pages.
        assert page.get_pixmap(matrix=pymupdf.Matrix(.3, .3)).width > 0
        blocks = page.get_text('dict')['blocks']
        geography = Path(pdf.name).name.startswith('Geography ')
        if geography and index == 8:
            # Printed page 77 stores the right column first (questions 23–26).
            blocks.sort(key=lambda block: block['bbox'][0] > 300)
        for block in blocks:
            for line in block.get('lines', []):
                span = line['spans'][0]
                x, y = span['bbox'][:2]
                text = ''.join(s['text'] for s in line['spans']).strip()
                if span['color'] == 0xffffff and re.fullmatch('20[12][0-9]', text):
                    year = int(text)
                    continue
                if y < 59 or (geography and y > 733) or text in ('vvvvv', 'Study IAS with Dharmendra Jakhar', 'jktO;oLFkk',
                                      'vFkZO;oLFkk', 'i;kZoj.k', 'foKku ,oa izkS|ksfxdh', 'lelkef;dh'):
                    continue
                if re.fullmatch(r'\(\d{3}\)', text):
                    continue
                number = re.match(r'(\d+)(?:\.|\s)', text)
                if (number and int(number[1]) == len(items)+1 and 'Bold' in span['font']
                        and (x < 52 or 305 < x < 317)):
                    items.append([index+1, year, []])
                    text = text[number.end():]
                if items:
                    items[-1][2].append(text)
    return items


def check_themes(rows, reference=None):
    """Optional argument: path to Prelims_Microthemes_Hindi_FINAL.pdf."""
    seed = ASSETS.parent / 'java/com/example/data/seed/MicrothemeSeedData.kt'
    catalog = re.findall(r'm\((\d+), \d+, \d+, ".*?", (\d+), "', seed.read_text())
    order = [int(theme) for theme, size in catalog for _ in range(int(size))]
    assert len(order) == 1994 and len(catalog) == 225
    if reference:
        with pymupdf.open(reference) as pdf:
            text = '\n'.join(page.get_text() for page in pdf)
        entries = list(re.finditer(r'\[(20\d\d)\]', text))
        assert len(entries) == len(order)
        for i, entry in enumerate(entries):
            if i == 0 or order[i] != order[i-1]:
                assert re.search(r'\b1\.\s*$', text[entry.start()-15:entry.start()])
    grouped = {}
    for row in rows:
        number = row['referenceOrdinal']
        if number:
            assert 1 <= number <= len(order)
            assert row['microthemeIds'] == [order[number-1]]
            if reference:
                assert row['examYear'] == int(entries[number-1][1])
        else:
            assert row['microthemeIds'] == [801] and 'डिजिटल इंडिया' in row['questionText']
        grouped.setdefault(number, []).append(row)
    assert len(grouped) == 992 and len(grouped[0]) == 1
    assert len({r['microthemeIds'][0] for r in rows}) == 151
    variants = []
    for group in grouped.values():
        if len(group) == 1:
            continue
        assert len(group) == 2
        assert len({(r['examYear'], r['correctOption'], r['microthemeIds'][0]) for r in group}) == 1
        pages = []
        for row in group:
            value = '|'.join(row[k] for k in ('questionText', 'optionA', 'optionB'))
            normalized = re.sub(r'\s+', ' ', value.lower()).strip()
            digest = hashlib.sha256(normalized.encode()).hexdigest()[:24]
            pages.append(dict(hash=digest, name=row['sourcePdfName'], page=row['sourcePageNumber']))
        variants.append(pages)
    assert variants == json.loads((ASSETS / 'pyq_variants.json').read_text())
    print('992 unique questions, 151 themes, 16 paired sources, 1 thematic fallback')


def main():
    rows = json.loads((ASSETS / 'upsc_pyq_seed.json').read_text())
    assert len(rows) == sum(size for _, size in SUBJECTS.values())
    check_themes(rows, sys.argv[1] if len(sys.argv) > 1 else None)
    hashes = Counter()
    errors = []
    for name, (subject, size) in SUBJECTS.items():
        filename = name + ' 2013-2024.pdf'
        records = [r for r in rows if r['sourcePdfName'] == filename]
        with pymupdf.open(ASSETS / 'sources' / filename) as pdf:
            items = extract(pdf)
        assert len(items) == len(records) == size, (name, len(items), len(records))
        assert set(r['examYear'] for r in records) == set(range(2013, 2025))
        for n, (r, (page, year, lines)) in enumerate(zip(records, items), 1):
            assert (r['subjectId'], r['sourcePageNumber'], r['examYear']) == (subject, page, year), (name,n,page,year)
            fields = [r[k] for k in ('questionText','optionA','optionB','optionC','optionD','explanation')]
            assert all(s.strip() for s in fields)
            hashes[re.sub(r'\s+', ' ', '|'.join(fields[:3]).lower())] += 1
            answer = re.match(r'उ(?:त्)?तर[ .:–-]*\(? *([a-dA-D]) *\)', fields[-1])
            assert (answer[1].upper() if answer else '') == r['correctOption'], (name,n)
            # Three source misprints and one two-column option layout.
            labels = {('Economy',119):'abca', ('Economy',165):'abca',
                      ('Science and Technology',27):'aabc', ('Environment',146):'acbd'}.get((name,n),'abcd')
            if labels == 'acbd':
                fields[2], fields[3] = fields[3], fields[2]
            expected = normalize(''.join(lines))
            actual = normalize(fields[0] + ''.join(f'({k}){v}' for k,v in zip(labels,fields[1:5])) + fields[-1])
            if actual != expected:
                i = next((i for i,(a,b) in enumerate(zip(actual, expected)) if a!=b),min(len(actual),len(expected)))
                errors.append((name,n,actual[i:i+24],expected[i:i+24]))
        print(name, size)
    assert not errors, (len(errors),errors[:10])
    assert len(hashes) == 1006
    assert sum(not r['correctOption'] for r in rows) == 6
    print('1008 records, 1006 distinct question hashes, 6 without single keys')


if __name__ == '__main__':
    main()
