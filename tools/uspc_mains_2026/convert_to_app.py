#!/usr/bin/env python3
"""Convert parsed records.json into per-subject app JSON assets.

Output: app/src/main/assets/pyq/microthemes/uspc2026_<subject>.json
Book key:  uspc2026_<subject>
"""
import json
import os
import re
from collections import Counter, defaultdict

RECORDS = 'tools/uspc_mains_2026/records.json'
OUT_DIR = 'app/src/main/assets/pyq/microthemes'
BOOK_SOURCE = 'UPSC Mains Microthemes 2026 (UPSC Mains + UPSC Prelims + GPSC Mains)'

# subject (as in records) -> (app englishAlias, gujarati name, paper)
SUBJECT_MAP = {
    'Agriculture':              ('Agriculture',              'કૃષિ',                  'GS-3'),
    'Art and Culture':          ('Art and Culture',          'કલા અને સંસ્કૃતિ',      'GS-1'),
    'Disaster Management':      ('Disaster Management',      'આપત્તિ વ્યવસ્થાપન',    'GS-3'),
    'Economic Development':    ('Economic Development',     'આર્થિક વિકાસ',          'GS-3'),
    'Environment':              ('Environment',              'પર્યાવરણ',              'GS-3'),
    'Essay':                   ('Essay',                    'નિબંધ',                'GS-4 · Essay'),
    'Ethics':                  ('Ethics',                   'નીતિશાસ્ત્ર',          'GS-4'),
    'Ethics Case Studies':     ('Case Studies',             'કેસ સ્ટડીઝ',            'GS-4 · Case Studies'),
    'Geography':               ('Geography',                'ભૂગોળ',                'GS-1'),
    'Governance':              ('Governance',               'શાસન વ્યવસ્થા',        'GS-2'),
    'Internal Security':       ('Internal Security',        'આંતરિક સુરક્ષા',      'GS-3'),
    'International Relations': ('International Relations',  'આંતરરાષ્ટ્રીય સંબંધો', 'GS-2'),
    'Modern History':          ('Modern History',           'આધુનિક ઇતિહાસ',      'GS-1'),
    'Off Topic':               ('Miscellaneous',            'વિવિધ',                'GS-1'),
    'Polity':                  ('Polity',                   'રાજ્યવ્યવસ્થા',        'GS-2'),
    'Post Independence':       ('Post Independence',        'સ્વતંત્રતા પછીનું ભારત', 'GS-1'),
    'Science & Technology':    ('Science & Technology',     'વિજ્ઞાન અને ટેકનોલોજી', 'GS-3'),
    'Social Justice':          ('Social Justice',           'સામાજિક ન્યાય',        'GS-2'),
    'Society':                 ('Society',                  'સમાજ',                  'GS-1'),
    'World History':           ('World History',            'વિશ્વ ઇતિહાસ',          'GS-1'),
}

# file-safe subject key
FILE_KEY = {
    'Agriculture': 'agriculture',
    'Art and Culture': 'art',
    'Disaster Management': 'disaster',
    'Economic Development': 'ecodev',
    'Environment': 'environment',
    'Essay': 'essay',
    'Ethics': 'ethics',
    'Ethics Case Studies': 'ethicscase',
    'Geography': 'geography',
    'Governance': 'governance',
    'Internal Security': 'internalsecurity',
    'International Relations': 'intlrelations',
    'Modern History': 'modernhistory',
    'Off Topic': 'offtopic',
    'Polity': 'polity',
    'Post Independence': 'postindependence',
    'Science & Technology': 'sciencetech',
    'Social Justice': 'socialjustice',
    'Society': 'society',
    'World History': 'worldhistory',
}


def clean(text):
    if not text:
        return ''
    return re.sub(r'\s+', ' ', text).strip()


# Normalize microtheme names so the importer's loose() fuzzy matching does not
# merge them into a different existing microtheme. The importer strips
# non-alphanumeric characters and compares; e.g. 'પ્રદૂષણ × સ્ત્રોોતો'
# (with an extra matra) and 'પ્રદૂષણ × સ્ત્રોતો' both loose-match to the
# same string, causing the importer to file 39 extra questions under the
# existing pollution-sources microtheme and break the link-count assertion.
MICROTHEME_NORMALIZE = {
    'પ્રદૂષણ × સ્ત્રોોતો': 'પ્રદૂષણ × સ્ત્રોતો',
}


def normalize_microtheme(name):
    return MICROTHEME_NORMALIZE.get(name, name)


