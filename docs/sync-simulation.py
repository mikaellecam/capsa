"""Random simulation of the rules in sync-engine.md: one server, two to five devices.

usage: sync-simulation.py <seed> <seconds> <variant> [norestore]
variant: fixed (the documented rules), v1 (as first written), or one name from FLAWS to break a single rule.
"""
import random, sys, time, collections

SEED, SECS, VARIANT = int(sys.argv[1]), float(sys.argv[2]), sys.argv[3]
RESTORES = len(sys.argv) < 5
FLAWS = {
    'advance_base',    # a dirty group takes the incoming revision as its base
    'final_entry',     # a removed collection entry can never return
    'percent_lww',     # percent is plain newest-wins
    'text_lww',        # notes are plain newest-wins
    'no_cycle_check',  # collection parents are not checked
    'blind_rename',    # renaming a merged duplicate overwrites whatever the kept id holds
    'forget_skipped',  # a value skipped because of a local edit is not remembered
    'restore_naive',   # after a server restore, merges and waiting edits get no special care
    'drop_on_merge',   # a device drops its copy of a merged title before the merged values arrive
    'merge_last',      # the server announces a merge after the merged values
    'equal_is_noop',   # the same value set twice independently is not recorded
    'silent_reject',   # a refused change is not answered with the winning value
}
ON = set() if VARIANT == 'fixed' else (FLAWS if VARIANT == 'v1' else {VARIANT})
assert ON <= FLAWS
WORKS = ['w1', 'w2', 'w3']          # w1 and w2 are the same book imported twice
COLS = ['c1', 'c2', 'c3']
PUSH = PULL = 4
NOW = [0]

def kind(key):
    return key[1]

def initial(key):
    return {'rating': None, 'pos': None, 'pct': (0, 0), 'note': '', 'del': False, 'entry': False, 'parent': None}[kind(key)]

ALL = [(w, g) for w in WORKS for g in ('rating', 'pos', 'pct', 'note', 'del')] \
    + [((c, w), 'entry') for c in COLS[:2] for w in WORKS] + [(c, 'parent') for c in COLS]

def rename(key, frm, to):
    rec, g = key
    if rec == frm: return (to, g)
    if isinstance(rec, tuple) and rec[1] == frm: return ((rec[0], to), g)
    return key

def join_text(new, old):
    """Whole notes are compared, never parts of their text: 'art' is not contained in 'party'."""
    n, o = [x for x in new.split('|') if x], [x for x in old.split('|') if x]
    if set(n) <= set(o): return old
    if set(o) <= set(n): return new
    return '|'.join(n + [x for x in o if x not in n])

def combine(key, a, at, b, bt):
    """a and b were both changed independently. Returns (value, time)."""
    k = kind(key)
    t = max(at, bt)
    if k == 'pct' and 'percent_lww' not in ON: return max(a, b), t
    if k == 'note' and 'text_lww' not in ON:
        j = join_text(a, b) if at > bt else join_text(b, a)
        return j, (at if j == a else bt if j == b else NOW[0] + .5)
    if k == 'del': return (a or b), t
    if k == 'entry' and 'final_entry' in ON: return (a and b), t
    return (a, at) if at > bt else (b, bt)

