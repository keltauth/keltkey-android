"""G8 — Broken entries: the steps of emulator-checks design §3, in order.

Setup: Ready, and on API 37 passkeys (one with a custom name, one in the trash) and codes (one in the trash).
"""

import setup
from steps import Step

SETUP = {**setup.READY, "passkeys": 3, "rename": 1, "trash": 1, "codes": 2, "trash_codes": 1}

STEPS = [
    Step(1, ["172"], "Removing the screen lock shows the gate with Keys destroyed; a new PIN opens the start view",
         feasibility="F3"),
    Step(2, ["36", "49", "206"], "The broken passkey's cues, the inert chip, Recovering this passkey",
         api="37", feasibility="F3"),
    Step(3, ["32", "43"], "The Broken pill explanation (32, part); a broken passkey with a custom name can be renamed",
         api="37", feasibility="F3"),
    Step(4, ["62"], "The broken passkey in the trash: both pills, no restore, removed at once",
         api="37", feasibility="F3"),
    Step(5, ["61"], "A broken passkey is deleted at once", api="37", feasibility="F3"),
    Step(6, ["146", "221"], "Broken codes: cues, Key destroyed, no bar, deleted at once (221, part)", feasibility="F3"),
]
