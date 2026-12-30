#!/usr/bin/env python3
"""Parse the 15 'UPSC Mains Microthemes 2026' split texts into structured records.

Book structure (verified against the PDFs):
  - Book section subject: page footer "UPSC Mains Microthemes 2026 · <Subject>"
    (21 sections: Geography, Polity, ... Modern History). All questions in a
    section are filed under that section's subject.
  - Topic headings:      N. <EN topic>  then  (Hindi) (Gujarati)
  - GPSC topic headings: N. M(ક) <GU topic>  then  (details)
  - Mains questions:     [UPSC YYYY · N अंक]  EN text  HI text  GU text
  - GPSC/STI questions:  ★ [SUBJECT / GPSC Mains Microthemes / <microtheme> (ક્રમ N)]
                          [GPSC – N/YYYY-YY]  EN text  GU text
  - Prelims section:     [TAG]  [Prelims microthemes:- (EN) / (HI) / (GU)]
                          N. [YYYY] <HI question>  (a)... (b)... (c)... (d)...
                          उत्तर: (x)  <HI explanation>
  - [TAG] is the source code (★SUBJECT) printed on each PYQ; stored for
    reference but NOT used for filing subject.

Output: tools/uspc_mains_2026/records.json  +  stats
"""
import json
import re
import glob
from collections import Counter

def _page_first(path):
    txt = open(path, encoding='utf-8', errors='replace').read()
    pages = [int(x) for x in re.findall(r'पृष्ठ (\d+)', txt)]
    nz = [p for p in pages if p != 0]
    return (nz[0] if nz else 0, path)

FILES = sorted(glob.glob('tools/uspc_mains_2026/split_*.txt'), key=_page_first)

def is_devanagari(s):
    return bool(re.search(r'[\u0900-\u097F]', s))

def is_gujarati(s):
    return bool(re.search(r'[\u0A80-\u0AFF]', s))

def is_latin(s):
    return bool(re.search(r'[A-Za-z]', s))

def split_by_script(text):
    parts = re.split(r'(\s+)', text)
    runs = []
    for tok in parts:
        if not tok.strip():
            continue
        if is_gujarati(tok):
            script = 'gu'
        elif is_devanagari(tok):
            script = 'hi'
        elif is_latin(tok):
            script = 'en'
        else:
            script = 'other'
        if runs and runs[-1][0] == script:
            runs[-1][1].append(tok)
        else:
            runs.append((script, [tok]))
    return [(s, ' '.join(t).strip()) for s, t in runs if t]

# --- preprocessing: replace noise with markers, keep section + page info ---
RE_FOOTER = re.compile(r'^UPSC Mains Microthemes 2026 · (.+)$')
RE_PAGE_LINE = re.compile(r'^पृष्ठ (\d+)$')

def preprocess(text):
    out = []
    for ln in text.split('\n'):
        s = ln.strip()
        mf = RE_FOOTER.match(s)
        if mf:
            out.append('⟦SECTION:' + mf.group(1).strip() + '⟧')
            continue
        mp = RE_PAGE_LINE.match(s)
        if mp:
            if mp.group(1) == '0':
                continue  # extraction artifact, not a real page
            out.append('⟦PAGE:' + mp.group(1) + '⟧')
            continue
        if s in ('CIVILDSAILY', '◆') or s.startswith('◀'):
            continue
        if s.startswith('Copyright © Civilsdaily'):
            continue
        if s.startswith('Civilsdaily IAS,'):
            continue
        if s == '':
            continue
        out.append(s)
    return '\n'.join(out)

# --- marker regexes ---
RE_SECTION = re.compile(r'⟦SECTION:(.+?)⟧')
RE_PAGE = re.compile(r'⟦PAGE:(\d+)⟧')
RE_TOPIC = re.compile(r'(?m)^\d{1,3}(?:\.\d+)?\.\s+[A-Za-z]')
RE_TOPIC_HI = re.compile(r'(?m)^\d{1,3}(?:\.\d+)?\.\s+[\u0900-\u097F]')
RE_TOPIC_GPSC = re.compile(r'(?m)^\d{1,3}\.\s+\d+\(ક\)\s+[\u0A80-\u0AFF]')
RE_MCQ_START = re.compile(r'(?m)^\d{1,3}\.\s*\[(\d{4})\]')
RE_TAG = re.compile(r'(?m)^\[([A-Z][A-Z &\-+]*)\]$')
RE_UPSC = re.compile(r'\[UPSC\s+(\d{4})\s*·\s*((?:\d+(?:\.\d+)?\s*अंक)|(?:Proverb\s*/\s*Maxim|Philosophical|Thematic))\]', re.S)
RE_GPSC = re.compile(r'\[(GPSC|STI|DySO|ACF|AO-1|AO|PI|RFO)(?:\s*[·/]\s*[A-Za-z]+)?\s*[–—-]?\s*([^\]]+)\]', re.S)
RE_STAR = re.compile(r'★\s*\[([^\]]+)\]', re.S)
RE_PRELIMS = re.compile(r'\[Prelims\s+microthemes:-(.*?)\]', re.S)