class Server:
    def __init__(s):
        s.g, s.rev, s.redirect, s.merges, s.epoch = {}, 0, {}, [], 0
    def snapshot(s): return dict(s.g), s.rev, dict(s.redirect), list(s.merges)
    def restore(s, snap):
        s.g, s.rev, s.redirect, s.merges = dict(snap[0]), snap[1], dict(snap[2]), list(snap[3]); s.epoch += 1
    def put(s, key, v, t, dev):
        s.rev += 1; s.g[key] = (v, t, dev, s.rev)
    def cyclic(s, col, parent):
        seen = {col}
        while parent is not None:
            if parent in seen: return True
            seen.add(parent); parent = s.g.get((parent, 'parent'), (None,))[0]
        return False
    def merge(s, frm, to):
        s.redirect[frm] = to
        if 'merge_last' not in ON: s.rev += 1; s.merges.append((s.rev, frm, to))
        for key in [k for k in s.g if rename(k, frm, to) != k]:
            v, t, dev, _ = s.g.pop(key); nk = rename(key, frm, to)
            if nk in s.g:
                cv, ct, _, _ = s.g[nk]; nv, nt = combine(nk, v, t, cv, ct); s.put(nk, nv, nt, 'server')
            else: s.put(nk, v, t, 'server')
        if 'merge_last' in ON: s.rev += 1; s.merges.append((s.rev, frm, to))
    def sync(s, dev, cursor, changes):
        acks = []
        for key0, v, t, base, resend in changes:
            key = key0; moved = False
            for f, to in s.redirect.items():
                nk = rename(key, f, to)
                if nk != key: key, base, moved = nk, 0, 'blind_rename' not in ON
            cur = s.g.get(key)
            if cur is None: nv, nt = v, t
            elif cur[0] == v:
                if t > cur[1] and 'equal_is_noop' not in ON: s.put(key, v, t, dev)
                c = s.g[key]; acks.append((key0, key, v, c[1], c[3])); continue
            elif cur[3] <= base or (cur[2] == dev and not moved and t >= cur[1]): nv, nt = v, t
            elif resend and kind(key) == 'del': nv, nt = (v, t) if t > cur[1] else (cur[0], cur[1])
            else: nv, nt = combine(key, v, t, cur[0], cur[1])
            if kind(key) == 'pct' and cur and 'percent_lww' not in ON: nv = max(nv, cur[0])
            if kind(key) == 'entry' and 'final_entry' in ON and cur and cur[0] is False and cur[3]: nv = False
            if kind(key) == 'parent' and 'no_cycle_check' not in ON and s.cyclic(key[0], nv):
                nv, nt = (cur[0], cur[1]) if cur else (None, t)
                s.put(key, nv, nt, 'server')
            elif cur is None or nv != cur[0]:
                s.put(key, nv, nt, dev if nv == v else 'server')
            c = s.g[key]
            if c[0] == v or 'silent_reject' not in ON: acks.append((key0, key, c[0], c[1], c[3]))
        # the server notices that w1 and w2 are the same file
        if 'w2' not in s.redirect and all(any(k[0] == w for k in s.g) for w in ('w1', 'w2')) \
           and not any(s.g.get((w, 'del'), (False,))[0] for w in ('w1', 'w2')):
            s.merge('w2', 'w1')
        feed = [(r, 'm', f, to) for r, f, to in s.merges if r > cursor] \
             + [(c[3], 'g', k, c) for k, c in s.g.items() if c[3] > cursor]
        feed.sort(key=lambda x: x[0])
        page = feed[:PULL]
        return acks, page, (page[-1][0] if page else cursor)

class Client:
    def __init__(s, name, skew):
        s.n, s.skew, s.local, s.shadow, s.cursor, s.gone, s.force, s.resend, s.epoch = name, skew, {}, {}, 0, set(), set(), set(), 0
    def get(s, key): return s.local.get(key, (initial(key), 0))
    def base(s, key): return s.shadow.get(key, (initial(key), 0))
    def dirty(s): return [k for k in s.local if s.local[k][0] != s.base(k)[0] or k in s.force or k in s.resend]
    def new_epoch(s, e):
        s.epoch, s.cursor = e, 0; d = set(s.dirty()) - s.resend
        s.resend = {k for k in s.local if k not in d}
        if 'restore_naive' not in ON: s.force |= d
        s.shadow = {k: (v, 0) for k, (v, _) in s.shadow.items()}
    def request(s, rnd):
        d = s.dirty(); rnd.shuffle(d)
        return [(k, s.local[k][0], s.local[k][1], s.base(k)[1], k in s.resend and 'restore_naive' not in ON) for k in d[:PUSH]]
    def take(s, key, v, t, rev, sent=None):
        clean = s.get(key)[0] == s.base(key)[0] and key not in s.force and key not in s.resend
        same = s.get(key)[0] == v and (s.get(key)[1] <= t or 'equal_is_noop' in ON)
        if clean or same or (sent is not None and s.get(key) == sent):
            s.local[key] = (v, t); s.shadow[key] = (v, rev); s.force.discard(key); s.resend.discard(key)
        elif 'forget_skipped' not in ON and 'advance_base' not in ON: s.force.add(key)
        elif 'advance_base' in ON: s.shadow[key] = (v, rev)
    def apply(s, sent, acks, page, cursor):
        sent = {k: (v, t) for k, v, t, _, _ in sent}
        for key0, key, v, t, rev in acks:
            if key0 != key: continue            # renamed: handled when the merge arrives
            if v == sent[key][0]:
                s.shadow[key] = (v, rev); s.resend.discard(key)
                if s.get(key) == sent[key]: s.force.discard(key)
            else: s.take(key, v, t, rev, sent[key])
        for item in page:
            if item[1] == 'm': s.renamed(item[2], item[3])
            elif item[0] >= s.base(item[2])[1]: s.take(item[2], item[3][0], item[3][1], item[0])
        s.cursor = cursor
    def renamed(s, frm, to):
        s.gone.add(frm)
        for key in [k for k in s.local if rename(k, frm, to) != k]:
            forced = key in s.force or key in s.resend; s.force.discard(key); s.resend.discard(key)
            v, t = s.local.pop(key); was = s.shadow.pop(key, (initial(key), 0))[0]; nk = rename(key, frm, to)
            if v == was and not forced and 'drop_on_merge' in ON: continue   # trusts the server to still have it
            if nk in s.local and (s.get(nk)[0] != s.base(nk)[0] or 'blind_rename' not in ON):
                cv, ct = s.local[nk]; s.local[nk] = combine(nk, v, t, cv, ct)
            else: s.local[nk] = (v, t)
            s.shadow[nk] = (s.base(nk)[0], 0); s.force.add(nk) # not based on anything the server knows under this id

