"""G7 — Clock: the steps of emulator-checks design §3, in order.

Setup: Ready, and on API 37 a passkey in the trash. The clock is set through the Settings app with automatic time off.
"""

import setup
from steps import Step

SETUP = {**setup.READY, "trash": 1}

STEPS = [
    Step(1, ["60"], "Near the end of the 30 days the card reads in 4 hours, then in less than an hour",
         api="37", feasibility="F2"),
    Step(2, ["59"], "31 days forward, the passkey in the trash is purged: at return, in the foreground, on a sign-in",
         api="37", feasibility="F2"),
    Step(3, ["81"], "The confirmation date stays the acceptance day after a restart on a later day", feasibility="F2"),
]
