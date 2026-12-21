"""Read-only consistency check for MergeGuard handoff examples. Python 3.9+."""
from pathlib import Path
import json

ROOT = Path(__file__).resolve().parents[1]
EX = ROOT / "examples"

def check(ok, msg):
    if not ok:
        raise ValueError(msg)

def load(name):
    obj = json.loads((EX / (name + ".json")).read_text(encoding="utf-8"))
    check(obj["caseId"] == name, name)
    return obj

def main():
    required = ("README.md", "CLAUDE.md", "STATUS.md", "START.md", "docs/01-plan.md",
        "docs/02-contract.md", "docs/03-evaluation.md", "docs/04-delivery.md",
        "prompts/generate.md", "prompts/sessions.md", "records/AI_LOG.md",
        "records/DECISIONS.md", "records/runs.csv", "examples/README.md", "examples/input.schema.json")
    for name in required:
        check((ROOT / name).is_file() and (ROOT / name).stat().st_size > 0, name)
    schema = json.loads((EX / "input.schema.json").read_text(encoding="utf-8"))
    check(len(schema["oneOf"]) == 2, "Expected two schema variants")
    for name, people, counts in [("notice-overlap",43,(30,20,8,42)),("notice-disjoint",51,(30,20,0,50))]:
        x = load(name)
        check(x["domain"] == "notice", name)
        students, dept, keyword = (set(x[k]) for k in ("students", "department", "keyword"))
        for k in ("students", "department", "keyword"):
            check(len(x[k]) == len(set(x[k])), name + ": duplicate in " + k)
        check(dept | keyword <= students and len(students) == people, name + ": student list")
        actual = (len(dept), len(keyword), len(dept & keyword), len(dept | keyword))
        check(actual == counts, name + ": counts")
        print("OK", name, "department, keyword, intersection, unique =", actual)
    for name, expected in [("booking-overlap",10),("booking-boundary",0)]:
        x = load(name)
        check(x["domain"] == "booking" and x["order"] == ["EXTEND","BOOK"], name)
        old, new = x["existing"], x["newBooking"]
        check(0 <= old["start"] < old["end"] <= new["start"] < new["end"] <= 1440, name)
        end = old["end"] + x["extendMinutes"]
        check(0 < x["extendMinutes"] <= 120 and end <= 1440, name)
        minutes = min(end,new["end"]) - max(old["start"],new["start"])
        check(minutes == expected, name + ": minutes")
        print("OK", name, "minutes of overlap after extension =", minutes)
    print("Handoff examples checked. No product, AI, or Docker tests have been run by this script.")

if __name__ == "__main__":
    main()
