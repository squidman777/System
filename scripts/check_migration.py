"""Validate the KSP-generated migration against exported schemas using SQLite."""
import json
from pathlib import Path
import re
import sqlite3

schemas = Path("app/schemas/com.me.system.SystemDatabase")
old, new = [json.loads((schemas / f"{version}.json").read_text())["database"] for version in (1, 2)]
sql = Path("app/build/generated/ksp/debug/kotlin/com/me/system/SystemDatabase_AutoMigration_1_2_Impl.kt").read_text()
db = sqlite3.connect(":memory:")
for entity in old["entities"]:
    db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
db.execute("INSERT INTO Installation VALUES (20000, 1)")
for command in re.findall(r'connection.execSQL\("([^"]+)"\)', sql):
    db.execute(command)
assert db.execute("SELECT firstDay FROM Installation WHERE id=1").fetchone() == (20000,)
for entity in new["entities"]:
    columns = list(db.execute("PRAGMA table_info(" + entity["tableName"] + ")"))
    assert [(row[1], row[2], bool(row[3])) for row in columns] == [
        (field["columnName"], field["affinity"], field["notNull"]) for field in entity["fields"]]
    assert [row[1] for row in columns if row[5]] == entity["primaryKey"]["columnNames"]
assert db.execute("PRAGMA integrity_check").fetchone() == ("ok",)
print("Room 1 to 2 migration SQL preserved installation date, columns and keys")