# ★ header subject -> app subject alias (for reference; filing uses section subject)
STAR_SUBJECT_MAP = {
    'GEOGRAPHY': 'Geography', 'POLITY': 'Polity',
    'SCIENCE & TECHNOLOGY': 'Science & Technology', 'SCIENCE & TECH': 'Science & Technology',
    'ENVIRONMENT': 'Environment', 'ECONOMIC DEVELOPMENT': 'Economic Development',
    'ECONOMICS': 'Economic Development',
    'ARTS & CULTURE': 'Art and Culture', 'ART AND CULTURE': 'Art and Culture',
    'MODERN HISTORY': 'Modern History', 'GOVERNANCE': 'Governance',
    'AGRICULTURE': 'Agriculture', 'OFF TOPIC': 'Off Topic', 'ETHICS': 'Ethics',
    'DISASTER MANAGEMENT': 'Disaster Management', 'INTERNAL SECURITY': 'Internal Security',
    'ETHICS CASE STUDIES': 'Ethics Case Studies', 'ESSAY': 'Essay',
    'POST INDEPENDENCE': 'Post Independence', 'WORLD HISTORY': 'World History',
    'SOCIETY': 'Society', 'SOCIAL JUSTICE': 'Social Justice',
    'INTERNATIONAL RELATIONS': 'International Relations',
}

