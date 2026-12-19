"""Index the printed columns, preserving original Devanagari glyphs, tables and maps."""
import hashlib
import json
import re
from itertools import groupby

import pymupdf
from check_pyq_sources import ASSETS, SUBJECTS


def positions(pdf, rows):
    starts = []
    answers = []
    options = []
    headings = []
    for page in list(pdf)[1:]:
        blocks = page.get_text('rawdict', flags=pymupdf.TEXTFLAGS_RAWDICT & ~pymupdf.TEXT_PRESERVE_IMAGES)['blocks']
        if 'Geography' in pdf.name and page.number == 8:
            blocks.sort(key=lambda b: b['bbox'][0] > 300)
        for block in blocks:
            for line in block.get('lines', []):
                span = line['spans'][0]
                x, y = span['origin']
                if not 60 < y < 740:
                    continue
                col = page.number * 2 + int(x > 305)
                pos = (col, round(y - 10, 1))
                chars = [c for s in line['spans'] for c in s['chars']]
                raw = ''.join(c['c'] for c in chars)
                text = raw.strip()
                if span['color'] == 0xffffff and re.fullmatch('20[12][0-9]', text):
                    headings.append((col, round(y - 15)))
                number = re.match(r'(\d+)(?:\.|\s)', text)
                if (number and int(number[1]) == len(starts)+1 and 'Bold' in span['font']
                        and (x < 52 or 305 < x < 317)):
                    starts.append(pos)
                    options.append([])
                if not starts or len(answers) == len(starts):
                    continue
                if re.match(r'^\([abcd]\)', text):
                    for label in re.finditer(r'\([abcd]\)', raw):
                        if len(options[-1]) < 4:
                            options[-1].append((pos, round(chars[label.start()]['origin'][0], 1), label[0]))
                if len(options[-1]) >= 4 and re.match(r'^(उ(?:त्)?तर|उपरोक्त प्रश्न को UPSC|UPSC ने इस प्रश्न)', text):
                    answers.append(pos)
    assert len(starts) == len(rows), (pdf.name, len(starts))
    assert len(answers) == len(rows) and all(len(o) == 4 for o in options)
    return starts, options, answers, headings


def strips(start, end):
    # Each page has two columns. Never include the title, footer or adjacent column.
    assert start < end
    result = []
    for col in range(start[0], end[0]+1):
        top = start[1] if col == start[0] else 60
        bottom = end[1] if col == end[0] else 734
        if bottom - top > 6:
            left = 308 if col % 2 else 40
            result.append([col//2, left, top, left+265, bottom])
    assert result, (start, end)
    return result


def layout(start, opts, answer, end):
    result = {'Q': strips(start, opts[0][0])}
    # A/B and C/D often share a baseline. In other questions each spans several lines.
    lines = [(p, list(g)) for p,g in groupby(opts, lambda o:o[0])]
    assert len(lines) >= 2
    for k,(pos, labels) in enumerate(lines):
        stop = lines[k+1][0] if k+1 < len(lines) else answer
        if len(labels) == 2:
            col, y = pos
            for j, (_, x, label) in enumerate(labels):
                right = labels[1][1]-2 if j==0 else (573 if col%2 else 305)
                result[label[1].upper()] = [[col//2, x-2, y, right, round(y+14.5,1)]]
            # Diagrams between the last option and the answer belong to the solution.
            if stop == answer and (stop[0]-col)*674+stop[1]-y > 55:
                answer = (col, round(y+14.5,1))
        else:
            assert len(labels)==1
            result[labels[0][2][1].upper()] = strips(pos, stop)
    result['X'] = strips(answer, end)
    return result


def main():
    records = json.loads((ASSETS / 'upsc_pyq_seed.json').read_text())
    index = {}
    for name in SUBJECTS:
        filename = name+' 2013-2024.pdf'
        rows = [r for r in records if r['sourcePdfName'] == filename]
        with pymupdf.open(ASSETS / 'sources' / filename) as pdf:
            starts, options, answers, headings = positions(pdf, rows)
            for i, row in enumerate(rows):
                assert starts[i][0]//2 + 1 == row['sourcePageNumber']
                end = starts[i+1] if i+1<len(rows) else (len(pdf)*2-1,734)
                end = min([end] + [h for h in headings if answers[i]<h<end])
                parts = layout(starts[i], options[i], answers[i], end)
                # Three source misprints have duplicate labels. Use the four parsed
                # values with corrected labels rather than displaying misleading ones.
                if len(parts) != 6:
                    assert (name,i+1) in [('Economy',119),('Economy',165),('Science and Technology',27)]
                    parts = {k:parts[k] for k in ('Q','X')}
                content = '|'.join(row[k] for k in ('questionText','optionA','optionB','optionC','optionD','explanation'))
                digest = hashlib.sha256(content.encode()).hexdigest()[:24]
                index[digest] = [filename, parts]
    print(len(index), 'original layouts')
    (ASSETS / 'pyq_layout.json').write_text(json.dumps(index, separators=(',',':')))


if __name__ == '__main__':
    main()