def main():
    recs = json.load(open(RECORDS, encoding='utf-8'))
    by_subject = defaultdict(list)
    for r in recs:
        by_subject[r['subject']].append(r)

    total_questions = 0
    for subject, records in sorted(by_subject.items()):
        alias, gu_name, paper = SUBJECT_MAP[subject]
        fkey = FILE_KEY[subject]
        book_key = f'uspc2026_{fkey}'

        # Build microthemes list (unique by name)
        micro_map = {}  # name_lower -> microtheme dict
        micro_list = []
        for r in records:
            mt = clean(r.get('microtheme', ''))
            mten = clean(r.get('microthemeEn', ''))
            # Fallback: use topic name when no Prelims microthemes marker exists
            if not mt and not mten:
                topic_gu = clean(r.get('topicGu', ''))
                topic_hi = clean(r.get('topicHi', ''))
                topic_en = clean(r.get('topicEn', ''))
                mt = topic_gu or topic_hi or topic_en
                mten = topic_en or topic_hi or topic_gu
            if not mt and not mten:
                continue
            mt = normalize_microtheme(mt)
            mten = normalize_microtheme(mten)
            key = (mt or mten).lower()
            if key not in micro_map:
                entry = {
                    'subject': alias,
                    'name': mt or mten,
                    'englishAlias': mten or mt,
                    'topic': clean(r.get('topicGu', '') or r.get('topicHi', '') or r.get('topicEn', '')),
                }
                micro_map[key] = entry
                micro_list.append(entry)

        # Build questions
        questions = []
        for r in records:
            stage = r['kind']
            if stage == 'MAINS':
                q_paper = paper
                q_stage = 'MAINS'
            elif stage == 'GPSC':
                q_paper = 'GPSC Mains'
                q_stage = 'MAINS'
            else:  # PRELIMS
                q_paper = 'Prelims'
                q_stage = 'PRELIMS'

            # GPSC examYear: extract from tag like "GPSC – 121/2016-17" -> 2017 (end year)
            exam_year = r.get('examYear', 0)
            if stage == 'GPSC' and exam_year == 0:
                m_range = re.search(r'(\d{4})-(\d{2})', r.get('tag', ''))
                if m_range:
                    exam_year = int(m_range.group(1)) + 1
                else:
                    m_year = re.search(r'(\d{4})', r.get('tag', ''))
                    if m_year:
                        exam_year = int(m_year.group(1))

            # Normalize exam: all GPSC-board codes (GPSC, DySO, PI, RFO, AO, ACF, STI, AO-1)
            # are filed under the single "GPSC" exam name.
            exam_name = r.get('exam', 'UPSC')
            if stage == 'GPSC':
                exam_name = 'GPSC'

            q = {
                'answer': r.get('answer', ''),
                'en': clean(r.get('en', '')),
                'exam': exam_name,
                'examYear': exam_year,
                'explanation': clean(r.get('explanation', '')),
                'explanationImages': [],
                'gu': clean(r.get('gu', '')),
                'hi': clean(r.get('hi', '')),
                'microtheme': normalize_microtheme(clean(r.get('microtheme', ''))),
                'microthemeEn': normalize_microtheme(clean(r.get('microthemeEn', ''))),
                'notes': '',
                'optionA': r.get('optionA', ''),
                'optionB': r.get('optionB', ''),
                'optionC': r.get('optionC', ''),
                'optionD': r.get('optionD', ''),
                'page': r.get('page', 0),
                'paper': q_paper,
                'questionImages': [],
                'sourcePdf': 'UPSC Mains Microthemes 2026',
                'stage': q_stage,
                'statements': r.get('statements', []),
                'stemHi': clean(r.get('hi', '')) if stage == 'PRELIMS' else '',
                'tag': r.get('tag', ''),
            }
            # Fallback microtheme: topic name when no Prelims marker exists
            if not q['microtheme'] and not q['microthemeEn']:
                topic_gu = clean(r.get('topicGu', ''))
                topic_hi = clean(r.get('topicHi', ''))
                topic_en = clean(r.get('topicEn', ''))
                q['microtheme'] = normalize_microtheme(topic_gu or topic_hi or topic_en)
                q['microthemeEn'] = normalize_microtheme(topic_en or topic_hi or topic_gu)
            # notes: marks for MAINS, tag for GPSC
            if stage == 'MAINS' and r.get('marks'):
                q['notes'] = f'Marks: {r["marks"]}'
            elif stage == 'GPSC':
                q['notes'] = f'Tag: {r["tag"]}'
            questions.append(q)

        doc = {
            'key': book_key,
            'sourceBook': BOOK_SOURCE,
            'subjects': [{'englishAlias': alias, 'name': gu_name}],
            'microthemes': micro_list,
            'questions': questions,
        }
        out_path = os.path.join(OUT_DIR, f'{book_key}.json')
        with open(out_path, 'w', encoding='utf-8') as fh:
            json.dump(doc, fh, ensure_ascii=False, indent=1)
        total_questions += len(questions)
        print(f'{book_key}: {len(questions)} questions, {len(micro_list)} microthemes -> {out_path}')

    print(f'\nTotal questions written: {total_questions}')


if __name__ == '__main__':
    main()
