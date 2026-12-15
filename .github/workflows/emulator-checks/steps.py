"""The step runner of emulator-checks (emulator-checks R3.1, R3.2, T5, T6): a group's steps in order, each with the
TESTS.md checks it covers, its result and its observations, in report.json and report.md after every step.

A step's result is one of report.RESULTS:
- not on this API: the step runs on one API level only (api "37" or "34") and the job runs on the other;
- blocked: a step of this job it depends on neither passed nor ended as known behaviour (the reason names that
  step); a step of an earlier part counts as met, since the part's setup made its state;
- not feasible: its feasibility point of design §5 failed (the reason names the point);
- site unavailable: the test site did not answer (M7, R3.4), or the step needs the setup's webauthn.io passkey and
  the setup ran without it (M27);
- failed: an observation failed (the reason is "expected ‹what the check expects›; seen ‹what was seen›" of the
  first one, without "seen" where the observation names no separate value) or the step raised an exception (the
  reason is "error: ‹exception›");
- known behaviour: every observation that failed was recorded with Job.known, a named behaviour of the Android
  version rather than of the app (the reason is the first one's);
- passed: every observation held.
"""

import json
import os
import time
import traceback

from report import RESULTS


class SiteUnavailable(Exception):
    """webauthn.io or another test site did not answer."""


class NotFeasible(Exception):
    """A feasibility point of design §5 failed: NotFeasible("F1", "evidence")."""

    def __init__(self, point, evidence):
        super().__init__(f"{point}: {evidence}")
        self.point = point
        self.evidence = evidence


class Failed(Exception):
    """An observation that ends the step (Job.require)."""


class SetupFailed(Exception):
    """The shared setup could not bring the emulator into the group's start state (R2.3)."""


class Step:
    """One step of design §3. api is "both", "37" or "34"; depends names steps of the same group; feasibility names
    the point of design §5 the step needs; passkey marks a step that needs the setup's webauthn.io passkey; fn(job)
    runs it, None while it is not written."""

    def __init__(self, number, checks, title, api="both", depends=(), feasibility=None, fn=None, passkey=False):
        self.number = str(number)
        self.checks = [str(c) for c in checks]
        self.title = title
        self.api = api
        self.depends = tuple(str(d) for d in depends)
        self.feasibility = feasibility
        self.fn = fn
        self.passkey = passkey


