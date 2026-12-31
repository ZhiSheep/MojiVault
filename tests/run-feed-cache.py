"""Exercise the app's SQL with synthetic feeds. This does not measure Android frame rate."""
import json
from pathlib import Path
import re
import sqlite3
from statistics import median
from time import perf_counter

source = (Path(__file__).resolve().parents[1] / "app/src/main/java/app/moji/vault/FeedCache.kt").read_text()
def statement(prefix):
    return re.search('"(' + re.escape(prefix) + '[^"]+)"', source).group(1)

db = sqlite3.connect(":memory:")
db.execute(statement("CREATE TABLE articles"))
db.execute(statement("CREATE INDEX unread"))
insert = statement("INSERT INTO articles")
unread = statement("SELECT count(*) FROM articles")
rows = [[f"https://example.org/{feed}", f"文章 {n}", f"https://example.org/post/{n}",
         "示例内容" * 200, False, n == 3, 0] for feed in range(20) for n in range(60)]
legacy = json.dumps(rows, ensure_ascii=False).encode()
with db:
    db.executemany(insert, rows)
assert db.execute(unread).fetchone()[0] == 1200
assert "INDEX" in db.execute("EXPLAIN QUERY PLAN " + unread).fetchone()[3]
with db:
    result = db.execute("UPDATE articles SET seen=1 WHERE feed=? AND url=?", (rows[3][0],rows[3][2]))
    assert result.rowcount == 1
assert db.execute(unread).fetchone()[0] == 1199
assert db.execute("SELECT count(*) FROM articles WHERE saved AND seen").fetchone()[0] == 1
try:
    with db:
        db.execute("DELETE FROM articles WHERE feed=?", (rows[0][0],))
        db.execute(insert, rows[-1])
except sqlite3.IntegrityError:
    pass
assert db.execute(unread).fetchone()[0] == 1199
def measure(fn):
    times = []
    for _ in range(21):
        start = perf_counter()
        fn()
        times.append((perf_counter()-start)*1000)
    return round(median(times),3)
print("PASS isolated flags, indexed unread count, duplicate and rollback")
print("Synthetic 1200 items, median ms (Python JSON vs in-memory SQLite):",
      measure(lambda: sum(not row[4] for row in json.loads(legacy))),
      measure(lambda: db.execute(unread).fetchone()))
preview = db.execute(statement("SELECT feed,title,url,substr")).fetchall()
assert len(preview) == len(rows) and all(len(r[3]) == 180 and r[7] for r in preview)
assert db.execute(statement("SELECT body FROM articles"), (rows[3][0],rows[3][2])).fetchone()[0] == rows[3][3]
print("List body characters, original / previews:", sum(len(r[3]) for r in rows), sum(len(r[3]) for r in preview))