def run(seed):
    rnd = random.Random(seed); clock = 0
    skewed = rnd.random() < .3
    srv = Server(); cs = [Client('d%d' % i, rnd.randint(-40, 40) if skewed else 0) for i in range(rnd.randint(2, 5))]
    last = {}; replaced = set(); written = set(); best = {}; ntok = 0
    norm = lambda k: rename(k, 'w2', 'w1') if 'w2' in srv.redirect else k
    ops = []; undone = set(); snap = srv.snapshot(); restored = False; restores = RESTORES and rnd.random() < .3
    def act(c):
        nonlocal clock, ntok
        clock += 1; NOW[0] = clock; t = clock + c.skew
        key = rnd.choice([k for k in ALL if not any(rename(k, f, 'x') != k for f in c.gone)]); k = kind(key); cur = c.get(key)[0]
        if k == 'rating': v = rnd.randint(1, 10 ** 6)
        elif k == 'pos': v = rnd.randint(1, 10 ** 6)
        elif k == 'pct':
            v = (cur[0] + 1, 0) if rnd.random() < .1 else (cur[0], cur[1] + rnd.randint(1, 9))
        elif k == 'note':
            ntok += 1; tok = 't%d' % ntok; written.add(tok)
            replaced.update(x for x in cur.split('|') if x); v = tok
        elif k in ('del', 'entry'): v = not cur
        else: v = rnd.choice([None] + [x for x in COLS if x != key[0]])
        if v == cur: return
        c.local[key] = (v, t); ops.append((clock, key, v))
        if v == c.base(key)[0]: undone.add(key)      # back to what it was: not a change
    def exchange(c, faults):
        if c.epoch != srv.epoch:
            c.new_epoch(srv.epoch)
            if 'restore_naive' not in ON:
                for w in c.gone - set(srv.redirect): srv.merge(w, 'w1')
        req = c.request(rnd); acks, page, cur = srv.sync(c.n, c.cursor, req)
        if faults and rnd.random() < .25: return     # answer lost
        if faults and rnd.random() < .3: act(c)      # the user acts while it is under way
        c.apply(req, acks, page, cur)
    for _ in range(rnd.randint(10, 60)):
        c = rnd.choice(cs)
        act(c) if rnd.random() < .65 else exchange(c, True)
        if restores and rnd.random() < .06: snap = srv.snapshot()
        if restores and rnd.random() < .04: srv.restore(snap); restored = True
    for i in range(200):
        for c in cs: exchange(c, False)
        if all(not c.dirty() and c.cursor == srv.rev and c.epoch == srv.epoch for c in cs): break
    else: return 'never settles'
    for key in ALL:
        if len({c.get(key)[0] for c in cs if key not in ()}) != 1: return 'devices disagree: ' + kind(key)
    f = cs[0]
    for c in COLS:
        seen, p = set(), c
        while p is not None:
            if p in seen: return 'collections inside each other'
            seen.add(p); p = f.get((p, 'parent'))[0]
    final_text = '|'.join(f.get((w, 'note'))[0] for w in WORKS).split('|')
    if any(t not in final_text and t not in replaced for t in written): return 'a written note vanished'
    if not skewed:
        newest = {}
        for t, key, v in ops: newest[norm(key)] = v
        tops = collections.defaultdict(lambda: (0, 0))
        for t, key, v in ops:
            if kind(key) == 'pct': tops[norm(key)] = max(tops[norm(key)], v)
        skip = {norm(k) for k in undone}
        for key, v in newest.items():
            if key in skip: continue
            got = f.get(key)[0]; k = kind(key)
            if k in ('rating', 'pos', 'entry') and got != v: return 'newest change lost: ' + k
            if k == 'pct' and got != tops[key]: return 'furthest progress lost'
            if k == 'del' and v is True and got is not True: return 'deleted title came back'
    return None

end = time.time() + SECS; n = 0; bad = collections.Counter(); first = {}
while time.time() < end:
    s = SEED * 10 ** 7 + n; n += 1
    try: r = run(s)
    except RecursionError: r = 'crash'
    if r: bad[r] += 1; first.setdefault(r, s)
print(VARIANT, 'runs', n, 'failures', sum(bad.values()), dict(bad), first if VARIANT == 'fixed' else {k: v for k, v in list(first.items())[:0]})