class Job:
    """One group or one part of it on one API level: its setup, its steps' results and the strings it used (check
    252). part is the letter of a split group's part, "" for a whole group; name is group and part, as in "G5c"
    (emulator-checks-split M9)."""

    def __init__(self, group, api, build_run, evidence, part=""):
        self.group = group
        self.part = part
        self.name = group + part
        self.api = int(api)
        self.build_run = build_run
        self.evidence = evidence
        self.status = "running"
        self.setup = {"result": "", "reason": ""}
        self.feasibility = {}
        self.steps = []
        self.current = None
        self.used_strings = set()
        self.uids = set()                   # KeltKey's uids seen during the job (check 252)
        self.log = None                     # the job's ui.Logcat, set by run.py
        self.setup_log = []
        self.without = ""                   # why the setup ran without its webauthn.io passkey (M27), or ""
        os.makedirs(evidence, exist_ok=True)

    # ------------------------------------------------ observations

    def _observe(self, ok, text, seen=None, error=False, known=None):
        if seen is not None and not ok:
            text = f"{text}; seen {seen}"
        print(f"[{self.name} API {self.api} {self.current['step'] if self.current else 'setup'}] "
              f"{'ok' if ok else 'KNOWN' if known else 'FAILED'}: {text}", flush=True)
        entry = {"ok": bool(ok), "text": str(text)}
        if not ok:
            entry["reason"] = f"error: {text}" if error else f"expected {text}"
            if known:
                entry["known"] = str(known)
        if self.current is not None:
            self.current["observations"].append(entry)
        else:
            self.setup_log.append(entry)

    def ok(self, cond, text, seen=None):
        """Records an observation: text states what the check expects, seen (when given) what was observed, added to
        the text only when the observation fails. A false one fails the step, which goes on."""
        self._observe(cond, text, seen)
        return bool(cond)

    def known(self, cond, text, reason, seen=None):
        """Records an observation as ok() whose failure, when reason is given, is a named behaviour of the Android
        version rather than of the app: the step then ends as known behaviour with reason, unless another
        observation failed. reason None records an ordinary observation."""
        self._observe(cond, text, seen, known=reason if not cond else None)
        return bool(cond)

    def require(self, cond, text, seen=None):
        """Records an observation as ok(); a false one fails and ends the step."""
        if not self.ok(cond, text, seen):
            raise Failed(text)
        return True

    def info(self, text):
        """A note in the step's (or the setup's) observations; it has no result."""
        print(f"[{self.name} API {self.api} {self.current['step'] if self.current else 'setup'}] {text}", flush=True)
        entry = {"ok": None, "text": str(text)}
        (self.current["observations"] if self.current is not None else self.setup_log).append(entry)

    def used(self, *strings):
        """Account names, issuers, secrets and links this job used; no line of KeltKey's may hold one (check 252)."""
        self.used_strings.update(s for s in strings if s)

    def feasible(self, point, probe):
        """Whether point holds; probe() -> (holds, evidence) runs once per job. A failed point raises NotFeasible."""
        if point not in self.feasibility:
            holds, evidence = probe()
            self.feasibility[point] = {"holds": bool(holds), "evidence": str(evidence)}
            self.write()
        if not self.feasibility[point]["holds"]:
            raise NotFeasible(point, self.feasibility[point]["evidence"])
        return True

    # ------------------------------------------------ running

    def run_setup(self, fn):
        """fn(job) brings the emulator into the group's start state; False when it failed (R2.3)."""
        self.write()
        try:
            fn(self)
            self.setup = {"result": "passed", "reason": ""}
            if self.without:
                self.setup["without"] = self.without
        except Exception as e:
            reason = str(e) if isinstance(e, (SetupFailed, Failed)) else f"{type(e).__name__}: {e}"
            self._error("setup", traceback.format_exc())
            self.setup = {"result": "failed", "reason": reason}
            self.status = "setup failed"
        self.write()
        return self.setup["result"] == "passed"

    def run_steps(self, steps):
        results = {}
        self.titles = {s.number: s.title for s in steps}
        for step in steps:
            entry = {"step": step.number, "checks": step.checks, "title": step.title, "result": "", "reason": "",
                     "observations": [], "seconds": 0}
            self.steps.append(entry)
            self.current = entry
            t0 = time.time()
            entry["result"], entry["reason"] = self._run_one(step, results)
            entry["seconds"] = int(time.time() - t0)
            results[step.number] = entry["result"]
            self.current = None
            print(f"[{self.name} API {self.api} {step.number}] {entry['result']}"
                  f"{': ' + entry['reason'] if entry['reason'] else ''}", flush=True)
            self.write()

    def _run_one(self, step, results):
        if step.api == "37" and self.api != 37:
            return "not on this API", "runs on API 37 only (design §1)"
        if step.api == "34" and self.api != 34:
            return "not on this API", "runs on API 34 only (design §3)"
        for d in step.depends:
            # A step of an earlier part is not in this job: the part's setup made its state (emulator-checks-split M6).
            if d in self.titles and results.get(d) not in ("passed", "known behaviour"):
                return "blocked", f"waits for step {d} ({self.titles.get(d, '')}: {results.get(d) or 'not run'})"
        if step.passkey and self.without:
            return "site unavailable", self.without
        point = self.feasibility.get(step.feasibility) if step.feasibility else None
        if point is not None and not point["holds"]:
            return "not feasible", f"{step.feasibility}: {point['evidence']}"
        if step.fn is None:
            return "failed", "not implemented yet"
        try:
            step.fn(self)
        except SiteUnavailable as e:
            return "site unavailable", str(e)
        except NotFeasible as e:
            self.feasibility.setdefault(e.point, {"holds": False, "evidence": e.evidence})
            return "not feasible", str(e)
        except Failed:
            pass
        except Exception as e:
            self._error(step.number, traceback.format_exc())
            self._observe(False, f"{type(e).__name__}: {e}", error=True)
        failed = [o for o in self.current["observations"] if o["ok"] is False and not o.get("known")]
        if failed:
            return "failed", failed[0].get("reason", failed[0]["text"])
        known = [o for o in self.current["observations"] if o["ok"] is False]
        if known:
            return "known behaviour", known[0]["known"]
        return "passed", ""

    def _error(self, where, text):
        with open(os.path.join(self.evidence, "errors.txt"), "a") as f:
            f.write(f"--- {self.name} API {self.api} {where}\n{text}\n")
        try:
            import ui
            ui.capture(f"error-{where}-{int(time.time())}")
        except Exception:
            pass

    def finish(self):
        if self.status == "running":
            self.status = "finished"
        self.write()

    def failed(self):
        """Whether the job failed: its setup failed, or a step failed or was blocked."""
        return self.status == "setup failed" or any(s["result"] in ("failed", "blocked") for s in self.steps)

    # ------------------------------------------------ reports

    def data(self):
        return {"group": self.group, "part": self.part, "api": self.api, "build_run": self.build_run,
                "status": self.status, "setup": self.setup, "feasibility": self.feasibility, "steps": self.steps}

    def write(self):
        with open(os.path.join(self.evidence, "report.json"), "w", encoding="utf-8") as f:
            json.dump(self.data(), f, indent=1, ensure_ascii=False)
        with open(os.path.join(self.evidence, "setup.json"), "w", encoding="utf-8") as f:
            json.dump(self.setup_log, f, indent=1, ensure_ascii=False)
        with open(os.path.join(self.evidence, "report.md"), "w", encoding="utf-8") as f:
            f.write(self.markdown())

    def markdown(self):
        n = {r: sum(1 for s in self.steps if s["result"] == r) for r in RESULTS}
        lines = [f"## {self.name} API {self.api}", "",
                 f"Status: {self.status}. Setup: {self.setup['result'] or 'running'}"
                 f"{': ' + self.setup['reason'] if self.setup['reason'] else ''}"
                 f"{'; ' + self.setup['without'] if self.setup.get('without') else ''}.", "",
                 ", ".join(f"{r} {n[r]}" for r in RESULTS), ""]
        if self.steps:
            lines += ["| Step | Checks | Result | Reason |", "|---|---|---|---|"]
            for s in self.steps:
                reason = s["reason"].replace("|", "\\|").replace("\n", " ")
                lines.append(f"| {s['step']} {s['title']} | {', '.join(s['checks'])} | {s['result']} | {reason} |")
        for point, v in sorted(self.feasibility.items()):
            lines.append(f"\n{point}: {'holds' if v['holds'] else 'fails'}: {v['evidence']}")
        return "\n".join(lines) + "\n"
