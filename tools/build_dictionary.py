"""Build bundled lexical assets offline from the inputs in DICTIONARY.md.
Usage: python tools/build_dictionary.py /path/to/inputs app/build/rebuilt
"""
from pathlib import Path
from collections import defaultdict
import sys, re, gzip, shutil
root,assets=map(Path,sys.argv[1:])
out=assets/'lexicon'
out.mkdir(parents=True,exist_ok=True)
(assets/'licenses').mkdir(exist_ok=True)
for old in out.glob('*.bin'):old.unlink()
wn=root/'WordNet-3.0'/'dict'
for src,dst in [(wn.parent/'LICENSE','WordNet-3.0.txt'),(root/'cmu.LICENSE','CMUdict.txt')]:
    shutil.copyfile(src,assets/'licenses'/dst)
def clean(s):
    return ' '.join(s.replace('_',' ').lower().split())
def save(path,lines):
    raw=('\n'.join(lines)+'\n').encode()
    path.write_bytes(gzip.compress(raw,compresslevel=9,mtime=0))
def blocks(prefix,rows):
    for j in range(0,len(rows),256):save(out/f'{prefix}{j//256}.bin',rows[j:j+256])
# Broad American English IPA. Stress is placed before a best-effort syllable onset.
symbols=dict(zip('AA AE AH AO AW AY B CH D DH EH ER EY F G HH IH IY JH K L M N NG OW OY P R S SH T TH UH UW V W Y Z ZH'.split(),
                 'ɑ æ ʌ ɔ aʊ aɪ b tʃ d ð ɛ ɝ eɪ f ɡ h ɪ i dʒ k l m n ŋ oʊ ɔɪ p ɹ s ʃ t θ ʊ u v w j z ʒ'.split()))
clusters=set('bl bɹ dɹ dw fl fɹ ɡl ɡɹ ɡw kl kɹ kw pl pɹ sk sl sm sn sp st sw tɹ tw θɹ ʃɹ skɹ spl spɹ stɹ'.split())
def ipa(s):
    buf=[];pending=[];first=True
    for p in s:
        if p[-1].isdigit():
            onset=len(pending) if first else int(bool(pending) and pending[-1]!='ŋ')
            if not first:
                for n in (2,3):
                    if len(pending)>=n and ''.join(pending[-n:]) in clusters:onset=n
            cut=len(pending)-onset
            buf.extend(pending[:cut]);buf.append(['','ˈ','ˌ'][int(p[-1])])
            buf.extend(pending[cut:]);pending=[];first=False
            buf.append({'AH0':'ə','ER0':'ɚ'}.get(p,symbols[p[:-1]]))
        else:pending.append(symbols[p])
    result=''.join(buf+pending)
    return result.replace('ˈ','') if len([p for p in s if p[-1].isdigit()])==1 else result
sounds={}
for line in (root/'cmu.dict').read_text().splitlines():
    key,*ps=line.partition('#')[0].split()
    if '(' not in key:sounds[key]=ipa(ps)
sets={}
exceptions=defaultdict(list)
for pos in ['noun','verb','adj','adv']:
    for row in (wn/('data.'+pos)).read_text().splitlines():
        if row.startswith(' '):continue
        a,_,gloss=row.partition('|');fields=a.split()
        part=fields[2].replace('s','a')
        terms=[re.sub(r'\((?:a|p|ip)\)$','',t).replace('_',' ') for t in fields[4:4+2*int(fields[3],16):2]]
        definition,_,examples=gloss.strip().partition('; "')
        example=examples.split('"')[0].strip()
        sets[(part,fields[0])]=[part,definition,example,'|'.join(dict.fromkeys(terms))]
    for row in (wn/(pos+'.exc')).read_text().splitlines():
        key,*vals=row.split()
        for val in vals:
            if clean(val)!=clean(key):exceptions[clean(key)].append(clean(val))
keys={k:i for i,k in enumerate(sets)}
lookup=defaultdict(list)
for row in (wn/'index.sense').read_text().splitlines():
    sense,offset,order,count=row.split()
    term,kind=sense.rsplit('%',1)
    part=' nvara'[int(kind[0])]
    lookup[clean(term)].append((-int(count),int(order),keys[(part,offset)]))
# Replace circular constructions such as "in an irretrievable manner" with
# the actual definition of the associated adjective, retaining the example.
byid=list(sets.values())
# Store each distinct meaning once. Order headword senses by use count, then source order.
rows=[]
for item in sets.values():
    part,definition,example,terms=item
    if part=='r':
        m=re.fullmatch(r'in an? ([a-z-]+) (?:manner|way)',definition)
        if m:
            variants=sorted(lookup.get(m[1],()))
            if variants:
                ref=byid[next((i for _,_,i in variants if byid[i][0]=='a'),variants[0][2])]
                if ref[0]=='a' and len(ref[1])<135:definition+=' ('+m[1]+' means '+ref[1]+')'
    rows.append('\t'.join([part,definition,example,terms]))
for line in Path(__file__).with_name('common.tsv').read_text().splitlines():
    word,kind,definition=line.split('\t')
    lookup[word].append((-100000,0,len(rows)))
    rows.append('\t'.join([kind,definition,'','']))
blocks('s',rows)
heads=[]
for term in sorted(set(lookup)|set(exceptions)):
    ids=list(dict.fromkeys(t[2] for t in sorted(lookup.get(term,()))))
    roots=list(dict.fromkeys(v for v in exceptions.get(term,()) if v in lookup))
    if not (ids or roots):continue
    heads.append('\t'.join([term,sounds.get(term,''),','.join(map(str,ids)),'|'.join(roots)]))
blocks('w',heads)
(out/'index.txt').write_text('\n'.join(s.split('\t')[0] for s in heads[::256])+'\n')
print(len(lookup),'headwords,',len(rows),'senses,',sum(k in sounds for k in lookup),'pronunciations,',len(heads),'keys,',sum(x.stat().st_size for x in out.iterdir()),'bytes')
