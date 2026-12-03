"""Approximate US respellings of attested CMUdict phones; never predict missing words."""
from pathlib import Path
import re

VOWELS = {'AA':'ah','AE':'a','AH':'uh','AO':'aw','AW':'ow','AY':'eye','EH':'eh','ER':'er','EY':'ay','IH':'ih','IY':'ee','OW':'oh','OY':'oy','UH':'uu','UW':'oo'}
CONSONANTS = {'B':'b','CH':'ch','D':'d','DH':'th','F':'f','G':'g','HH':'h','JH':'j','K':'k','L':'l','M':'m','N':'n','NG':'ng','P':'p','R':'r','S':'s','SH':'sh','T':'t','TH':'th','V':'v','W':'w','Y':'y','Z':'z','ZH':'zh'}
ONSETS = {tuple(p.split()) for p in ['P R','P L','B R','B L','T R','D R','K R','K L','G R','G L','F R','F L','TH R','SH R','S P','S T','S K','S M','S N','S L','S W','S P R','S P L','S T R','S K R','S K W','K W','T W','D W','B Y','K Y','F Y','M Y','P Y','V Y','HH Y']}
R_VOWELS = {'AA':'ar','AO':'or','EH':'air','IH':'eer','UH':'oor'}

def respell(phones):
    units=[]
    i=0
    while i<len(phones):
        phone=phones[i]; base=phone.rstrip('012'); stress=phone[-1] if phone[-1].isdigit() else None
        if base in VOWELS:
            spelling=VOWELS[base]
            if base == "IH" and stress == "1": spelling="i"
            if base == "EH" and stress == "1": spelling="e"
            if i+1<len(phones) and phones[i+1]=='R' and base in R_VOWELS:
                spelling=R_VOWELS[base]; i+=1
            units.append((base,spelling,stress))
        else:
            if base not in CONSONANTS: raise ValueError(base)
            units.append((base,CONSONANTS[base],None))
        i+=1
    nuclei=[i for i,u in enumerate(units) if u[2] is not None]
    if not nuclei: return ''.join(u[1] for u in units)
    boundaries=[0]
    for left,right in zip(nuclei,nuclei[1:]):
        cluster=units[left+1:right]
        onset=0
        if cluster:
            onset=1
            for length in range(2,len(cluster)+1):
                if tuple(u[0] for u in cluster[-length:]) in ONSETS: onset=length
            # A stressed short vowel closes its syllable rather than looking like a
            # long vowel in ordinary spelling (AP-uhl, HAP-ee, DIK-shuh-nair-ee).
            if units[left][0] in {'AE','EH','IH','AH'} and units[left][2]=='1':
                onset=min(onset,len(cluster)-1)
        boundaries.append(right-onset)
    boundaries.append(len(units))
    syllables=[]
    for start,end in zip(boundaries,boundaries[1:]):
        syllable=units[start:end]
        text=''.join(u[1] for u in syllable)
        syllables.append(text.upper() if any(u[2]=='1' for u in syllable) else text)
    return '-'.join(syllables)

def load_guides(path: Path):
    guides={}
    for line in path.read_text().splitlines():
        line=line.split('#',1)[0].strip()
        if not line: continue
        word,*phones=line.split()
        word=re.sub(r'\(\d+\)$','',word).replace('_',' ').lower()
        guide=respell(phones)
        variants=guides.setdefault(word,[])
        if guide not in variants: variants.append(guide)
    return {word:' / '.join(variants) for word,variants in guides.items()}