def parse():
    text = '\n'.join(open(f, encoding='utf-8').read() for f in FILES)
    text = preprocess(text)

    # Find all markers with positions
    marks = []
    for m in RE_SECTION.finditer(text):
        marks.append((m.start(), 'section', m))
    for m in RE_PAGE.finditer(text):
        marks.append((m.start(), 'page', m))
    for m in RE_UPSC.finditer(text):
        marks.append((m.start(), 'upsc', m))
    for m in RE_GPSC.finditer(text):
        marks.append((m.start(), 'gpsc', m))
    for m in RE_STAR.finditer(text):
        marks.append((m.start(), 'star', m))
    for m in RE_PRELIMS.finditer(text):
        marks.append((m.start(), 'prelims', m))
    for m in RE_TAG.finditer(text):
        marks.append((m.start(), 'tag', m))
    for m in RE_TOPIC.finditer(text):
        heading_line = text[m.start():text.find('\n', m.end())] if text.find('\n', m.end()) != -1 else text[m.start():]
        if is_devanagari(heading_line) or is_gujarati(heading_line):
            continue
        line_end = text.find('\n', m.end())
        rest = text[line_end+1:line_end+300] if line_end != -1 else ''
        rest_line = rest.split('\n')[0].strip() if rest else ''
        if rest_line.startswith('(') and (is_devanagari(rest_line) or is_gujarati(rest_line)):
            marks.append((m.start(), 'topic', m))
    for m in RE_TOPIC_GPSC.finditer(text):
        marks.append((m.start(), 'topicgpsc', m))
    for m in RE_TOPIC_HI.finditer(text):
        line_end = text.find('\n', m.end())
        rest = text[line_end+1:line_end+300] if line_end != -1 else ''
        rest_line = rest.split('\n')[0].strip() if rest else ''
        if rest_line.startswith('(') and is_gujarati(rest_line):
            marks.append((m.start(), 'topic', m))
    for m in RE_MCQ_START.finditer(text):
        marks.append((m.start(), 'mcq', m))
    marks.sort(key=lambda x: x[0])

    records = []
    section_subject = ''       # book section subject (from footer)
    page = 0
    topic_en = topic_hi = topic_gu = ''
    microtheme = microtheme_en = microtheme_hi = microtheme_gu = ''
    gpsc_microtheme = ''
    gpsc_microtheme_en = ''
    gpsc_star_subject = ''
    pending_mains = []         # MAINS records of current topic (for microtheme backfill)

    i = 0
    n = len(marks)
    while i < n:
        pos, kind, m = marks[i]
        if kind == 'section':
            section_subject = m.group(1).strip()
            i += 1
            continue
        if kind == 'page':
            page = int(m.group(1))
            i += 1
            continue
        if kind == 'topic':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = re.match(r'\d{1,3}(?:\.\d+)?\.\s+(.+)', seg.split('\n')[0])
            head_text = mm.group(1).strip() if mm else ''
            if is_devanagari(head_text) and not is_gujarati(head_text):
                topic_hi = head_text
                topic_en = ''
            else:
                topic_en = head_text
                topic_hi = ''
            tl = seg.split('\n')[1:]
            hi_parts, gu_parts = [], []
            for ln in tl:
                if not (ln.startswith('(') and ')' in ln):
                    continue
                groups = re.findall(r'\(([^()]*)\)', ln)
                if not groups:
                    continue
                for g in groups:
                    g = g.strip()
                    if is_devanagari(g) and not is_gujarati(g):
                        hi_parts.append(g)
                    elif is_gujarati(g):
                        gu_parts.append(g)
                # nested group: (outer (inner)) — extract outer text before inner paren
                if len(groups) == 1 and ln.count('(') >= 2:
                    inner = ln[1:ln.rfind(')')].strip()
                    m_inner = re.search(r'^(.*?)\s*\(', inner)
                    if m_inner and m_inner.group(1).strip():
                        outer_txt = m_inner.group(1).strip()
                        if is_devanagari(outer_txt) and not is_gujarati(outer_txt):
                            hi_parts.append(outer_txt)
                        elif is_gujarati(outer_txt):
                            gu_parts.append(outer_txt)
            topic_hi = ' '.join([topic_hi] + hi_parts).strip() if topic_hi else ' '.join(hi_parts).strip()
            topic_gu = ' '.join(gu_parts).strip()
            gpsc_microtheme = ''
            gpsc_microtheme_en = ''
            gpsc_star_subject = ''
            pending_mains = []
            i += 1
            continue
        if kind == 'topicgpsc':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = re.match(r'\d{1,3}\.\s+\d+\(ક\)\s+(.+)', seg.split('\n')[0])
            if mm:
                topic_gu = mm.group(1).strip()
                topic_en = ''
                topic_hi = ''
            gpsc_microtheme = ''
            gpsc_microtheme_en = ''
            gpsc_star_subject = ''
            i += 1
            continue
        if kind == 'star':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            inner = m.group(1)
            parts = [p.strip() for p in inner.split('/')]
            gpsc_star_subject = parts[0] if parts else ''
            mt = parts[-1] if parts else ''
            mt_clean = re.sub(r'\s*\(ક્રમ\s*\d+\)\s*$', '', mt).strip()
            scripts = split_by_script(mt_clean)
            en = ' '.join(t for s, t in scripts if s == 'en')
            hi = ' '.join(t for s, t in scripts if s == 'hi')
            gu = ' '.join(t for s, t in scripts if s == 'gu')
            gpsc_microtheme = gu or hi or en or mt_clean
            gpsc_microtheme_en = en
            i += 1
            continue
        if kind == 'tag':
            # [TAG] is the source code; store but don't change filing subject
            i += 1
            continue
        if kind == 'upsc':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = RE_UPSC.search(seg)
            year = int(mm.group(1)) if mm else 0
            mid = mm.group(2).strip() if mm else ''
            mnum = re.match(r'(\d+(?:\.\d+)?)\s*अंक', mid)
            if mnum:
                marks_val = mnum.group(1)
                tag = f'UPSC {year} · {marks_val} अंक'
            else:
                marks_val = ''
                tag = f'UPSC {year} · {mid}'
            body = seg[mm.end():] if mm else seg
            scripts = split_by_script(body)
            en = ' '.join(t for s, t in scripts if s == 'en')
            hi = ' '.join(t for s, t in scripts if s == 'hi')
            gu = ' '.join(t for s, t in scripts if s == 'gu')
            rec = {
                'kind': 'MAINS', 'subject': section_subject,
                'topicEn': topic_en, 'topicHi': topic_hi, 'topicGu': topic_gu,
                'microtheme': '', 'microthemeEn': '',
                'en': en, 'hi': hi, 'gu': gu,
                'examYear': year, 'marks': marks_val,
                'tag': tag, 'exam': 'UPSC',
                'page': page,
            }
            records.append(rec)
            pending_mains.append(rec)
            i += 1
            continue
        if kind == 'gpsc':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = RE_GPSC.search(seg)
            exam = mm.group(1)
            tag = mm.group(2).strip().lstrip('/').strip()
            body = seg[mm.end():]
            scripts = split_by_script(body)
            en = ' '.join(t for s, t in scripts if s == 'en')
            hi = ' '.join(t for s, t in scripts if s == 'hi')
            gu = ' '.join(t for s, t in scripts if s == 'gu')
            gu_lines = gu.split('\n')
            deduped = []
            for ln in gu_lines:
                if not deduped or ln != deduped[-1]:
                    deduped.append(ln)
            gu = '\n'.join(deduped).strip()
            rec = {
                'kind': 'GPSC', 'subject': section_subject,
                'topicEn': topic_en, 'topicHi': topic_hi, 'topicGu': topic_gu,
                'microtheme': gpsc_microtheme, 'microthemeEn': gpsc_microtheme_en,
                'en': en, 'hi': hi, 'gu': gu,
                'examYear': 0, 'marks': '',
                'tag': f'[{exam} – {tag}]', 'exam': exam,
                'page': page,
            }
            records.append(rec)
            i += 1
            continue
        if kind == 'prelims':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = RE_PRELIMS.search(seg)
            inner = mm.group(1) if mm else ''
            ens = re.search(r'\(([^()]*[A-Za-z][^()]*)\)', inner)
            his = re.findall(r'\(([^()]*[\u0900-\u097F][^()]*)\)', inner)
            gus = re.findall(r'\(([^()]*[\u0A80-\u0AFF][^()]*)\)', inner)
            microtheme_en = ens.group(1).strip() if ens else ''
            microtheme_hi = his[0].strip() if his else ''
            microtheme_gu = gus[0].strip() if gus else ''
            microtheme = microtheme_gu or microtheme_hi or microtheme_en
            # backfill microtheme to pending MAINS records of this topic
            for r in pending_mains:
                r['microtheme'] = microtheme
                r['microthemeEn'] = microtheme_en
            pending_mains = []
            i += 1
            continue
        if kind == 'mcq':
            seg_end = marks[i+1][0] if i+1 < n else len(text)
            seg = text[pos:seg_end]
            mm = RE_MCQ_START.search(seg)
            year = int(mm.group(1)) if mm else 0
            body = seg[mm.end():]
            ut = re.search(r'उत्तर\s*[:：]?\s*\(([a-d])\)', body)
            ans = ''
            expl = ''
            if ut:
                ans = ut.group(1).upper()
                expl = body[ut.end():]
                qbody = body[:ut.start()]
            else:
                qbody = body
            exp_marker = re.search(r'(?:स्पष्टीकरण|व्याख्या)\s*[:：]?', expl)
            if exp_marker:
                expl = expl[exp_marker.end():]
            expl = expl.strip()
            opts = re.split(r'(?m)^\s*\(([a-d])\)\s*', qbody)
            qtext = opts[0].strip()
            option = {}
            for j in range(1, len(opts) - 1, 2):
                letter = opts[j].strip().upper()
                txt = opts[j+1].strip()
                option[letter] = txt
            statements = []
            qlines = [l for l in qtext.split('\n') if l.strip()]
            qclean = []
            for l in qlines:
                ms = re.match(r'^(\d+)\.\s+(.*)$', l.strip())
                if ms:
                    statements.append(ms.group(2).strip())
                    qclean.append(ms.group(2).strip())
                else:
                    qclean.append(l.strip())
            qtext_clean = ' '.join(qclean).strip()
            rec = {
                'kind': 'PRELIMS', 'subject': section_subject,
                'topicEn': topic_en, 'topicHi': topic_hi, 'topicGu': topic_gu,
                'microtheme': microtheme, 'microthemeEn': microtheme_en,
                'en': '', 'hi': qtext_clean, 'gu': '',
                'statements': statements,
                'optionA': option.get('A', ''), 'optionB': option.get('B', ''),
                'optionC': option.get('C', ''), 'optionD': option.get('D', ''),
                'answer': ans, 'explanation': expl,
                'examYear': year, 'marks': '',
                'tag': f'[{year}]', 'exam': 'UPSC',
                'page': page,
            }
            records.append(rec)
            i += 1
            continue
        i += 1

    return records

if __name__ == '__main__':
    recs = parse()
    with open('tools/uspc_mains_2026/records.json', 'w', encoding='utf-8') as fh:
        json.dump(recs, fh, ensure_ascii=False, indent=1)
    c = Counter(r['kind'] for r in recs)
    print('total records:', len(recs))
    print(c)
    cs = Counter((r.get('subject','?'), r['kind']) for r in recs)
    for k in sorted(cs):
        print(k, cs[k])
